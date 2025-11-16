package llvm.value.constant;

import llvm.User;
import llvm.type.IntegerType;

public class ConstantInt extends User {
    private final int value;

    public ConstantInt(int value) {
        super(IntegerType.I32, String.valueOf(value));
        this.value = value;
    }
    
    public ConstantInt(int bits, int value) {
        super(new IntegerType(bits), String.valueOf(value));
        this.value = value;
    }

    public int getValue() {
        return value;
    }

    @Override
    public String getNameOrValue() {
        return String.valueOf(value);
    }
    
    @Override
    public String toString() {
        return type.toString() + " " + value;
    }
    
    // Static factory methods for common values
    public static final ConstantInt ZERO = new ConstantInt(0);
    public static final ConstantInt ONE = new ConstantInt(1);
    public static final ConstantInt TRUE = new ConstantInt(1, 1);
    public static final ConstantInt FALSE = new ConstantInt(1, 0);
}
