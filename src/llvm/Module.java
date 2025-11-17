package llvm;

import llvm.value.Function;
import llvm.value.GlobalValue;

import java.util.ArrayList;
import java.util.List;

public class Module extends Value {

    // 全局变量列表
    public final List<GlobalValue> globalVariables = new ArrayList<>();

    // 函数列表
    public final List<Function> functions = new ArrayList<>();
    
    public void addGlobalVariable(GlobalValue global) {
        globalVariables.add(global);
    }
    
    public void addFunction(Function function) {
        functions.add(function);
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        
        // Output builtin function declarations first
        for (Function func : functions) {
            if (func.isBuiltin()) {
                sb.append(func.toString()).append("\n");
            }
        }
        
        if (!functions.isEmpty() && functions.stream().anyMatch(Function::isBuiltin)) {
            sb.append("\n");
        }
        
        // Output global variables
        for (GlobalValue global : globalVariables) {
            sb.append(global.toString()).append("\n");
        }
        
        if (!globalVariables.isEmpty()) {
            sb.append("\n");
        }
        
        // Output function definitions
        for (Function func : functions) {
            if (!func.isBuiltin()) {
                sb.append(func.toString()).append("\n");
            }
        }
        
        return sb.toString();
    }
}

