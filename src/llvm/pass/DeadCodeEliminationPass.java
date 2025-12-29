package llvm.pass;

import llvm.Value;
import llvm.instruction.*;
import llvm.value.BasicBlock;
import llvm.value.Function;
import llvm.value.GlobalValue;
import llvm.value.constant.ConstantInt;

import java.util.*;

/**
 * 死代码消除 Pass (Dead Code Elimination)
 * 
 * 删除未被使用且无副作用的指令。
 * 
 * 算法：
 * 1. 标记所有有副作用的指令为"活跃"（store, call, return, branch等）
 * 2. 从活跃指令开始，反向追踪所有被使用的值，标记为活跃
 * 3. 删除所有未被标记为活跃的指令
 */
public class DeadCodeEliminationPass extends Pass {
    
    /** 活跃的值集合 */
    private Set<Value> liveValues;
    
    /** 工作列表 */
    private Queue<Value> worklist;
    
    public DeadCodeEliminationPass() {
        super("DeadCodeElimination");
    }
    
    @Override
    public boolean runOnFunction(Function func) {
        if (func.getBasicBlocks().isEmpty()) {
            return false;
        }
        
        liveValues = new HashSet<>();
        worklist = new LinkedList<>();
        
        // Step 1: 标记所有关键指令（有副作用的指令）
        markCriticalInstructions(func);
        
        // Step 2: 传播活跃性
        propagateLiveness();
        
        // Step 3: 删除死代码
        boolean changed = removeDeadCode(func);
        
        if (debugMode && changed) {
            System.out.println("[DCE] Removed dead code in " + func.getName());
        }
        
        return changed;
    }
    
    /**
     * 标记所有关键指令（有副作用的指令）
     * 关键指令包括：
     * - return 指令
     * - branch 指令
     * - store 指令
     * - call 指令（可能有副作用）
     */
    private void markCriticalInstructions(Function func) {
        for (BasicBlock block : func.getBasicBlocks()) {
            for (Instruction inst : block.getInstructions()) {
                if (isCritical(inst)) {
                    markLive(inst);
                }
            }
        }
    }
    
    /**
     * 判断指令是否是关键指令
     */
    private boolean isCritical(Instruction inst) {
        // 终结指令都是关键的
        if (inst instanceof ReturnInst || inst instanceof BranchInst) {
            return true;
        }
        
        // store 指令有副作用
        if (inst instanceof StoreInst) {
            return true;
        }
        
        // call 指令可能有副作用（保守处理，认为所有call都是关键的）
        if (inst instanceof CallInst) {
            return true;
        }
        
        return false;
    }
    
    /**
     * 标记一个值为活跃，并加入工作列表
     */
    private void markLive(Value value) {
        if (value == null) {
            return;
        }
        
        // 跳过常量和全局值（它们不需要被标记）
        if (value instanceof ConstantInt || value instanceof GlobalValue) {
            return;
        }
        
        if (!liveValues.contains(value)) {
            liveValues.add(value);
            worklist.add(value);
        }
    }
    
    /**
     * 传播活跃性
     * 对于工作列表中的每个活跃值，标记其操作数为活跃
     */
    private void propagateLiveness() {
        while (!worklist.isEmpty()) {
            Value value = worklist.poll();
            
            // 获取该值的操作数
            List<Value> operands = getOperands(value);
            
            for (Value operand : operands) {
                markLive(operand);
            }
        }
    }
    
    /**
     * 获取一个值的所有操作数
     */
    private List<Value> getOperands(Value value) {
        List<Value> operands = new ArrayList<>();
        
        if (value instanceof BinaryInst) {
            BinaryInst binary = (BinaryInst) value;
            operands.add(binary.getLeft());
            operands.add(binary.getRight());
        } else if (value instanceof IcmpInst) {
            IcmpInst icmp = (IcmpInst) value;
            operands.add(icmp.getLeft());
            operands.add(icmp.getRight());
        } else if (value instanceof LoadInst) {
            LoadInst load = (LoadInst) value;
            operands.add(load.getPointer());
        } else if (value instanceof StoreInst) {
            StoreInst store = (StoreInst) value;
            operands.add(store.getValue());
            operands.add(store.getPointer());
        } else if (value instanceof GetElementPtrInst) {
            GetElementPtrInst gep = (GetElementPtrInst) value;
            operands.add(gep.getPointer());
            operands.addAll(gep.getIndices());
        } else if (value instanceof CallInst) {
            CallInst call = (CallInst) value;
            operands.addAll(call.getArgs());
        } else if (value instanceof BranchInst) {
            BranchInst branch = (BranchInst) value;
            if (branch.isConditional()) {
                operands.add(branch.getCondition());
            }
        } else if (value instanceof ReturnInst) {
            ReturnInst ret = (ReturnInst) value;
            if (ret.getValue() != null) {
                operands.add(ret.getValue());
            }
        } else if (value instanceof ZextInst) {
            ZextInst zext = (ZextInst) value;
            operands.add(zext.getValue());
        } else if (value instanceof PhiInst) {
            PhiInst phi = (PhiInst) value;
            for (BasicBlock block : phi.getIncomingBlocks()) {
                Value val = phi.getValueForBlock(block);
                if (val != null) {
                    operands.add(val);
                }
            }
        } else if (value instanceof AllocaInst) {
            // alloca 没有操作数
        }
        
        return operands;
    }
    
    /**
     * 删除死代码
     * @return 是否有删除操作
     */
    private boolean removeDeadCode(Function func) {
        boolean changed = false;
        
        for (BasicBlock block : func.getBasicBlocks()) {
            List<Instruction> toRemove = new ArrayList<>();
            
            for (Instruction inst : block.getInstructions()) {
                // 跳过关键指令
                if (isCritical(inst)) {
                    continue;
                }
                
                // 如果指令不在活跃集合中，标记为删除
                if (!liveValues.contains(inst)) {
                    toRemove.add(inst);
                    
                    if (debugMode) {
                        System.out.println("[DCE] Removing: " + inst.toString());
                    }
                }
            }
            
            // 删除死代码
            for (Instruction inst : toRemove) {
                block.removeInstruction(inst);
                changed = true;
            }
        }
        
        return changed;
    }
}
