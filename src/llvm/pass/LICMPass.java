package llvm.pass;

import llvm.Value;
import llvm.analysis.DominatorTree;
import llvm.analysis.LoopAnalysis;
import llvm.analysis.LoopAnalysis.Loop;
import llvm.instruction.*;
import llvm.value.BasicBlock;
import llvm.value.Function;
import llvm.value.GlobalValue;
import llvm.value.constant.ConstantInt;

import java.util.*;

/**
 * 循环不变代码外提 (Loop Invariant Code Motion, LICM)
 * 
 * 基本思想：
 * 将循环中不依赖于循环变量的计算移到循环外部执行，避免重复计算。
 * 
 * 循环不变指令的条件：
 * 1. 所有操作数都是循环不变的：
 *    - 常量
 *    - 定义在循环外部
 *    - 是循环不变指令的结果
 * 2. 没有副作用（不是 store、call 等）
 * 3. 指令支配所有出口块（确保总会执行）
 * 
 * 算法步骤：
 * 1. 进行循环分析，识别所有循环
 * 2. 对每个循环，找到循环不变指令
 * 3. 确保存在 preheader（如果不存在则创建）
 * 4. 将循环不变指令移动到 preheader
 */
public class LICMPass extends Pass {
    
    public LICMPass() {
        super("LICM");
    }
    
    @Override
    public boolean runOnFunction(Function function) {
        boolean changed = false;
        
        // 1. 计算支配树（构造时自动计算）
        DominatorTree domTree = new DominatorTree(function);
        
        // 2. 进行循环分析
        LoopAnalysis loopAnalysis = new LoopAnalysis(function, domTree);
        loopAnalysis.analyze();
        
        // 调试输出（需要时启用）
        // System.out.println("=== LICM Analysis for " + function.getName() + " ===");
        // loopAnalysis.print();
        
        // 3. 对每个循环进行 LICM（从内到外处理嵌套循环）
        List<Loop> allLoops = loopAnalysis.getAllLoops();
        // 按深度排序，先处理最内层循环
        allLoops.sort((a, b) -> b.getLoopDepth() - a.getLoopDepth());
        
        for (Loop loop : allLoops) {
            changed |= processLoop(loop, domTree);
        }
        
        return changed;
    }
    
    /**
     * 处理单个循环
     * @return 是否进行了修改
     */
    private boolean processLoop(Loop loop, DominatorTree domTree) {
        boolean modified = false;
        
        // 确保有 preheader
        BasicBlock preheader = loop.getPreheader();
        if (preheader == null) {
            preheader = createPreheader(loop);
            if (preheader == null) {
                return false; // 无法创建 preheader，跳过此循环
            }
            loop.setPreheader(preheader);
        }
        
        // 收集可以外提的指令
        List<Instruction> invariantInsts = new ArrayList<>();
        Set<Value> invariantValues = new HashSet<>();
        
        // 迭代直到不再发现新的循环不变指令
        boolean foundNew;
        do {
            foundNew = false;
            for (BasicBlock bb : loop.getBlocks()) {
                for (Instruction inst : bb.getInstructions()) {
                    if (!invariantValues.contains(inst) && 
                        isLoopInvariant(inst, loop, invariantValues) &&
                        isSafeToHoist(inst, loop, domTree)) {
                        
                        invariantInsts.add(inst);
                        invariantValues.add(inst);
                        foundNew = true;
                        // System.out.println("[LICM] Found invariant: " + inst + " in " + bb.getName());
                    }
                }
            }
        } while (foundNew);
        
        // 将循环不变指令移动到 preheader
        for (Instruction inst : invariantInsts) {
            hoistInstruction(inst, preheader);
            modified = true;
        }
        
        return modified;
    }
    
    /**
     * 判断指令是否是循环不变的
     */
    private boolean isLoopInvariant(Instruction inst, Loop loop, Set<Value> knownInvariant) {
        // 某些指令类型不能外提
        if (!canBeHoisted(inst)) {
            return false;
        }
        
        // 检查所有操作数
        for (Value operand : inst.getOperands()) {
            if (!isOperandLoopInvariant(operand, loop, knownInvariant)) {
                return false;
            }
        }
        
        return true;
    }
    
    /**
     * 判断操作数是否是循环不变的
     */
    private boolean isOperandLoopInvariant(Value operand, Loop loop, Set<Value> knownInvariant) {
        // 常量是循环不变的
        if (operand instanceof ConstantInt) {
            return true;
        }
        
        // 全局变量的地址是循环不变的（但值可能不是）
        if (operand instanceof GlobalValue) {
            return true;
        }
        
        // 函数是循环不变的
        if (operand instanceof llvm.value.Function) {
            return true;
        }
        
        // 已知的循环不变值
        if (knownInvariant.contains(operand)) {
            return true;
        }
        
        // 如果是指令，检查它是否定义在循环外
        if (operand instanceof Instruction) {
            Instruction defInst = (Instruction) operand;
            BasicBlock defBlock = defInst.getParent();
            if (defBlock != null && !loop.contains(defBlock)) {
                return true;
            }
        }
        
        // 函数参数是循环不变的
        if (operand instanceof llvm.value.Argument) {
            return true;
        }
        
        return false;
    }
    
    /**
     * 判断指令类型是否可以外提
     */
    private boolean canBeHoisted(Instruction inst) {
        // 这些指令不能外提
        if (inst instanceof StoreInst) return false;      // 有副作用
        if (inst instanceof LoadInst) return false;       // 可能读取被修改的内存
        if (inst instanceof CallInst) return false;       // 可能有副作用
        if (inst instanceof PhiInst) return false;        // Phi 节点不能移动
        if (inst instanceof BranchInst) return false;     // 控制流指令
        if (inst instanceof ReturnInst) return false;     // 返回指令
        if (inst instanceof AllocaInst) return false;     // 栈分配
        
        // 以下指令可以外提
        // BinaryInst, IcmpInst, ZextInst, GetElementPtrInst (纯计算)
        return true;
    }
    
    /**
     * 判断外提是否安全
     * 对于纯计算（无副作用）的指令，总是安全的
     * 对于可能有副作用的指令，必须确保总会执行
     */
    private boolean isSafeToHoist(Instruction inst, Loop loop, DominatorTree domTree) {
        // 对于纯计算的指令，外提总是安全的
        // 即使循环不执行，计算一个不使用的值也没有副作用
        if (isPureComputation(inst)) {
            return true;
        }
        
        // 对于可能有副作用的指令，需要确保它支配所有出口
        BasicBlock instBlock = inst.getParent();
        
        // 指令所在块必须支配所有出口块
        for (BasicBlock exit : loop.getExitBlocks()) {
            // 检查 instBlock 是否支配 exit 的循环内前驱
            boolean dominatesExit = false;
            for (BasicBlock pred : exit.getPredecessors()) {
                if (loop.contains(pred)) {
                    if (domTree.dominates(instBlock, pred) || instBlock == pred) {
                        dominatesExit = true;
                        break;
                    }
                }
            }
            if (!dominatesExit) {
                return false;
            }
        }
        
        return true;
    }
    
    /**
     * 判断指令是否是纯计算（没有副作用）
     */
    private boolean isPureComputation(Instruction inst) {
        return inst instanceof BinaryInst ||
               inst instanceof IcmpInst ||
               inst instanceof ZextInst ||
               inst instanceof GetElementPtrInst;
    }
    
    /**
     * 创建 preheader 块
     * Preheader 是循环头的唯一外部前驱
     */
    private BasicBlock createPreheader(Loop loop) {
        BasicBlock header = loop.getHeader();
        List<BasicBlock> outsidePreds = new ArrayList<>();
        
        for (BasicBlock pred : header.getPredecessors()) {
            if (!loop.contains(pred)) {
                outsidePreds.add(pred);
            }
        }
        
        if (outsidePreds.isEmpty()) {
            return null; // 没有外部前驱，无法创建
        }
        
        // TODO: 实现 preheader 的创建
        // 1. 创建新的基本块作为 preheader
        // 2. 修改外部前驱的跳转目标为 preheader
        // 3. 添加从 preheader 到 header 的跳转
        // 4. 更新 header 中 Phi 节点的前驱信息
        
        // 暂时返回第一个外部前驱（简化处理）
        if (outsidePreds.size() == 1) {
            return outsidePreds.get(0);
        }
        
        // 多个外部前驱时需要真正创建 preheader
        // 这里暂不实现，返回 null
        return null;
    }
    
    /**
     * 将指令移动到 preheader 的末尾（跳转指令之前）
     */
    private void hoistInstruction(Instruction inst, BasicBlock preheader) {
        BasicBlock originalBlock = inst.getParent();
        
        // 从原块中移除
        originalBlock.getInstructions().remove(inst);
        
        // 插入到 preheader 的末尾（跳转指令之前）
        List<Instruction> preheaderInsts = preheader.getInstructions();
        if (!preheaderInsts.isEmpty()) {
            Instruction lastInst = preheaderInsts.get(preheaderInsts.size() - 1);
            if (lastInst instanceof BranchInst) {
                // 在跳转指令之前插入
                preheaderInsts.add(preheaderInsts.size() - 1, inst);
            } else {
                preheaderInsts.add(inst);
            }
        } else {
            preheaderInsts.add(inst);
        }
        
        // 更新指令的父块
        inst.setParent(preheader);
        
        // System.out.println("[LICM] Hoisted: " + inst.getName() + " from " + originalBlock.getName() + " to " + preheader.getName());
    }
}
