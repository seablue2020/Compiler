package optimizer.cse;

import llvm.Value;
import llvm.instruction.*;
import llvm.value.BasicBlock;
import llvm.value.constant.ConstantInt;

import java.util.HashMap;
import java.util.Map;

/**
 * DAG 构建器
 * 从基本块的指令序列构建 DAG，识别公共子表达式
 */
public class DAGBuilder {
    
    /** Value 到 DAGNode 的映射 */
    private final Map<Value, DAGNode> valueToNode = new HashMap<>();
    
    /** 表达式哈希键到 DAGNode 的映射，用于查找公共子表达式 */
    private final Map<String, DAGNode> exprToNode = new HashMap<>();
    
    /** 公共子表达式替换映射：原 Value -> 替换为的 Value */
    private final Map<Value, Value> replacements = new HashMap<>();
    
    /**
     * 为基本块构建 DAG
     * @param block 基本块
     * @return 发现的公共子表达式替换映射
     */
    public Map<Value, Value> buildDAG(BasicBlock block) {
        // 重置状态
        valueToNode.clear();
        exprToNode.clear();
        replacements.clear();
        DAGNode.resetIdCounter();
        
        // 遍历基本块中的每条指令
        for (Instruction inst : block.getInstructions()) {
            processInstruction(inst);
        }
        
        return new HashMap<>(replacements);
    }
    
    /**
     * 处理单条指令
     */
    private void processInstruction(Instruction inst) {
        if (inst instanceof BinaryInst) {
            processBinaryInst((BinaryInst) inst);
        } else if (inst instanceof IcmpInst) {
            processIcmpInst((IcmpInst) inst);
        } else if (inst instanceof GetElementPtrInst) {
            processGepInst((GetElementPtrInst) inst);
        } else if (inst instanceof LoadInst) {
            processLoadInst((LoadInst) inst);
        } else if (inst instanceof StoreInst) {
            processStoreInst((StoreInst) inst);
        } else if (inst instanceof AllocaInst) {
            processAllocaInst((AllocaInst) inst);
        } else if (inst instanceof CallInst) {
            processCallInst((CallInst) inst);
        }
        // 其他指令（branch, return, zext 等）不参与 CSE
    }
    
    /**
     * 处理二元运算指令
     */
    private void processBinaryInst(BinaryInst inst) {
        Value left = inst.getLeft();
        Value right = inst.getRight();
        String op = getOpName(inst.getOp());
        
        // 获取或创建操作数的 DAG 节点
        DAGNode leftNode = getOrCreateNode(left);
        DAGNode rightNode = getOrCreateNode(right);
        
        // 创建临时节点用于计算哈希键
        DAGNode tempNode = new DAGNode(op, leftNode, rightNode);
        String hashKey = tempNode.getHashKey();
        
        // 检查是否存在相同的表达式
        if (exprToNode.containsKey(hashKey)) {
            // 找到公共子表达式
            DAGNode existingNode = exprToNode.get(hashKey);
            Value existingValue = existingNode.getValue();
            
            if (existingValue != null && existingValue != inst) {
                // 记录替换
                replacements.put(inst, existingValue);
                existingNode.addEquivalentValue(inst);
            }
            
            // 将当前指令映射到已存在的节点
            valueToNode.put(inst, existingNode);
        } else {
            // 新表达式，创建新节点
            tempNode.setValue(inst);
            exprToNode.put(hashKey, tempNode);
            valueToNode.put(inst, tempNode);
        }
    }
    
    /**
     * 处理比较指令
     */
    private void processIcmpInst(IcmpInst inst) {
        Value left = inst.getLeft();
        Value right = inst.getRight();
        String op = "icmp";
        String extra = inst.getOp().name();  // 比较类型作为额外信息
        
        DAGNode leftNode = getOrCreateNode(left);
        DAGNode rightNode = getOrCreateNode(right);
        
        DAGNode tempNode = new DAGNode(op, leftNode, rightNode, extra);
        String hashKey = tempNode.getHashKey();
        
        if (exprToNode.containsKey(hashKey)) {
            DAGNode existingNode = exprToNode.get(hashKey);
            Value existingValue = existingNode.getValue();
            
            if (existingValue != null && existingValue != inst) {
                replacements.put(inst, existingValue);
                existingNode.addEquivalentValue(inst);
            }
            valueToNode.put(inst, existingNode);
        } else {
            tempNode.setValue(inst);
            exprToNode.put(hashKey, tempNode);
            valueToNode.put(inst, tempNode);
        }
    }
    
    /**
     * 处理 GEP 指令
     * GEP 指令可以进行 CSE，只要索引相同
     */
    private void processGepInst(GetElementPtrInst inst) {
        Value pointer = inst.getPointer();
        
        // 构建 GEP 的哈希键
        StringBuilder keyBuilder = new StringBuilder("gep:");
        DAGNode ptrNode = getOrCreateNode(pointer);
        keyBuilder.append(ptrNode.getId());
        
        for (Value index : inst.getIndices()) {
            DAGNode indexNode = getOrCreateNode(index);
            keyBuilder.append(":").append(indexNode.getId());
        }
        
        String hashKey = keyBuilder.toString();
        
        if (exprToNode.containsKey(hashKey)) {
            DAGNode existingNode = exprToNode.get(hashKey);
            Value existingValue = existingNode.getValue();
            
            if (existingValue != null && existingValue != inst) {
                replacements.put(inst, existingValue);
                existingNode.addEquivalentValue(inst);
            }
            valueToNode.put(inst, existingNode);
        } else {
            // GEP 节点比较特殊，使用 ptrNode 作为 left
            DAGNode gepNode = new DAGNode("gep", ptrNode, null);
            gepNode.setExtra(hashKey);  // 使用完整的 key 作为 extra
            gepNode.setValue(inst);
            exprToNode.put(hashKey, gepNode);
            valueToNode.put(inst, gepNode);
        }
    }
    
    /**
     * 处理 Load 指令
     * Load 指令一般不进行 CSE，因为内存可能被 Store 修改
     * 但可以记录节点用于后续分析
     */
    private void processLoadInst(LoadInst inst) {
        // 简单处理：为 Load 创建新节点，不进行 CSE
        // 更复杂的实现可以进行内存别名分析
        DAGNode loadNode = new DAGNode("load", inst);
        valueToNode.put(inst, loadNode);
    }
    
    /**
     * 处理 Store 指令
     * Store 会使相关的 Load 失效
     */
    private void processStoreInst(StoreInst inst) {
        // Store 可能会影响内存，简单实现中我们不追踪
        // 更复杂的实现可以进行内存别名分析来判断哪些 Load 需要失效
    }
    
    /**
     * 处理 Alloca 指令
     */
    private void processAllocaInst(AllocaInst inst) {
        // Alloca 创建新的内存位置，作为变量节点
        DAGNode allocaNode = new DAGNode("alloca", inst);
        valueToNode.put(inst, allocaNode);
    }
    
    /**
     * 处理 Call 指令
     * Call 可能有副作用，不进行 CSE
     */
    private void processCallInst(CallInst inst) {
        // Call 可能修改全局状态和内存，不进行 CSE
        // 创建新节点
        DAGNode callNode = new DAGNode("call", inst);
        valueToNode.put(inst, callNode);
    }
    
    /**
     * 获取或创建 Value 对应的 DAG 节点
     */
    private DAGNode getOrCreateNode(Value value) {
        if (valueToNode.containsKey(value)) {
            return valueToNode.get(value);
        }
        
        DAGNode node;
        if (value instanceof ConstantInt) {
            // 常量节点
            node = new DAGNode("const", value);
            // 常量可以共享节点
            String constKey = "const:" + ((ConstantInt) value).getValue();
            if (exprToNode.containsKey(constKey)) {
                node = exprToNode.get(constKey);
                node.addEquivalentValue(value);
            } else {
                exprToNode.put(constKey, node);
            }
        } else {
            // 变量节点（参数、全局变量等）
            node = new DAGNode("var", value);
        }
        
        valueToNode.put(value, node);
        return node;
    }
    
    /**
     * 获取二元操作的名称
     */
    private String getOpName(BinaryInst.BinaryOp op) {
        switch (op) {
            case ADD: return "add";
            case SUB: return "sub";
            case MUL: return "mul";
            case SDIV: return "sdiv";
            case SREM: return "srem";
            case AND: return "and";
            case OR: return "or";
            default: return op.name().toLowerCase();
        }
    }
    
    /**
     * 获取替换映射
     */
    public Map<Value, Value> getReplacements() {
        return new HashMap<>(replacements);
    }
}
