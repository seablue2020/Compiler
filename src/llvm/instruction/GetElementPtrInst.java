package llvm.instruction;

import llvm.Value;
import llvm.type.PointerType;
import llvm.type.ArrayType;
import llvm.type.ValueType;

import java.util.List;

public class GetElementPtrInst extends Instruction {
    private Value pointer;
    private final List<Value> indices;

    public GetElementPtrInst(Value pointer, List<Value> indices, String name) {
        super(computeResultType(pointer, indices), name);
        this.pointer = pointer;
        this.indices = indices;
        addOperand(pointer);
        for (Value index : indices) {
            addOperand(index);
        }
    }

    private static ValueType computeResultType(Value pointer, List<Value> indices) {
        ValueType currentType = ((PointerType) pointer.getType()).getPointToType();
        
        for (int i = 1; i < indices.size(); i++) {
            if (currentType instanceof ArrayType) {
                currentType = ((ArrayType) currentType).getElementType();
            }
        }
        
        return new PointerType(currentType);
    }

    public Value getPointer() {
        return pointer;
    }

    public void setPointer(Value pointer) {
        this.pointer = pointer;
        if (operands.size() > 0) {
            operands.set(0, pointer);
        }
    }

    public List<Value> getIndices() {
        return indices;
    }
    
    /**
     * 设置指定索引的index值，同时更新operands列表
     */
    public void setIndex(int index, Value value) {
        if (index >= 0 && index < indices.size()) {
            indices.set(index, value);
            // operands[0] 是 pointer，所以 indices 在 operands[index+1]
            if (index + 1 < operands.size()) {
                operands.set(index + 1, value);
            }
        }
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        sb.append(name).append(" = getelementptr ");
        
        // Get the base type
        ValueType baseType = ((PointerType) pointer.getType()).getPointToType();
        sb.append(baseType.toString()).append(", ");
        
        // Add pointer
        sb.append(pointer.getType().toString()).append(" ").append(pointer.getNameOrValue());
        
        // Add indices
        for (Value index : indices) {
            sb.append(", ");
            sb.append(index.getType().toString()).append(" ").append(index.getNameOrValue());
        }
        
        return sb.toString();
    }
}
