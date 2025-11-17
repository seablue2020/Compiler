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
