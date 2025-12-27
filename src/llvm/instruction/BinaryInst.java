package llvm.instruction;

import llvm.Value;
import llvm.type.IntegerType;

public class BinaryInst extends Instruction {
    public enum BinaryOp {
        ADD("add"),
        SUB("sub"),
        MUL("mul"),
        SDIV("sdiv"),
        SREM("srem"),
        AND("and"),
        OR("or");

        private final String opName;

        BinaryOp(String opName) {
            this.opName = opName;
        }

        public String getOpName() {
            return opName;
        }
    }

    private final BinaryOp op;
    private Value left;
    private Value right;

    public BinaryInst(BinaryOp op, Value left, Value right, String name) {
        super(IntegerType.I32, name);
        this.op = op;
        this.left = left;
        this.right = right;
        addOperand(left);
        addOperand(right);
    }

    public BinaryOp getOp() {
        return op;
    }

    public Value getLeft() {
        return left;
    }

    public Value getRight() {
        return right;
    }

    public void setLeft(Value left) {
        this.left = left;
        if (operands.size() > 0) {
            operands.set(0, left);
        }
    }

    public void setRight(Value right) {
        this.right = right;
        if (operands.size() > 1) {
            operands.set(1, right);
        }
    }

    @Override
    public String toString() {
        return name + " = " + op.getOpName() + " " + 
               type.toString() + " " + left.getNameOrValue() + ", " + right.getNameOrValue();
    }
}
