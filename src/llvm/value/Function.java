package llvm.value;

import llvm.User;
import llvm.type.FunctionType;
import llvm.instruction.Instruction;

import java.util.ArrayList;
import java.util.List;

public class Function extends User {
    private final List<Argument> arguments = new ArrayList<>();
    private final List<BasicBlock> basicBlocks = new ArrayList<>();
    private final boolean isBuiltin;

    public Function(FunctionType functionType, String name, boolean isBuiltin) {
        super(functionType, name);
        this.isBuiltin = isBuiltin;
    }

    public void addArgument(Argument arg) {
        arguments.add(arg);
    }

    public List<Argument> getArguments() {
        return arguments;
    }

    public void addBasicBlock(BasicBlock bb) {
        basicBlocks.add(bb);
        bb.setParent(this);
    }

    public List<BasicBlock> getBasicBlocks() {
        return basicBlocks;
    }

    public boolean isBuiltin() {
        return isBuiltin;
    }

    public FunctionType getFunctionType() {
        return (FunctionType) type;
    }
    
    /**
     * 打印控制流图信息（用于调试）
     */
    public String printCFG() {
        StringBuilder sb = new StringBuilder();
        sb.append("CFG for ").append(name).append(":\n");
        for (BasicBlock bb : basicBlocks) {
            sb.append("  ").append(bb.getName()).append(":\n");
            sb.append("    predecessors: ");
            for (BasicBlock pred : bb.getPredecessors()) {
                sb.append(pred.getName()).append(" ");
            }
            sb.append("\n");
            sb.append("    successors: ");
            for (BasicBlock succ : bb.getSuccessors()) {
                sb.append(succ.getName()).append(" ");
            }
            sb.append("\n");
        }
        return sb.toString();
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        
        if (isBuiltin) {
            // Declaration only for builtin functions
            sb.append("declare ");
            sb.append(getFunctionType().getReturnType().toString());
            sb.append(" ");
            sb.append(name);
            sb.append("(");
            List<llvm.type.ValueType> paramTypes = getFunctionType().getParamTypes();
            for (int i = 0; i < paramTypes.size(); i++) {
                if (i > 0) sb.append(", ");
                sb.append(paramTypes.get(i).toString());
            }
            sb.append(")");
        } else {
            // Full definition
            sb.append("define ");
            sb.append(getFunctionType().getReturnType().toString());
            sb.append(" ");
            sb.append(name);
            sb.append("(");
            for (int i = 0; i < arguments.size(); i++) {
                if (i > 0) sb.append(", ");
                sb.append(arguments.get(i).toString());
            }
            sb.append(") {\n");
            
            for (BasicBlock bb : basicBlocks) {
                sb.append(bb.toString());
            }
            
            sb.append("}\n");
        }
        
        return sb.toString();
    }
}
