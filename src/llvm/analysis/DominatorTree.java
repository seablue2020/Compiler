package llvm.analysis;

import llvm.value.BasicBlock;
import llvm.value.Function;

import java.util.*;

/**
 * 支配树分析
 * 使用 Lengauer-Tarjan 算法的简化版本计算支配关系
 */
public class DominatorTree {
    
    private final Function function;
    
    /** 立即支配者映射: block -> idom(block) */
    private final Map<BasicBlock, BasicBlock> idom = new HashMap<>();
    
    /** 支配树的子节点: block -> children in dominator tree */
    private final Map<BasicBlock, Set<BasicBlock>> domTreeChildren = new HashMap<>();
    
    /** 支配边界: block -> dominance frontier of block */
    private final Map<BasicBlock, Set<BasicBlock>> dominanceFrontier = new HashMap<>();
    
    /** 基本块的逆后序编号 */
    private final Map<BasicBlock, Integer> rpoNumber = new HashMap<>();
    
    /** 逆后序遍历顺序 */
    private final List<BasicBlock> rpoOrder = new ArrayList<>();
    
    public DominatorTree(Function function) {
        this.function = function;
        compute();
    }
    
    /**
     * 计算支配树
     */
    private void compute() {
        List<BasicBlock> blocks = function.getBasicBlocks();
        if (blocks.isEmpty()) {
            return;
        }
        
        BasicBlock entry = blocks.get(0);
        
        // Step 1: 计算逆后序 (Reverse Post Order)
        computeRPO(entry);
        
        // Step 2: 计算立即支配者 (使用迭代数据流算法)
        computeIDom(entry);
        
        // Step 3: 构建支配树
        buildDomTree();
        
        // Step 4: 计算支配边界
        computeDominanceFrontier();
    }
    
    /**
     * 计算逆后序
     */
    private void computeRPO(BasicBlock entry) {
        Set<BasicBlock> visited = new HashSet<>();
        List<BasicBlock> postOrder = new ArrayList<>();
        
        dfsPostOrder(entry, visited, postOrder);
        
        // 逆后序
        for (int i = postOrder.size() - 1; i >= 0; i--) {
            BasicBlock bb = postOrder.get(i);
            rpoNumber.put(bb, rpoOrder.size());
            rpoOrder.add(bb);
        }
    }
    
    private void dfsPostOrder(BasicBlock block, Set<BasicBlock> visited, List<BasicBlock> postOrder) {
        if (visited.contains(block)) {
            return;
        }
        visited.add(block);
        
        for (BasicBlock succ : block.getSuccessors()) {
            dfsPostOrder(succ, visited, postOrder);
        }
        
        postOrder.add(block);
    }
    
    /**
     * 使用迭代算法计算立即支配者
     * 基于 Cooper, Harvey, Kennedy 的简单快速支配算法
     */
    private void computeIDom(BasicBlock entry) {
        // 入口节点的 idom 是它自己
        idom.put(entry, entry);
        
        boolean changed = true;
        while (changed) {
            changed = false;
            
            // 按逆后序遍历（跳过入口节点）
            for (int i = 1; i < rpoOrder.size(); i++) {
                BasicBlock b = rpoOrder.get(i);
                
                // 找到第一个已处理的前驱
                BasicBlock newIdom = null;
                for (BasicBlock pred : b.getPredecessors()) {
                    if (idom.containsKey(pred)) {
                        newIdom = pred;
                        break;
                    }
                }
                
                if (newIdom == null) {
                    continue;
                }
                
                // 与其他已处理的前驱求交
                for (BasicBlock pred : b.getPredecessors()) {
                    if (pred != newIdom && idom.containsKey(pred)) {
                        newIdom = intersect(pred, newIdom);
                    }
                }
                
                if (!newIdom.equals(idom.get(b))) {
                    idom.put(b, newIdom);
                    changed = true;
                }
            }
        }
    }
    
    /**
     * 求两个节点在支配树中的最近公共祖先
     */
    private BasicBlock intersect(BasicBlock b1, BasicBlock b2) {
        BasicBlock finger1 = b1;
        BasicBlock finger2 = b2;
        
        while (finger1 != finger2) {
            while (rpoNumber.get(finger1) > rpoNumber.get(finger2)) {
                finger1 = idom.get(finger1);
            }
            while (rpoNumber.get(finger2) > rpoNumber.get(finger1)) {
                finger2 = idom.get(finger2);
            }
        }
        
        return finger1;
    }
    
    /**
     * 构建支配树（idom 的反向映射）
     */
    private void buildDomTree() {
        for (BasicBlock bb : rpoOrder) {
            domTreeChildren.put(bb, new HashSet<>());
        }
        
        for (BasicBlock bb : rpoOrder) {
            BasicBlock parent = idom.get(bb);
            if (parent != null && parent != bb) {
                domTreeChildren.get(parent).add(bb);
            }
        }
    }
    
    /**
     * 计算支配边界
     * 使用 Cytron 等人的算法
     */
    private void computeDominanceFrontier() {
        for (BasicBlock bb : rpoOrder) {
            dominanceFrontier.put(bb, new HashSet<>());
        }
        
        for (BasicBlock bb : rpoOrder) {
            Set<BasicBlock> preds = bb.getPredecessors();
            if (preds.size() >= 2) {
                // bb 是汇合点
                for (BasicBlock pred : preds) {
                    // 跳过不可达的前驱块（不在 rpoOrder 中）
                    if (!rpoNumber.containsKey(pred)) {
                        continue;
                    }
                    BasicBlock runner = pred;
                    while (runner != null && runner != idom.get(bb)) {
                        Set<BasicBlock> df = dominanceFrontier.get(runner);
                        if (df == null) {
                            // runner 不可达，跳出循环
                            break;
                        }
                        df.add(bb);
                        runner = idom.get(runner);
                    }
                }
            }
        }
    }
    
    // ========== 公共查询接口 ==========
    
    /**
     * 获取立即支配者
     */
    public BasicBlock getIDom(BasicBlock block) {
        return idom.get(block);
    }
    
    /**
     * 获取支配树中的子节点
     */
    public Set<BasicBlock> getDomTreeChildren(BasicBlock block) {
        return domTreeChildren.getOrDefault(block, Collections.emptySet());
    }
    
    /**
     * 获取支配边界
     */
    public Set<BasicBlock> getDominanceFrontier(BasicBlock block) {
        return dominanceFrontier.getOrDefault(block, Collections.emptySet());
    }
    
    /**
     * 判断 a 是否支配 b
     */
    public boolean dominates(BasicBlock a, BasicBlock b) {
        if (a == b) {
            return true;
        }
        
        BasicBlock runner = b;
        while (runner != null) {
            BasicBlock parent = idom.get(runner);
            if (parent == a) {
                return true;
            }
            if (parent == runner) {
                // 到达入口节点
                break;
            }
            runner = parent;
        }
        
        return false;
    }
    
    /**
     * 判断 a 是否严格支配 b（a 支配 b 且 a != b）
     */
    public boolean strictlyDominates(BasicBlock a, BasicBlock b) {
        return a != b && dominates(a, b);
    }
    
    /**
     * 获取逆后序遍历顺序
     */
    public List<BasicBlock> getRPOOrder() {
        return rpoOrder;
    }
    
    /**
     * 打印支配树（调试用）
     */
    public String printDomTree() {
        StringBuilder sb = new StringBuilder();
        sb.append("Dominator Tree:\n");
        
        for (BasicBlock bb : rpoOrder) {
            sb.append("  ").append(bb.getName());
            sb.append(" -> idom: ");
            BasicBlock parent = idom.get(bb);
            sb.append(parent != null ? parent.getName() : "null");
            sb.append(", DF: {");
            
            Set<BasicBlock> df = dominanceFrontier.get(bb);
            if (df != null) {
                boolean first = true;
                for (BasicBlock dfBlock : df) {
                    if (!first) sb.append(", ");
                    first = false;
                    sb.append(dfBlock.getName());
                }
            }
            sb.append("}\n");
        }
        
        return sb.toString();
    }
}
