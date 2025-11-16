package llvm.value;

import llvm.User;
import llvm.type.PointerType;
import llvm.type.ValueType;
import llvm.Value;

public class GlobalValue extends User {
    private Value initializer;
    private final boolean isConstant;

    public GlobalValue(ValueType valueType, String name, boolean isConstant) {
        super(new PointerType(valueType), name);
        this.isConstant = isConstant;
        this.initializer = null;
    }

    public void setInitializer(Value init) {
        this.initializer = init;
    }

    public Value getInitializer() {
        return initializer;
    }

    public boolean isConstant() {
        return isConstant;
    }
    
    public ValueType getValueType() {
        return ((PointerType) type).getPointToType();
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        sb.append(name).append(" = ");
        if (isConstant) {
            sb.append("constant ");
        } else {
            sb.append("global ");
        }
        
        if (initializer != null) {
            sb.append(initializer.toString());
        } else {
            sb.append(getValueType().toString()).append(" 0");
        }
        
        return sb.toString();
    }
}
