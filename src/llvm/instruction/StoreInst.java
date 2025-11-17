package llvm.instruction;

import llvm.Value;
import llvm.type.VoidType;

public class StoreInst extends Instruction {
    private final Value value;
    private final Value pointer;

    public StoreInst(Value value, Value pointer) {
        super(VoidType.VOID, "");
        this.value = value;
        this.pointer = pointer;
        addOperand(value);
        addOperand(pointer);
    }

    public Value getValue() {
        return value;
    }

    public Value getPointer() {
        return pointer;
    }

    @Override
    public String toString() {
        return "store " + value.getType().toString() + " " + value.getNameOrValue() + 
               ", " + pointer.getType().toString() + " " + pointer.getNameOrValue();
    }
}
