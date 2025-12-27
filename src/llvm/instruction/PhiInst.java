package llvm.instruction;

import llvm.Value;
import llvm.type.ValueType;
import llvm.value.BasicBlock;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Phi 指令
 * 用于 SSA 形式中，根据控制流来源选择不同的值
 * 
 * 语法: %result = phi type [val1, %bb1], [val2, %bb2], ...
 */
public class PhiInst extends Instruction {
    
    /** 存储 (基本块 -> 值) 的映射 */
    private final Map<BasicBlock, Value> incomingValues = new HashMap<>();
    
    /** 保持插入顺序的基本块列表 */
    private final List<BasicBlock> incomingBlocks = new ArrayList<>();
    
    public PhiInst(ValueType type, String name) {
        super(type, name);
    }
    
    /**
     * 添加一个来源值
     * @param value 值
     * @param block 来源基本块
     */
    public void addIncoming(Value value, BasicBlock block) {
        if (!incomingValues.containsKey(block)) {
            incomingBlocks.add(block);
        }
        incomingValues.put(block, value);
        addOperand(value);
    }
    
    /**
     * 获取指定基本块对应的值
     */
    public Value getValueForBlock(BasicBlock block) {
        return incomingValues.get(block);
    }
    
    /**
     * 设置指定基本块对应的值
     */
    public void setValueForBlock(BasicBlock block, Value value) {
        incomingValues.put(block, value);
    }
    
    /**
     * 获取所有来源基本块
     */
    public List<BasicBlock> getIncomingBlocks() {
        return incomingBlocks;
    }
    
    /**
     * 获取来源值映射
     */
    public Map<BasicBlock, Value> getIncomingValues() {
        return incomingValues;
    }
    
    /**
     * 获取来源数量
     */
    public int getNumIncoming() {
        return incomingBlocks.size();
    }
    
    /**
     * 移除指定基本块的来源
     */
    public void removeIncoming(BasicBlock block) {
        if (incomingValues.containsKey(block)) {
            incomingValues.remove(block);
            incomingBlocks.remove(block);
        }
    }
    
    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        sb.append(name).append(" = phi ").append(type.toString()).append(" ");
        
        boolean first = true;
        for (BasicBlock block : incomingBlocks) {
            if (!first) {
                sb.append(", ");
            }
            first = false;
            
            Value val = incomingValues.get(block);
            sb.append("[ ").append(val.getNameOrValue()).append(", %").append(block.getName()).append(" ]");
        }
        
        return sb.toString();
    }
}
