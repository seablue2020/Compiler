package llvm.instruction;

import llvm.Value;
import llvm.type.FunctionType;

import java.util.ArrayList;
import java.util.List;

public class CallInst extends Instruction {
    private final Value callee;
    private final List<Value> arguments;

    public CallInst(Value callee, List<Value> arguments, String name) {
        super(((FunctionType) callee.getType()).getReturnType(), name);
        this.callee = callee;
        this.arguments = arguments;
        addOperand(callee);
        for (Value arg : arguments) {
            addOperand(arg);
        }
    }

    public Value getCallee() {
        return callee;
    }

    public List<Value> getArguments() {
        return arguments;
    }

    public List<Value> getArgs() {
        return arguments;
    }
    
    /**
     * 设置指定索引的参数，同时更新operands列表
     */
    public void setArgument(int index, Value value) {
        if (index >= 0 && index < arguments.size()) {
            arguments.set(index, value);
            // operands[0] 是 callee，所以参数在 operands[index+1]
            if (index + 1 < operands.size()) {
                operands.set(index + 1, value);
            }
        }
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        
        // Only add assignment if not void
        if (!type.isVoidType()) {
            sb.append(name).append(" = ");
        }
        
        sb.append("call ");
        sb.append(type.toString());
        sb.append(" ");
        sb.append(callee.getNameOrValue());
        sb.append("(");
        
        for (int i = 0; i < arguments.size(); i++) {
            if (i > 0) sb.append(", ");
            Value arg = arguments.get(i);
            sb.append(arg.getType().toString()).append(" ").append(arg.getNameOrValue());
        }
        
        sb.append(")");
        return sb.toString();
    }
}
