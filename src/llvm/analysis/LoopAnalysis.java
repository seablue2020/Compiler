package llvm.analysis;

import llvm.value.BasicBlock;
import llvm.value.Function;

import java.util.*;

/**
 * 循环分析 - 识别自然循环
 * 
 * 自然循环的定义：
 * 1. 有唯一的入口块（header）
 * 2. 存在回边（back edge）：从循环内部指向 header 的边
 * 
 * 算法步骤：
 * 1. 计算支配关系
 * 2. 找到所有回边（tail -> header，其中 header 支配 tail）
 * 3. 对每条回边，收集循环体中的所有块
 */
public class LoopAnalysis {
    
    private final Function function;
    private final DominatorTree domTree;
    private List<Loop> loops = new ArrayList<>();
    
    /**
     * 表示一个自然循环
     */
    public static class Loop {
        private final BasicBlock header;           // 循环头（唯一入口）
        private final Set<BasicBlock> blocks;      // 循环体中的所有基本块
        private final Set<BasicBlock> exitBlocks;  // 出口块（循环外但有前驱在循环内）
        private BasicBlock preheader;              // 前驱块（循环前的唯一入口块）
        private Loop parentLoop;                   // 外层循环（如果是嵌套循环）
        private List<Loop> subLoops = new ArrayList<>();  // 内层循环
        
        public Loop(BasicBlock header) {
            this.header = header;
            this.blocks = new HashSet<>();
            this.exitBlocks = new HashSet<>();
            this.blocks.add(header);
        }
        
        public BasicBlock getHeader() {
            return header;
        }
        
        public Set<BasicBlock> getBlocks() {
            return blocks;
        }
        
        public Set<BasicBlock> getExitBlocks() {
            return exitBlocks;
        }
        
        public BasicBlock getPreheader() {
            return preheader;
        }
        
        public void setPreheader(BasicBlock preheader) {
            this.preheader = preheader;
        }
        
        public boolean contains(BasicBlock bb) {
            return blocks.contains(bb);
        }
        
        public Loop getParentLoop() {
            return parentLoop;
        }
        
        public void setParentLoop(Loop parent) {
            this.parentLoop = parent;
        }
        
        public List<Loop> getSubLoops() {
            return subLoops;
        }
        
        public void addSubLoop(Loop subLoop) {
            subLoops.add(subLoop);
            subLoop.setParentLoop(this);
        }
        
        /**
         * 获取循环深度（最外层为1）
         */
        public int getLoopDepth() {
            int depth = 1;
            Loop parent = parentLoop;
            while (parent != null) {
                depth++;
                parent = parent.getParentLoop();
            }
            return depth;
        }
        
        @Override
        public String toString() {
            return "Loop{header=" + header.getName() + ", blocks=" + blocks.size() + "}";
        }
    }
    
    public LoopAnalysis(Function function, DominatorTree domTree) {
        this.function = function;
        this.domTree = domTree;
    }
    
    /**
     * 执行循环分析
     */
    public void analyze() {
        loops.clear();
        
        // 1. 找到所有回边并构建循环
        findBackEdgesAndBuildLoops();
        
        // 2. 计算循环的出口块
        computeExitBlocks();
        
        // 3. 识别或创建 preheader
        identifyPreheaders();
        
        // 4. 构建循环嵌套关系
        buildLoopNestTree();
    }
    
    /**
     * 找到所有回边并构建对应的循环
     * 回边定义：边 (tail -> header)，其中 header 支配 tail
     */
    private void findBackEdgesAndBuildLoops() {
        for (BasicBlock bb : function.getBasicBlocks()) {
            for (BasicBlock succ : bb.getSuccessors()) {
                // 检查是否是回边：succ 支配 bb
                if (domTree.dominates(succ, bb)) {
                    // 找到回边 bb -> succ，succ 是循环头
                    Loop loop = buildLoopFromBackEdge(bb, succ);
                    loops.add(loop);
                }
            }
        }
    }
    
    /**
     * 从回边构建循环
     * @param tail 回边的尾部
     * @param header 回边的头部（循环头）
     */
    private Loop buildLoopFromBackEdge(BasicBlock tail, BasicBlock header) {
        Loop loop = new Loop(header);
        
        // 使用工作列表算法收集循环体
        // 从 tail 开始，反向遍历找到所有能到达 header 的块
        Deque<BasicBlock> worklist = new ArrayDeque<>();
        
        if (tail != header) {
            loop.blocks.add(tail);
            worklist.push(tail);
        }
        
        while (!worklist.isEmpty()) {
            BasicBlock bb = worklist.pop();
            for (BasicBlock pred : bb.getPredecessors()) {
                if (!loop.blocks.contains(pred)) {
                    loop.blocks.add(pred);
                    worklist.push(pred);
                }
            }
        }
        
        return loop;
    }
    
    /**
     * 计算循环的出口块
     */
    private void computeExitBlocks() {
        for (Loop loop : loops) {
            for (BasicBlock bb : loop.blocks) {
                for (BasicBlock succ : bb.getSuccessors()) {
                    if (!loop.contains(succ)) {
                        loop.exitBlocks.add(succ);
                    }
                }
            }
        }
    }
    
    /**
     * 识别或标记 preheader
     * Preheader 是循环头的唯一非回边前驱
     */
    private void identifyPreheaders() {
        for (Loop loop : loops) {
            BasicBlock header = loop.getHeader();
            List<BasicBlock> outsidePreds = new ArrayList<>();
            
            for (BasicBlock pred : header.getPredecessors()) {
                if (!loop.contains(pred)) {
                    outsidePreds.add(pred);
                }
            }
            
            // 如果只有一个外部前驱，它就是 preheader
            if (outsidePreds.size() == 1) {
                loop.setPreheader(outsidePreds.get(0));
            }
            // 否则需要创建 preheader（在 LICM 中处理）
        }
    }
    
    /**
     * 构建循环嵌套树
     */
    private void buildLoopNestTree() {
        // 按循环大小排序，小循环在前
        loops.sort(Comparator.comparingInt(l -> l.blocks.size()));
        
        for (int i = 0; i < loops.size(); i++) {
            Loop inner = loops.get(i);
            for (int j = i + 1; j < loops.size(); j++) {
                Loop outer = loops.get(j);
                // 如果 inner 的 header 在 outer 中，且它们不是同一个循环
                if (outer.contains(inner.getHeader()) && inner.getHeader() != outer.getHeader()) {
                    if (inner.getParentLoop() == null) {
                        outer.addSubLoop(inner);
                    }
                    break;
                }
            }
        }
    }
    
    /**
     * 获取所有顶层循环（没有外层循环的循环）
     */
    public List<Loop> getTopLevelLoops() {
        List<Loop> topLevel = new ArrayList<>();
        for (Loop loop : loops) {
            if (loop.getParentLoop() == null) {
                topLevel.add(loop);
            }
        }
        return topLevel;
    }
    
    /**
     * 获取所有循环
     */
    public List<Loop> getAllLoops() {
        return loops;
    }
    
    /**
     * 获取包含指定基本块的最内层循环
     */
    public Loop getLoopFor(BasicBlock bb) {
        Loop result = null;
        for (Loop loop : loops) {
            if (loop.contains(bb)) {
                if (result == null || loop.blocks.size() < result.blocks.size()) {
                    result = loop;
                }
            }
        }
        return result;
    }
    
    /**
     * 打印循环信息（调试用）
     */
    public void print() {
        System.out.println("=== Loop Analysis for " + function.getName() + " ===");
        for (Loop loop : loops) {
            System.out.println("Loop: header=" + loop.header.getName());
            System.out.println("  Depth: " + loop.getLoopDepth());
            System.out.println("  Blocks: " + loop.blocks);
            System.out.println("  Exits: " + loop.exitBlocks);
            System.out.println("  Preheader: " + (loop.preheader != null ? loop.preheader.getName() : "none"));
        }
    }
}
