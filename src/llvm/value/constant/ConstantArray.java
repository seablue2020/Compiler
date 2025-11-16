package llvm.value.constant;

import llvm.User;
import llvm.type.ArrayType;
import llvm.type.IntegerType;

import java.util.ArrayList;
import java.util.List;

public class ConstantArray extends User {
    private final List<ConstantInt> elements;

    public ConstantArray(ArrayType arrayType, List<ConstantInt> elements) {
        super(arrayType, "");
        this.elements = elements;
    }

    public List<ConstantInt> getElements() {
        return elements;
    }

    @Override
    public String toString() {
        if (elements == null || elements.isEmpty()) {
            return type.toString() + " zeroinitializer";
        }
        
        StringBuilder sb = new StringBuilder();
        sb.append(type.toString()).append(" [");
        for (int i = 0; i < elements.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(elements.get(i).toString());
        }
        sb.append("]");
        return sb.toString();
    }
}
