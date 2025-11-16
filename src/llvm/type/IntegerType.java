package llvm.type;

public class IntegerType {
    private final int bits; // 我们的文法里目前支持的是int32

    public IntegerType(int bits) {
        this.bits = bits;
    }

    @Override
    public String toString() {
        return "i" + bits;
    }
}
