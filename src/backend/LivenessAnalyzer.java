package backend;

import llvm.Value;
import llvm.instruction.AllocaInst;
import llvm.instruction.Instruction;
import llvm.instruction.PhiInst;
import llvm.value.Argument;
import llvm.value.BasicBlock;
import llvm.value.Function;
import llvm.value.GlobalValue;
import llvm.value.constant.ConstantArray;
import llvm.value.constant.ConstantInt;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class LivenessAnalyzer {
    // 输入数据
    private final Function function;
    private final Map<Instruction, Integer> instNumbers;

    // 中间数据 (活跃性集合)
    // LiveIn[B]: 进入块B时活跃的变量集合
    // LiveOut[B]: 离开块B时活跃的变量集合
    private Map<BasicBlock, Set<Value>> liveIn = new HashMap<>();
    private Map<BasicBlock, Set<Value>> liveOut = new HashMap<>();

    // 块内的局部 Use/Def 集合
    // Use[B]: 在块B中使用但未定义的变量集合
    // Def[B]: 在块B中定义的变量集合
    private Map<BasicBlock, Set<Value>> useMap = new HashMap<>();
    private Map<BasicBlock, Set<Value>> defMap = new HashMap<>();

    public LivenessAnalyzer(Function function, Map<Instruction, Integer> instNumbers) {
        this.function = function;
        this.instNumbers = instNumbers;
    }

    public List<LiveInterval> analyze() {
        computeUseDefSets();

        computeLiveInAndOut();

        return buildIntervals();
    }

    private void computeUseDefSets() {
        for (BasicBlock bb : function.getBasicBlocks()) {
            Set<Value> use = new HashSet<>();
            Set<Value> def = new HashSet<>();

            for (Instruction inst : bb.getInstructions()) {
                // Phi指令特殊处理：操作数的使用在前驱块，不在当前块
                if (inst instanceof PhiInst) {
                    // Phi的操作数不加入当前块的use集合
                    // 但Phi本身作为定义
                    if (isValidVar(inst)) {
                        def.add(inst);
                    }
                    continue;
                }
                
                for (Value operand : inst.getOperands()) {
                    if (isValidVar(operand) && !def.contains(operand)) {
                        use.add(operand);
                    }
                }

                // 指令本身产生值，有名字
                if (isValidVar(inst)) {
                    def.add(inst);
                }
            }
            useMap.put(bb, use);
            defMap.put(bb, def);

            liveIn.put(bb, new HashSet<>());
            liveOut.put(bb, new HashSet<>());
        }
        
        // 处理Phi指令的操作数：将它们加入对应前驱块的use集合
        for (BasicBlock bb : function.getBasicBlocks()) {
            for (Instruction inst : bb.getInstructions()) {
                if (inst instanceof PhiInst) {
                    PhiInst phi = (PhiInst) inst;
                    for (BasicBlock pred : phi.getIncomingBlocks()) {
                        Value val = phi.getValueForBlock(pred);
                        if (isValidVar(val)) {
                            // 将Phi的操作数加入前驱块的use集合（如果不在该块定义）
                            Set<Value> predUse = useMap.get(pred);
                            Set<Value> predDef = defMap.get(pred);
                            if (predUse != null && predDef != null && !predDef.contains(val)) {
                                predUse.add(val);
                            }
                        }
                    }
                }
            }
        }
    }

    private boolean isValidVar(Value value) {
        // 常量不需要分配寄存器
        if (value instanceof ConstantInt) return false;
        if (value instanceof ConstantArray) return false;
        if (value instanceof BasicBlock) return false;
        if (value instanceof AllocaInst) return false;
        if (value instanceof Function) return false;
        if (value instanceof GlobalValue) return false;

        if (value instanceof Argument) return true;
        if (value instanceof Instruction) {
            return value.getName() != null && !value.getName().isEmpty();
        }
        return false;
    }

    private void computeLiveInAndOut() {
        boolean changed = true;
        List<BasicBlock> blocks = function.getBasicBlocks();

        while (changed) {
            changed = false;

            //逆序遍历，有助于更快收敛（大概）
            for (int i = blocks.size() - 1; i >= 0; i--) {
                BasicBlock bb = blocks.get(i);

                Set<Value> newOut = new HashSet<>();
                for (BasicBlock succ : bb.getSuccessors()) {
                    newOut.addAll(liveIn.get(succ));
                }

                Set<Value> newIn = new HashSet<>(newOut);
                newIn.removeAll(defMap.get(bb));
                newIn.addAll(useMap.get(bb));

                if (!newIn.equals(liveIn.get(bb)) || !newOut.equals(liveOut.get(bb))) {
                    liveIn.put(bb, newIn);
                    liveOut.put(bb, newOut);
                    changed = true;
                }
            }
        }
    }

    private List<LiveInterval> buildIntervals() {
        Map<Value, LiveInterval> intervals = new HashMap<>();

        for (Value arg : function.getArguments()) {
            getOrCreateInterval(intervals, arg);
        }

        for (BasicBlock bb : function.getBasicBlocks()) {
            for (Instruction inst : bb.getInstructions()) {
                if (isValidVar(inst)) {
                    getOrCreateInterval(intervals, inst);
                }
            }
        }

        for (BasicBlock bb : function.getBasicBlocks()) {
            if (bb.getInstructions().isEmpty()) continue;

            int blockStart = instNumbers.get(bb.getInstructions().get(0));
            int blockEnd = instNumbers.get(bb.getInstructions().get(bb.getInstructions().size() - 1));

            for (Value v : liveOut.get(bb)) {
                LiveInterval interval = getOrCreateInterval(intervals, v);
                interval.end = Math.max(interval.end, blockEnd);
                interval.start = Math.min(interval.start, blockStart);
            }

            for (Instruction inst : bb.getInstructions()) {
                int instNum = instNumbers.get(inst);

                if (isValidVar(inst)) {
                    LiveInterval interval = getOrCreateInterval(intervals, inst);
                    interval.start = Math.min(interval.start, instNum);

                    if (interval.end == -1) interval.end = instNum;
                }

                // Phi指令的操作数使用点在前驱块末尾，不在这里处理
                if (inst instanceof PhiInst) {
                    continue;
                }

                for (Value operand : inst.getOperands()) {
                    if (isValidVar(operand)) {
                        LiveInterval interval = getOrCreateInterval(intervals, operand);
                        // 变量必须活到使用点
                        interval.end = Math.max(interval.end, instNum);
                    }
                }
            }

        }
        
        // 处理Phi指令的操作数活跃区间：它们的使用点在前驱块的末尾
        for (BasicBlock bb : function.getBasicBlocks()) {
            for (Instruction inst : bb.getInstructions()) {
                if (inst instanceof PhiInst) {
                    PhiInst phi = (PhiInst) inst;
                    for (BasicBlock pred : phi.getIncomingBlocks()) {
                        Value val = phi.getValueForBlock(pred);
                        if (isValidVar(val)) {
                            // 找到前驱块的最后一条指令的编号
                            List<Instruction> predInsts = pred.getInstructions();
                            if (!predInsts.isEmpty()) {
                                int predEndNum = instNumbers.get(predInsts.get(predInsts.size() - 1));
                                LiveInterval interval = getOrCreateInterval(intervals, val);
                                interval.end = Math.max(interval.end, predEndNum);
                            }
                        }
                    }
                }
            }
        }

        List<LiveInterval> result = new ArrayList<>();
        for (LiveInterval interval : intervals.values()) {
            if (interval.end >= interval.start) {
                result.add(interval);
            }
        }
        Collections.sort(result);
        return result;
    }

    private LiveInterval getOrCreateInterval(Map<Value, LiveInterval> intervals, Value value) {
        if (!intervals.containsKey(value)) {
            LiveInterval interval = new LiveInterval(value, Integer.MAX_VALUE, -1);

            if (value instanceof Argument) {
                interval.start = 0; // 参数从0开始活跃
            }
            intervals.put(value, interval);
        }
        return intervals.get(value);
    }
}
