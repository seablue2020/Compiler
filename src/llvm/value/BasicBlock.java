package llvm.value;

import llvm.User;
import llvm.type.LabelType;
import llvm.instruction.Instruction;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class BasicBlock extends User {
    private final List<Instruction> instructions = new ArrayList<>();

    // 描述前驱块和后继块，用于数据流分析
    private final Set<BasicBlock> predecessors = new HashSet<>();
    private final Set<BasicBlock> successors = new HashSet<>();
    
    // 所属函数
    private Function parent;

    public BasicBlock(String label) {
        super(LabelType.LABEL, label);
    }

    public void addInstruction(Instruction inst) {
        instructions.add(inst);
        inst.setParent(this);
    }

    public void removeInstruction(Instruction inst) {
        instructions.remove(inst);
        inst.setParent(null);
    }

    public List<Instruction> getInstructions() {
        return instructions;
    }
    
    // ========== 前驱后继关系管理 ==========
    
    public void addPredecessor(BasicBlock bb) {
        predecessors.add(bb);
    }

    public void addSuccessor(BasicBlock bb) {
        successors.add(bb);
    }
    
    public void removePredecessor(BasicBlock bb) {
        predecessors.remove(bb);
    }
    
    public void removeSuccessor(BasicBlock bb) {
        successors.remove(bb);
    }
    
    public Set<BasicBlock> getPredecessors() {
        return predecessors;
    }
    
    public Set<BasicBlock> getSuccessors() {
        return successors;
    }
    
    /**
     * 建立当前块到目标块的边（当前块 -> 目标块）
     * 同时设置当前块的后继和目标块的前驱
     */
    public void linkTo(BasicBlock target) {
        this.addSuccessor(target);
        target.addPredecessor(this);
    }
    
    /**
     * 移除当前块到目标块的边
     */
    public void unlinkFrom(BasicBlock target) {
        this.removeSuccessor(target);
        target.removePredecessor(this);
    }
    
    // ========== 父函数管理 ==========
    
    public Function getParent() {
        return parent;
    }
    
    public void setParent(Function parent) {
        this.parent = parent;
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        sb.append(name).append(":\n");
        for (Instruction inst : instructions) {
            sb.append("  ").append(inst.toString()).append("\n");
        }
        return sb.toString();
    }
}
