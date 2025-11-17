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
    private final Value left;
    private final Value right;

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

    @Override
    public String toString() {
        return name + " = " + op.getOpName() + " " + 
               type.toString() + " " + left.getNameOrValue() + ", " + right.getNameOrValue();
    }
}
