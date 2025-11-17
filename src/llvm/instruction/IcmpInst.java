package llvm.instruction;

import llvm.Value;
import llvm.type.IntegerType;

public class IcmpInst extends Instruction {
    public enum IcmpOp {
        EQ("eq"),   // equal
        NE("ne"),   // not equal
        SGT("sgt"), // signed greater than
        SGE("sge"), // signed greater or equal
        SLT("slt"), // signed less than
        SLE("sle"); // signed less or equal

        private final String opName;

        IcmpOp(String opName) {
            this.opName = opName;
        }

        public String getOpName() {
            return opName;
        }
    }

    private final IcmpOp op;
    private final Value left;
    private final Value right;

    public IcmpInst(IcmpOp op, Value left, Value right, String name) {
        super(IntegerType.I1, name);
        this.op = op;
        this.left = left;
        this.right = right;
        addOperand(left);
        addOperand(right);
    }

    public IcmpOp getOp() {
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
        return name + " = icmp " + op.getOpName() + " " + 
               left.getType().toString() + " " + left.getNameOrValue() + ", " + right.getNameOrValue();
    }
}
