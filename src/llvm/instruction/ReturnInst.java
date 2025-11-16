package llvm.instruction;

import llvm.Value;
import llvm.type.VoidType;

public class ReturnInst extends Instruction {
    private final Value returnValue; // null for void return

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

    @Override
    public String toString() {
        if (returnValue == null) {
            return "ret void";
        } else {
            return "ret " + returnValue.getType().toString() + " " + returnValue.getNameOrValue();
        }
    }
}
