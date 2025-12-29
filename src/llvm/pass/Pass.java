package llvm.pass;

import llvm.Module;
import llvm.value.Function;

/**
 * Pass 基类
 * 所有优化 Pass 都需要继承此类
 */
public abstract class Pass {
    
    protected final String name;
    protected boolean debugMode = false;
    
    public Pass(String name) {
        this.name = name;
    }
    
    public String getName() {
        return name;
    }
    
    /**
     * 设置调试模式
     */
    public void setDebugMode(boolean debug) {
        this.debugMode = debug;
    }
    
    /**
     * 在整个模块上运行 Pass
     * @param module LLVM IR 模块
     * @return 如果进行了修改返回 true，否则返回 false
     */
    public boolean runOnModule(Module module) {
        boolean changed = false;
        for (Function func : module.functions) {
            if (!func.isBuiltin()) {
                changed |= runOnFunction(func);
            }
        }
        return changed;
    }
    
    /**
     * 在单个函数上运行 Pass
     * @param func 函数
     * @return 如果进行了修改返回 true，否则返回 false
     */
    public abstract boolean runOnFunction(Function func);
}
