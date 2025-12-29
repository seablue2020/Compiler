package llvm.pass;

import llvm.Module;
import java.util.ArrayList;
import java.util.List;

/**
 * Pass 管理器
 * 负责注册和运行所有优化 Pass
 */
public class PassManager {
    
    private final List<Pass> passes = new ArrayList<>();
    private boolean debugMode = false;
    
    /**
     * 添加一个 Pass
     */
    public void addPass(Pass pass) {
        passes.add(pass);
    }
    
    /**
     * 设置调试模式
     */
    public void setDebugMode(boolean debug) {
        this.debugMode = debug;
    }
    
    /**
     * 运行所有 Pass
     * @param module LLVM IR 模块
     * @return 是否有任何修改
     */
    public boolean run(Module module) {
        boolean changed = false;
        
        for (Pass pass : passes) {
            // 传递调试模式给每个 Pass
            pass.setDebugMode(debugMode);
            
            if (debugMode) {
                System.out.println("[PassManager] Running pass: " + pass.getName());
            }
            
            boolean passChanged = pass.runOnModule(module);
            changed |= passChanged;
            
            if (debugMode && passChanged) {
                System.out.println("[PassManager] Pass " + pass.getName() + " made changes");
            }
        }
        
        return changed;
    }
    
    /**
     * 迭代运行所有 Pass 直到不再有变化
     * @param module LLVM IR 模块
     * @param maxIterations 最大迭代次数
     * @return 总共进行的迭代次数
     */
    public int runUntilFixpoint(Module module, int maxIterations) {
        int iterations = 0;
        
        while (iterations < maxIterations) {
            boolean changed = run(module);
            iterations++;
            
            if (!changed) {
                break;
            }
            
            if (debugMode) {
                System.out.println("[PassManager] Iteration " + iterations + " completed, changes made");
            }
        }
        
        if (debugMode) {
            System.out.println("[PassManager] Finished after " + iterations + " iterations");
        }
        
        return iterations;
    }
    
    /**
     * 获取已注册的 Pass 数量
     */
    public int getPassCount() {
        return passes.size();
    }
    
    /**
     * 清空所有 Pass
     */
    public void clear() {
        passes.clear();
    }
}
