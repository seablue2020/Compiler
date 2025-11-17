package llvm.instruction;

import llvm.type.PointerType;
import llvm.type.ValueType;

public class AllocaInst extends Instruction {
    private final ValueType allocatedType;

    public AllocaInst(ValueType allocatedType, String name) {
        super(new PointerType(allocatedType), name);
        this.allocatedType = allocatedType;
    }

    public ValueType getAllocatedType() {
        return allocatedType;
    }

    @Override
    public String toString() {
        return name + " = alloca " + allocatedType.toString();
    }
}
