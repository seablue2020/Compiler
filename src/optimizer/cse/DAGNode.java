package optimizer.cse;

import llvm.Value;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * DAG 节点类
 * 用于表示表达式的有向无环图节点
 */
public class DAGNode {
    
    /** 操作类型：add, sub, mul, sdiv, srem, icmp, gep, load, const, var 等 */
    private final String op;
    
    /** 左操作数节点（一元操作或叶子节点时为 null） */
    private DAGNode left;
    
    /** 右操作数节点（一元操作或叶子节点时为 null） */
    private DAGNode right;
    
    /** 额外信息（如 icmp 的比较类型，常量值等） */
    private String extra;
    
    /** 关联的 LLVM Value（表示此节点计算结果的值） */
    private Value value;
    
    /** 所有等价的 Value（多个表达式计算相同结果时） */
    private final List<Value> equivalentValues = new ArrayList<>();
    
    /** 节点唯一标识符 */
    private final int id;
    
    /** 全局 ID 计数器 */
    private static int idCounter = 0;
    
    /**
     * 创建叶子节点（变量或常量）
     */
    public DAGNode(String op, Value value) {
        this.id = idCounter++;
        this.op = op;
        this.value = value;
        this.left = null;
        this.right = null;
        this.extra = null;
        if (value != null) {
            this.equivalentValues.add(value);
        }
    }
    
    /**
     * 创建二元操作节点
     */
    public DAGNode(String op, DAGNode left, DAGNode right) {
        this.id = idCounter++;
        this.op = op;
        this.left = left;
        this.right = right;
        this.extra = null;
        this.value = null;
    }
    
    /**
     * 创建带额外信息的二元操作节点
     */
    public DAGNode(String op, DAGNode left, DAGNode right, String extra) {
        this.id = idCounter++;
        this.op = op;
        this.left = left;
        this.right = right;
        this.extra = extra;
        this.value = null;
    }
    
    // Getters and Setters
    
    public int getId() {
        return id;
    }
    
    public String getOp() {
        return op;
    }
    
    public DAGNode getLeft() {
        return left;
    }
    
    public DAGNode getRight() {
        return right;
    }
    
    public String getExtra() {
        return extra;
    }
    
    public void setExtra(String extra) {
        this.extra = extra;
    }
    
    public Value getValue() {
        return value;
    }
    
    public void setValue(Value value) {
        this.value = value;
        if (value != null && !equivalentValues.contains(value)) {
            equivalentValues.add(value);
        }
    }
    
    public List<Value> getEquivalentValues() {
        return equivalentValues;
    }
    
    public void addEquivalentValue(Value value) {
        if (value != null && !equivalentValues.contains(value)) {
            equivalentValues.add(value);
        }
    }
    
    /**
     * 判断是否为叶子节点
     */
    public boolean isLeaf() {
        return left == null && right == null;
    }
    
    /**
     * 判断是否为常量节点
     */
    public boolean isConstant() {
        return "const".equals(op);
    }
    
    /**
     * 判断是否为变量节点
     */
    public boolean isVariable() {
        return "var".equals(op);
    }
    
    /**
     * 判断两个节点是否表示相同的表达式
     * 用于查找公共子表达式
     */
    public boolean isEquivalent(DAGNode other) {
        if (other == null) return false;
        if (this == other) return true;
        
        // 操作类型必须相同
        if (!op.equals(other.op)) return false;
        
        // 额外信息必须相同
        if (!Objects.equals(extra, other.extra)) return false;
        
        // 叶子节点比较 value
        if (isLeaf()) {
            return Objects.equals(value, other.value);
        }
        
        // 非叶子节点比较子节点
        // 对于可交换操作（add, mul），还需要考虑操作数交换的情况
        if (isCommutative()) {
            return (Objects.equals(left, other.left) && Objects.equals(right, other.right)) ||
                   (Objects.equals(left, other.right) && Objects.equals(right, other.left));
        } else {
            return Objects.equals(left, other.left) && Objects.equals(right, other.right);
        }
    }
    
    /**
     * 判断操作是否可交换
     */
    private boolean isCommutative() {
        return "add".equals(op) || "mul".equals(op) || 
               "and".equals(op) || "or".equals(op) || "xor".equals(op);
    }
    
    /**
     * 计算节点的哈希键，用于快速查找
     */
    public String getHashKey() {
        if (isLeaf()) {
            return op + ":" + (value != null ? value.getName() : "null");
        }
        
        int leftId = left != null ? left.getId() : -1;
        int rightId = right != null ? right.getId() : -1;
        
        // 对于可交换操作，使用排序后的操作数 ID
        if (isCommutative() && leftId > rightId) {
            int temp = leftId;
            leftId = rightId;
            rightId = temp;
        }
        
        String key = op + ":" + leftId + ":" + rightId;
        if (extra != null) {
            key += ":" + extra;
        }
        return key;
    }
    
    @Override
    public String toString() {
        if (isLeaf()) {
            return "Node" + id + "(" + op + ", " + (value != null ? value.getName() : "null") + ")";
        }
        return "Node" + id + "(" + op + ", Node" + (left != null ? left.getId() : "null") + 
               ", Node" + (right != null ? right.getId() : "null") + 
               (extra != null ? ", " + extra : "") + ")";
    }
    
    /**
     * 重置 ID 计数器（用于测试）
     */
    public static void resetIdCounter() {
        idCounter = 0;
    }
}
