package llvm.pass;

import llvm.Value;
import llvm.instruction.*;
import llvm.type.IntegerType;
import llvm.value.BasicBlock;
import llvm.value.Function;
import llvm.value.constant.ConstantInt;

import java.util.*;

/**
 * 常量折叠 Pass
 * 在编译时计算常量表达式的值，将其替换为结果常量
 * 
 * 支持的优化：
 * 1. 二元运算的常量折叠（add, sub, mul, sdiv, srem, and, or）
 * 2. 比较指令的常量折叠（icmp）
 * 3. 零扩展指令的常量折叠（zext）
 * 4. 代数恒等式简化（x+0=x, x*1=x, x*0=0 等）
 */
public class ConstantFoldingPass extends Pass {
    
    private boolean debugMode = false;
    
    public ConstantFoldingPass() {
        super("ConstantFolding");
    }
    
    public void setDebugMode(boolean debug) {
        this.debugMode = debug;
    }
    
    @Override
    public boolean runOnFunction(Function func) {
        boolean changed = false;
        
        // 需要迭代直到没有更多变化
        boolean localChanged;
        do {
            localChanged = false;
            for (BasicBlock block : func.getBasicBlocks()) {
                localChanged |= runOnBasicBlock(block, func);
            }
            changed |= localChanged;
        } while (localChanged);
        
        return changed;
    }
    
    /**
     * 在单个基本块上运行常量折叠
     */
    private boolean runOnBasicBlock(BasicBlock block, Function func) {
        boolean changed = false;
        Map<Value, Value> replacements = new HashMap<>();
        List<Instruction> toRemove = new ArrayList<>();
        
        for (Instruction inst : block.getInstructions()) {
            Value folded = tryFold(inst);
            if (folded != null && folded != inst) {
                replacements.put(inst, folded);
                toRemove.add(inst);
                
                if (debugMode) {
                    System.out.println("[ConstantFolding] Folded: " + inst + 
                                     " -> " + folded.getNameOrValue());
                }
            }
        }
        
        if (!replacements.isEmpty()) {
            // 应用替换到整个函数
            applyReplacements(func, replacements);
            
            // 删除被折叠的指令
            for (Instruction inst : toRemove) {
                block.removeInstruction(inst);
            }
            changed = true;
        }
        
        return changed;
    }
    
    /**
     * 尝试对指令进行常量折叠
     * @return 折叠后的常量值，如果不能折叠返回null
     */
    private Value tryFold(Instruction inst) {
        if (inst instanceof BinaryInst) {
            return foldBinaryInst((BinaryInst) inst);
        } else if (inst instanceof IcmpInst) {
            return foldIcmpInst((IcmpInst) inst);
        } else if (inst instanceof ZextInst) {
            return foldZextInst((ZextInst) inst);
        }
        return null;
    }
    
    /**
     * 折叠二元运算指令
     */
    private Value foldBinaryInst(BinaryInst inst) {
        Value left = inst.getLeft();
        Value right = inst.getRight();
        BinaryInst.BinaryOp op = inst.getOp();
        
        // 如果两个操作数都是常量，直接计算结果
        if (left instanceof ConstantInt && right instanceof ConstantInt) {
            int leftVal = ((ConstantInt) left).getValue();
            int rightVal = ((ConstantInt) right).getValue();
            Integer result = computeBinaryOp(op, leftVal, rightVal);
            if (result != null) {
                return new ConstantInt(result);
            }
        }
        
        // 代数恒等式简化
        return simplifyBinaryInst(inst, left, right, op);
    }
    
    /**
     * 计算二元运算的结果
     */
    private Integer computeBinaryOp(BinaryInst.BinaryOp op, int left, int right) {
        switch (op) {
            case ADD:
                return left + right;
            case SUB:
                return left - right;
            case MUL:
                return left * right;
            case SDIV:
                if (right != 0) {
                    return left / right;
                }
                return null; // 避免除零
            case SREM:
                if (right != 0) {
                    return left % right;
                }
                return null; // 避免除零
            case AND:
                return left & right;
            case OR:
                return left | right;
            default:
                return null;
        }
    }
    
    /**
     * 代数恒等式简化
     */
    private Value simplifyBinaryInst(BinaryInst inst, Value left, Value right, BinaryInst.BinaryOp op) {
        boolean leftIsConst = left instanceof ConstantInt;
        boolean rightIsConst = right instanceof ConstantInt;
        int leftVal = leftIsConst ? ((ConstantInt) left).getValue() : 0;
        int rightVal = rightIsConst ? ((ConstantInt) right).getValue() : 0;
        
        switch (op) {
            case ADD:
                // x + 0 = x
                if (rightIsConst && rightVal == 0) return left;
                // 0 + x = x
                if (leftIsConst && leftVal == 0) return right;
                break;
                
            case SUB:
                // x - 0 = x
                if (rightIsConst && rightVal == 0) return left;
                // x - x = 0
                if (left == right) return new ConstantInt(0);
                break;
                
            case MUL:
                // x * 0 = 0
                if ((rightIsConst && rightVal == 0) || (leftIsConst && leftVal == 0)) {
                    return new ConstantInt(0);
                }
                // x * 1 = x
                if (rightIsConst && rightVal == 1) return left;
                // 1 * x = x
                if (leftIsConst && leftVal == 1) return right;
                // x * -1 = -x (可以生成新的减法指令，但这里暂不处理)
                break;
                
            case SDIV:
                // x / 1 = x
                if (rightIsConst && rightVal == 1) return left;
                // 0 / x = 0 (x != 0)
                if (leftIsConst && leftVal == 0 && !(rightIsConst && rightVal == 0)) {
                    return new ConstantInt(0);
                }
                // x / x = 1 (x != 0)
                if (left == right) return new ConstantInt(1);
                break;
                
            case SREM:
                // x % 1 = 0
                if (rightIsConst && rightVal == 1) return new ConstantInt(0);
                // 0 % x = 0
                if (leftIsConst && leftVal == 0) return new ConstantInt(0);
                // x % x = 0
                if (left == right) return new ConstantInt(0);
                break;
                
            case AND:
                // x & 0 = 0
                if ((rightIsConst && rightVal == 0) || (leftIsConst && leftVal == 0)) {
                    return new ConstantInt(0);
                }
                // x & -1 = x (all bits set)
                if (rightIsConst && rightVal == -1) return left;
                if (leftIsConst && leftVal == -1) return right;
                // x & x = x
                if (left == right) return left;
                break;
                
            case OR:
                // x | 0 = x
                if (rightIsConst && rightVal == 0) return left;
                if (leftIsConst && leftVal == 0) return right;
                // x | -1 = -1
                if ((rightIsConst && rightVal == -1) || (leftIsConst && leftVal == -1)) {
                    return new ConstantInt(-1);
                }
                // x | x = x
                if (left == right) return left;
                break;
        }
        
        return null; // 无法简化
    }
    
    /**
     * 折叠比较指令
     */
    private Value foldIcmpInst(IcmpInst inst) {
        Value left = inst.getLeft();
        Value right = inst.getRight();
        IcmpInst.IcmpOp op = inst.getOp();
        
        // 如果两个操作数都是常量，直接计算结果
        if (left instanceof ConstantInt && right instanceof ConstantInt) {
            int leftVal = ((ConstantInt) left).getValue();
            int rightVal = ((ConstantInt) right).getValue();
            boolean result = computeIcmpOp(op, leftVal, rightVal);
            return new ConstantInt(1, result ? 1 : 0);
        }
        
        // 同值比较简化
        if (left == right) {
            switch (op) {
                case EQ:
                case SGE:
                case SLE:
                    return new ConstantInt(1, 1); // true
                case NE:
                case SGT:
                case SLT:
                    return new ConstantInt(1, 0); // false
            }
        }
        
        return null;
    }
    
    /**
     * 计算比较运算的结果
     */
    private boolean computeIcmpOp(IcmpInst.IcmpOp op, int left, int right) {
        switch (op) {
            case EQ:
                return left == right;
            case NE:
                return left != right;
            case SGT:
                return left > right;
            case SGE:
                return left >= right;
            case SLT:
                return left < right;
            case SLE:
                return left <= right;
            default:
                return false;
        }
    }
    
    /**
     * 折叠零扩展指令
     */
    private Value foldZextInst(ZextInst inst) {
        Value value = inst.getValue();
        
        if (value instanceof ConstantInt) {
            int val = ((ConstantInt) value).getValue();
            IntegerType targetType = inst.getTargetType();
            // 零扩展不改变正数的值
            return new ConstantInt(targetType.getBits(), val);
        }
        
        return null;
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
