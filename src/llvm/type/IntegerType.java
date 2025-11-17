package llvm.type;

public class IntegerType extends ValueType {
    private final int bits; // 我们的文法里目前支持的是int32

    public IntegerType(int bits) {
        this.bits = bits;
    }
    
    public int getBits() {
        return bits;
    }

    @Override
    public String toString() {
        return "i" + bits;
    }
    
    // Common types
    public static final IntegerType I32 = new IntegerType(32);
    public static final IntegerType I1 = new IntegerType(1);
}
