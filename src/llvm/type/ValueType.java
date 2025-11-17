package llvm.type;

public abstract class ValueType {
    public abstract String toString();
    
    public boolean isIntegerType() {
        return this instanceof IntegerType;
    }
    
    public boolean isVoidType() {
        return this instanceof VoidType;
    }
    
    public boolean isPointerType() {
        return this instanceof PointerType;
    }
    
    public boolean isArrayType() {
        return this instanceof ArrayType;
    }
    
    public boolean isFunctionType() {
        return this instanceof FunctionType;
    }
}
