package llvm.type;

/**
 * 指针类型
 */
public class PointerType extends ValueType{

    // 指向的类型
    public ValueType pointToType;

    public PointerType(ValueType pointToType) {
        this.pointToType = pointToType;
    }

    public ValueType getPointToType() {
        return pointToType;
    }

    @Override
    public String toString() {
        return pointToType.toString() + "*";
    }
}
