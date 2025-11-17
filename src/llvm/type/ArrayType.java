package llvm.type;

/**
 * 数组类型
 */
public class ArrayType extends ValueType {
    private final ValueType elementType; // 元素类型
    private final int numElements;       // 元素数量

    public ArrayType(ValueType elementType, int numElements) {
        this.elementType = elementType;
        this.numElements = numElements;
    }
    
    public ValueType getElementType() {
        return elementType;
    }
    
    public int getNumElements() {
        return numElements;
    }

    @Override
    public String toString() {
        return "[" + numElements + " x " + elementType.toString() + "]";
    }
}
