package llvm.instruction;

import llvm.Value;
import llvm.type.PointerType;

public class LoadInst extends Instruction {
    private final Value pointer;

    public LoadInst(Value pointer, String name) {
        super(((PointerType) pointer.getType()).getPointToType(), name);
        this.pointer = pointer;
        addOperand(pointer);
    }

    public Value getPointer() {
        return pointer;
    }

    @Override
    public String toString() {
        return name + " = load " + type.toString() + ", " + 
               pointer.getType().toString() + " " + pointer.getNameOrValue();
    }
}
