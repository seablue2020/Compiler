package llvm.type;

import java.util.List;

/**
 * 函数类型
 */
public class FunctionType extends ValueType {
    private final ValueType returnType;
    private final List<ValueType> paramTypes;

    public FunctionType(ValueType returnType, List<ValueType> paramTypes) {
        this.returnType = returnType;
        this.paramTypes = paramTypes;
    }

    public ValueType getReturnType() {
        return returnType;
    }

    public List<ValueType> getParamTypes() {
        return paramTypes;
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        sb.append(returnType.toString()).append(" (");
        for (int i = 0; i < paramTypes.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(paramTypes.get(i).toString());
        }
        sb.append(")");
        return sb.toString();
    }
}
