package optimizer.cse;

import llvm.Value;
import llvm.instruction.*;
import llvm.pass.Pass;
import llvm.value.BasicBlock;
import llvm.value.Function;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 公共子表达式消除优化器
 * 使用 DAG 图识别并消除基本块内的公共子表达式
 */
public class CSEPass extends Pass {
    
    private final DAGBuilder dagBuilder = new DAGBuilder();
    private boolean debugMode = false;
    
    public CSEPass() {
        super("CSE");
    }
    
    public void setDebugMode(boolean debug) {
        this.debugMode = debug;
    }
    
    @Override
    public boolean runOnFunction(Function func) {
        boolean changed = false;
        
        for (BasicBlock block : func.getBasicBlocks()) {
            changed |= runOnBasicBlock(block);
        }
        
        return changed;
    }
    
    /**
     * 在单个基本块上运行 CSE
     */
    private boolean runOnBasicBlock(BasicBlock block) {
        // 构建 DAG 并获取替换映射
        Map<Value, Value> replacements = dagBuilder.buildDAG(block);
        
        if (replacements.isEmpty()) {
            return false;
        }
        
        if (debugMode) {
            System.out.println("[CSE] Found " + replacements.size() + 
                             " common subexpressions in block " + block.getName());
            for (Map.Entry<Value, Value> entry : replacements.entrySet()) {
                System.out.println("  " + entry.getKey().getName() + 
                                 " -> " + entry.getValue().getName());
            }
        }
        
        // 执行替换 - 需要更新整个函数中的所有引用
        boolean changed = applyReplacements(block, replacements);
        
        return changed;
    }
    
    /**
     * 应用替换
     * 将所有使用被替换 Value 的地方更新为新 Value
     * 注意：需要更新整个函数中的引用，而不仅仅是当前块
     */
    private boolean applyReplacements(BasicBlock block, Map<Value, Value> replacements) {
        boolean changed = false;
        List<Instruction> toRemove = new ArrayList<>();
        
        // 获取当前块所属的函数
        Function function = block.getParent();
        
        // 遍历函数中所有块的所有指令，更新操作数
        for (BasicBlock bb : function.getBasicBlocks()) {
            for (Instruction inst : bb.getInstructions()) {
                // 更新指令的操作数
                changed |= updateOperands(inst, replacements);
            }
        }
        
        // 标记当前块中被替换的指令为待删除
        for (Instruction inst : block.getInstructions()) {
            if (replacements.containsKey(inst)) {
                toRemove.add(inst);
            }
        }
        
        // 删除被替换的指令
        for (Instruction inst : toRemove) {
            block.removeInstruction(inst);
            changed = true;
            
            if (debugMode) {
                System.out.println("[CSE] Removed instruction: " + inst);
            }
        }
        
        return changed;
    }
    
    /**
     * 更新指令的操作数
     */
    private boolean updateOperands(Instruction inst, Map<Value, Value> replacements) {
        boolean changed = false;
        
        if (inst instanceof BinaryInst) {
            BinaryInst binary = (BinaryInst) inst;
            if (replacements.containsKey(binary.getLeft())) {
                binary.setLeft(replacements.get(binary.getLeft()));
                changed = true;
            }
            if (replacements.containsKey(binary.getRight())) {
                binary.setRight(replacements.get(binary.getRight()));
                changed = true;
            }
        } else if (inst instanceof IcmpInst) {
            IcmpInst icmp = (IcmpInst) inst;
            if (replacements.containsKey(icmp.getLeft())) {
                icmp.setLeft(replacements.get(icmp.getLeft()));
                changed = true;
            }
            if (replacements.containsKey(icmp.getRight())) {
                icmp.setRight(replacements.get(icmp.getRight()));
                changed = true;
            }
        } else if (inst instanceof LoadInst) {
            LoadInst load = (LoadInst) inst;
            if (replacements.containsKey(load.getPointer())) {
                load.setPointer(replacements.get(load.getPointer()));
                changed = true;
            }
        } else if (inst instanceof StoreInst) {
            StoreInst store = (StoreInst) inst;
            if (replacements.containsKey(store.getValue())) {
                store.setValue(replacements.get(store.getValue()));
                changed = true;
            }
            if (replacements.containsKey(store.getPointer())) {
                store.setPointer(replacements.get(store.getPointer()));
                changed = true;
            }
        } else if (inst instanceof GetElementPtrInst) {
            GetElementPtrInst gep = (GetElementPtrInst) inst;
            if (replacements.containsKey(gep.getPointer())) {
                gep.setPointer(replacements.get(gep.getPointer()));
                changed = true;
            }
            List<Value> indices = gep.getIndices();
            for (int i = 0; i < indices.size(); i++) {
                Value index = indices.get(i);
                if (replacements.containsKey(index)) {
                    gep.setIndex(i, replacements.get(index));
                    changed = true;
                }
            }
        } else if (inst instanceof CallInst) {
            CallInst call = (CallInst) inst;
            List<Value> args = call.getArgs();
            for (int i = 0; i < args.size(); i++) {
                Value arg = args.get(i);
                if (replacements.containsKey(arg)) {
                    call.setArgument(i, replacements.get(arg));
                    changed = true;
                }
            }
        } else if (inst instanceof BranchInst) {
            BranchInst branch = (BranchInst) inst;
            if (branch.isConditional() && replacements.containsKey(branch.getCondition())) {
                branch.setCondition(replacements.get(branch.getCondition()));
                changed = true;
            }
        } else if (inst instanceof ReturnInst) {
            ReturnInst ret = (ReturnInst) inst;
            if (ret.getValue() != null && replacements.containsKey(ret.getValue())) {
                ret.setValue(replacements.get(ret.getValue()));
                changed = true;
            }
        } else if (inst instanceof ZextInst) {
            ZextInst zext = (ZextInst) inst;
            if (replacements.containsKey(zext.getValue())) {
                zext.setValue(replacements.get(zext.getValue()));
                changed = true;
            }
        }
        
        return changed;
    }
}
