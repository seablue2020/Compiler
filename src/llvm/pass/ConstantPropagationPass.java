package llvm.pass;

import llvm.Value;
import llvm.instruction.*;
import llvm.value.BasicBlock;
import llvm.value.Function;
import llvm.value.constant.ConstantInt;

import java.util.*;

/**
 * 常数传播 Pass
 * 将常量值传播到使用它们的地方
 * 
 * 支持的优化：
 * 1. 如果一个值的所有定义都是相同的常量，将其替换为该常量
 * 2. PHI 节点简化：如果所有入边的值都相同，替换为该值
 * 3. 条件分支简化：如果条件是常量，将条件分支替换为无条件分支
 * 
 * 这个Pass与ConstantFoldingPass配合使用，可以实现更强的常量优化
 */
public class ConstantPropagationPass extends Pass {
    
    private boolean debugMode = false;
    
    public ConstantPropagationPass() {
        super("ConstantPropagation");
    }
    
    public void setDebugMode(boolean debug) {
        this.debugMode = debug;
    }
    
    @Override
    public boolean runOnFunction(Function func) {
        boolean changed = false;
        
        // 多次迭代直到没有更多变化
        boolean localChanged;
        do {
            localChanged = false;
            
            // 简化 PHI 节点
            localChanged |= simplifyPhiNodes(func);
            
            // 简化条件分支
            boolean branchChanged = simplifyBranches(func);
            localChanged |= branchChanged;
            
            // 如果分支被简化，立即再次检查PHI（因为可能有PHI的入边被移除）
            if (branchChanged) {
                localChanged |= simplifyPhiNodes(func);
            }
            
            changed |= localChanged;
        } while (localChanged);
        
        return changed;
    }
    
    /**
     * 简化 PHI 节点
     * 如果 PHI 节点的所有入边值都相同，替换为该值
     */
    private boolean simplifyPhiNodes(Function func) {
        boolean changed = false;
        Map<Value, Value> replacements = new HashMap<>();
        List<Instruction> toRemove = new ArrayList<>();
        
        for (BasicBlock block : func.getBasicBlocks()) {
            for (Instruction inst : block.getInstructions()) {
                if (inst instanceof PhiInst) {
                    PhiInst phi = (PhiInst) inst;
                    
                    Value simplified = trySimplifyPhi(phi);
                    
                    if (simplified != null) {
                        replacements.put(phi, simplified);
                        toRemove.add(inst);
                        
                        if (debugMode) {
                            System.out.println("[ConstProp] Simplified PHI: " + phi.getName() + 
                                             " -> " + simplified.getNameOrValue());
                        }
                    }
                }
            }
        }
        
        if (!replacements.isEmpty()) {
            // 解决传递替换链：如果 A -> B, B -> C，则 A -> C
            resolveTransitiveReplacements(replacements);
            
            applyReplacements(func, replacements);
            
            for (Instruction inst : toRemove) {
                inst.getParent().removeInstruction(inst);
            }
            changed = true;
        }
        
        return changed;
    }
    
    /**
     * 解决传递替换链
     * 例如：如果 A -> B 且 B -> C，则最终 A -> C
     */
    private void resolveTransitiveReplacements(Map<Value, Value> replacements) {
        boolean changed;
        int iterations = 0;
        final int maxIterations = 100;  // 防止无限循环
        
        do {
            changed = false;
            iterations++;
            
            for (Map.Entry<Value, Value> entry : replacements.entrySet()) {
                Value replacement = entry.getValue();
                if (replacements.containsKey(replacement)) {
                    Value finalReplacement = replacements.get(replacement);
                    entry.setValue(finalReplacement);
                    changed = true;
                    
                    if (debugMode) {
                        System.out.println("[ConstProp] Transitive: " + entry.getKey().getNameOrValue() + 
                                         " -> " + finalReplacement.getNameOrValue());
                    }
                }
            }
        } while (changed && iterations < maxIterations);
    }
    
    /**
     * 尝试简化 PHI 节点
     * @return 简化后的值，如果不能简化返回 null
     */
    private Value trySimplifyPhi(PhiInst phi) {
        List<BasicBlock> blocks = phi.getIncomingBlocks();
        if (blocks.isEmpty()) {
            return null;
        }
        
        Value firstValue = null;
        boolean allSame = true;
        
        for (BasicBlock block : blocks) {
            Value val = phi.getValueForBlock(block);
            
            // 忽略来自 phi 本身的引用（自循环）
            if (val == phi) {
                continue;
            }
            
            if (firstValue == null) {
                firstValue = val;
            } else {
                // 检查是否相同
                if (!isSameValue(firstValue, val)) {
                    allSame = false;
                    break;
                }
            }
        }
        
        if (allSame && firstValue != null) {
            return firstValue;
        }
        
        // 检查是否只有一个入边（且不是自引用）
        int nonSelfCount = 0;
        Value nonSelfValue = null;
        for (BasicBlock block : blocks) {
            Value val = phi.getValueForBlock(block);
            if (val != phi) {
                nonSelfCount++;
                nonSelfValue = val;
            }
        }
        
        if (nonSelfCount == 1) {
            return nonSelfValue;
        }
        
        return null;
    }
    
    /**
     * 判断两个值是否相同
     */
    private boolean isSameValue(Value a, Value b) {
        if (a == b) {
            return true;
        }
        
        // 两个常量值相同
        if (a instanceof ConstantInt && b instanceof ConstantInt) {
            return ((ConstantInt) a).getValue() == ((ConstantInt) b).getValue();
        }
        
        return false;
    }
    
    /**
     * 简化条件分支
     * 如果条件是常量，将条件分支替换为无条件分支
     */
    private boolean simplifyBranches(Function func) {
        boolean changed = false;
        
        for (BasicBlock block : new ArrayList<>(func.getBasicBlocks())) {
            List<Instruction> instructions = block.getInstructions();
            if (instructions.isEmpty()) {
                continue;
            }
            
            Instruction last = instructions.get(instructions.size() - 1);
            if (last instanceof BranchInst) {
                BranchInst branch = (BranchInst) last;
                
                if (branch.isConditional()) {
                    Value condition = branch.getCondition();
                    
                    if (condition instanceof ConstantInt) {
                        int condVal = ((ConstantInt) condition).getValue();
                        BasicBlock target;
                        BasicBlock deadBlock;
                        
                        if (condVal != 0) {
                            // 条件为真，跳转到 trueBlock
                            target = branch.getTrueBlock();
                            deadBlock = branch.getFalseBlock();
                        } else {
                            // 条件为假，跳转到 falseBlock
                            target = branch.getFalseBlock();
                            deadBlock = branch.getTrueBlock();
                        }
                        
                        // 创建无条件分支替换
                        BranchInst newBranch = new BranchInst(target);
                        
                        // 替换分支指令
                        block.removeInstruction(branch);
                        block.addInstruction(newBranch);
                        
                        // 更新 CFG 边
                        block.unlinkFrom(deadBlock);
                        
                        // 更新 deadBlock 中的 PHI 指令，移除来自 block 的入边
                        for (Instruction inst : deadBlock.getInstructions()) {
                            if (inst instanceof PhiInst) {
                                ((PhiInst) inst).removeIncoming(block);
                            }
                        }
                        
                        if (debugMode) {
                            System.out.println("[ConstProp] Simplified branch in " + block.getName() + 
                                             " to unconditional jump to " + target.getName());
                        }
                        
                        changed = true;
                    }
                }
            }
        }
        
        return changed;
    }
    
    /**
     * 应用替换到整个函数
     */
    private void applyReplacements(Function func, Map<Value, Value> replacements) {
        for (BasicBlock bb : func.getBasicBlocks()) {
            for (Instruction inst : bb.getInstructions()) {
                updateOperands(inst, replacements);
            }
        }
    }
    
    /**
     * 更新指令的操作数
     */
    private void updateOperands(Instruction inst, Map<Value, Value> replacements) {
        if (inst instanceof BinaryInst) {
            BinaryInst binary = (BinaryInst) inst;
            if (replacements.containsKey(binary.getLeft())) {
                binary.setLeft(replacements.get(binary.getLeft()));
            }
            if (replacements.containsKey(binary.getRight())) {
                binary.setRight(replacements.get(binary.getRight()));
            }
        } else if (inst instanceof IcmpInst) {
            IcmpInst icmp = (IcmpInst) inst;
            if (replacements.containsKey(icmp.getLeft())) {
                icmp.setLeft(replacements.get(icmp.getLeft()));
            }
            if (replacements.containsKey(icmp.getRight())) {
                icmp.setRight(replacements.get(icmp.getRight()));
            }
        } else if (inst instanceof LoadInst) {
            LoadInst load = (LoadInst) inst;
            if (replacements.containsKey(load.getPointer())) {
                load.setPointer(replacements.get(load.getPointer()));
            }
        } else if (inst instanceof StoreInst) {
            StoreInst store = (StoreInst) inst;
            if (replacements.containsKey(store.getValue())) {
                store.setValue(replacements.get(store.getValue()));
            }
            if (replacements.containsKey(store.getPointer())) {
                store.setPointer(replacements.get(store.getPointer()));
            }
        } else if (inst instanceof GetElementPtrInst) {
            GetElementPtrInst gep = (GetElementPtrInst) inst;
            if (replacements.containsKey(gep.getPointer())) {
                gep.setPointer(replacements.get(gep.getPointer()));
            }
            List<Value> indices = gep.getIndices();
            for (int i = 0; i < indices.size(); i++) {
                Value index = indices.get(i);
                if (replacements.containsKey(index)) {
                    gep.setIndex(i, replacements.get(index));
                }
            }
        } else if (inst instanceof CallInst) {
            CallInst call = (CallInst) inst;
            List<Value> args = call.getArgs();
            for (int i = 0; i < args.size(); i++) {
                Value arg = args.get(i);
                if (replacements.containsKey(arg)) {
                    call.setArgument(i, replacements.get(arg));
                }
            }
        } else if (inst instanceof BranchInst) {
            BranchInst branch = (BranchInst) inst;
            if (branch.isConditional() && replacements.containsKey(branch.getCondition())) {
                branch.setCondition(replacements.get(branch.getCondition()));
            }
        } else if (inst instanceof ReturnInst) {
            ReturnInst ret = (ReturnInst) inst;
            if (ret.getValue() != null && replacements.containsKey(ret.getValue())) {
                ret.setValue(replacements.get(ret.getValue()));
            }
        } else if (inst instanceof ZextInst) {
            ZextInst zext = (ZextInst) inst;
            if (replacements.containsKey(zext.getValue())) {
                zext.setValue(replacements.get(zext.getValue()));
            }
        } else if (inst instanceof PhiInst) {
            PhiInst phi = (PhiInst) inst;
            for (BasicBlock bb : phi.getIncomingBlocks()) {
                Value val = phi.getValueForBlock(bb);
                if (replacements.containsKey(val)) {
                    phi.setValueForBlock(bb, replacements.get(val));
                }
            }
        }
    }
}
