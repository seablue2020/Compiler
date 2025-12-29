package llvm.pass;

import llvm.instruction.Instruction;
import llvm.instruction.PhiInst;
import llvm.value.BasicBlock;
import llvm.value.Function;

import java.util.*;

/**
 * 死代码块消除 Pass
 * 删除不可达的基本块（没有前驱的非入口块）
 */
public class DeadBlockEliminationPass extends Pass {
    
    public DeadBlockEliminationPass() {
        super("DeadBlockElimination");
    }
    
    @Override
    public boolean runOnFunction(Function func) {
        if (func.getBasicBlocks().isEmpty()) {
            return false;
        }
        
        // 找出从入口块可达的所有基本块
        Set<BasicBlock> reachable = new HashSet<>();
        Queue<BasicBlock> worklist = new LinkedList<>();
        
        BasicBlock entry = func.getBasicBlocks().get(0);
        worklist.add(entry);
        reachable.add(entry);
        
        while (!worklist.isEmpty()) {
            BasicBlock bb = worklist.poll();
            for (BasicBlock succ : bb.getSuccessors()) {
                if (!reachable.contains(succ)) {
                    reachable.add(succ);
                    worklist.add(succ);
                }
            }
        }
        
        // 删除不可达的基本块
        List<BasicBlock> toRemove = new ArrayList<>();
        for (BasicBlock bb : func.getBasicBlocks()) {
            if (!reachable.contains(bb)) {
                toRemove.add(bb);
            }
        }
        
        // 执行删除
        for (BasicBlock bb : toRemove) {
            // 更新后继块中的 PHI 指令，移除来自被删除块的入边
            for (BasicBlock succ : new ArrayList<>(bb.getSuccessors())) {
                for (Instruction inst : succ.getInstructions()) {
                    if (inst instanceof PhiInst) {
                        ((PhiInst) inst).removeIncoming(bb);
                    }
                }
                bb.unlinkFrom(succ);
            }
            // 断开前驱边
            for (BasicBlock pred : new ArrayList<>(bb.getPredecessors())) {
                pred.unlinkFrom(bb);
            }
            // 从函数中移除
            func.getBasicBlocks().remove(bb);;
        }
        
        return !toRemove.isEmpty();
    }
}
