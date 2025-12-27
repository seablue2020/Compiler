package llvm.instruction;

import llvm.Value;
import llvm.value.BasicBlock;
import llvm.type.VoidType;

public class BranchInst extends Instruction {
    private Value condition; // null for unconditional branch
    private final BasicBlock trueBlock;
    private final BasicBlock falseBlock; // null for unconditional branch

    // Unconditional branch
    public BranchInst(BasicBlock target) {
        super(VoidType.VOID, "");
        this.condition = null;
        this.trueBlock = target;
        this.falseBlock = null;
    }

    // Conditional branch
    public BranchInst(Value condition, BasicBlock trueBlock, BasicBlock falseBlock) {
        super(VoidType.VOID, "");
        this.condition = condition;
        this.trueBlock = trueBlock;
        this.falseBlock = falseBlock;
        addOperand(condition);
    }

    public boolean isConditional() {
        return condition != null;
    }

    public Value getCondition() {
        return condition;
    }

    public void setCondition(Value condition) {
        this.condition = condition;
        if (condition != null) {
            if (operands.isEmpty()) {
                operands.add(condition);
            } else {
                operands.set(0, condition);
            }
        }
    }

    public BasicBlock getTrueBlock() {
        return trueBlock;
    }

    public BasicBlock getFalseBlock() {
        return falseBlock;
    }

    @Override
    public String toString() {
        if (condition == null) {
            // Unconditional branch
            return "br label %" + trueBlock.getName();
        } else {
            // Conditional branch
            return "br " + condition.getType().toString() + " " + condition.getNameOrValue() +
                   ", label %" + trueBlock.getName() + ", label %" + falseBlock.getName();
        }
    }
}
