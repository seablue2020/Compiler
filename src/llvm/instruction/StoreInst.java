package llvm.instruction;

import llvm.Value;
import llvm.type.VoidType;

public class StoreInst extends Instruction {
    private Value value;
    private Value pointer;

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

    public void setValue(Value value) {
        this.value = value;
        if (operands.size() > 0) {
            operands.set(0, value);
        }
    }

    public void setPointer(Value pointer) {
        this.pointer = pointer;
        if (operands.size() > 1) {
            operands.set(1, pointer);
        }
    }

    @Override
    public String toString() {
        return "store " + value.getType().toString() + " " + value.getNameOrValue() + 
               ", " + pointer.getType().toString() + " " + pointer.getNameOrValue();
    }
}
