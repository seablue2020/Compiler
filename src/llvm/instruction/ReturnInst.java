package llvm.instruction;

import llvm.Value;
import llvm.type.VoidType;

public class ReturnInst extends Instruction {
    private Value returnValue; // null for void return

    public ReturnInst() {
        super(VoidType.VOID, "");
        this.returnValue = null;
    }

    public ReturnInst(Value returnValue) {
        super(VoidType.VOID, "");
        this.returnValue = returnValue;
        if (returnValue != null) {
            addOperand(returnValue);
        }
    }

    public Value getReturnValue() {
        return returnValue;
    }

    public Value getValue() {
        return returnValue;
    }

    public void setValue(Value value) {
        this.returnValue = value;
        if (value != null) {
            if (operands.isEmpty()) {
                operands.add(value);
            } else {
                operands.set(0, value);
            }
        }
    }

    @Override
    public String toString() {
        if (returnValue == null) {
            return "ret void";
        } else {
            return "ret " + returnValue.getType().toString() + " " + returnValue.getNameOrValue();
        }
    }
}
