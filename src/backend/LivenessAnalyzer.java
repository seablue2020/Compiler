package backend;

import llvm.Value;
import llvm.instruction.AllocaInst;
import llvm.instruction.Instruction;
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

                for (Value operand : inst.getOperands()) {
                    if (isValidVar(operand)) {
                        LiveInterval interval = getOrCreateInterval(intervals, operand);
                        // 变量必须活到使用点
                        interval.end = Math.max(interval.end, instNum);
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
