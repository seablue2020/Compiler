package llvm.instruction;

import llvm.Value;
import llvm.type.IntegerType;

public class ZextInst extends Instruction {
    private final Value value;
    private final IntegerType targetType;

    public ZextInst(Value value, IntegerType targetType, String name) {
        super(targetType, name);
        this.value = value;
        this.targetType = targetType;
        addOperand(value);
    }

    public Value getValue() {
        return value;
    }

    public IntegerType getTargetType() {
        return targetType;
    }

    @Override
    public String toString() {
        return name + " = zext " + value.getType().toString() + " " + 
               value.getNameOrValue() + " to " + targetType.toString();
    }
}
