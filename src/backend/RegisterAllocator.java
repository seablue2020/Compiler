package backend;

import llvm.Value;
import llvm.instruction.*;
import llvm.value.Argument;
import llvm.value.BasicBlock;
import llvm.value.Function;
import llvm.value.constant.ConstantInt;

import java.util.*;

/**
 * 线性扫描寄存器分配器
 * 实现了线性扫描寄存器分配算法，用于将LLVM IR虚拟寄存器映射到MIPS物理寄存器或栈槽位
 */
public class RegisterAllocator {

    // 可用的临时寄存器 $t0-$t9
    private static final String[] TEMP_REGS = {
            "$t0", "$t1", "$t2", "$t3", "$t4", "$t5", "$t6", "$t7", "$t8", "$t9"
    };

    // 可用的保存寄存器 $s0-$s7
    private static final String[] SAVED_REGS = {
            "$s0", "$s1", "$s2", "$s3", "$s4", "$s5", "$s6", "$s7"
    };

    // 分配结果
    public static class AllocationResult {
        public Map<Value, String> valueToReg = new HashMap<>();       // 值到寄存器的映射
        public Map<Value, Integer> valueToSpill = new HashMap<>();    // 值到栈偏移的映射（相对于$sp的正偏移）
        public Map<Value, Integer> allocaOffsets = new HashMap<>();   // alloca指令的栈偏移（相对于$sp的正偏移）
        public int totalStackSize = 0;                                 // 总栈大小
        public int localVarsSize = 0;                                  // 局部变量区大小
        public int spillAreaOffset = 0;                                // 溢出区起始偏移
        public Set<String> usedSavedRegs = new LinkedHashSet<>();     // 使用的保存寄存器（保持插入顺序）
    }

    /**
     * 对函数进行寄存器分配
     * 
     * 栈布局（从低地址到高地址，即从$sp向上）：
     * +-------------------+ <- $sp (调整后)
     * |    局部变量区域   |     0 到 localVarsSize-1
     * +-------------------+ 
     * |    溢出区域       |     localVarsSize 到 spillAreaEnd-1
     * +-------------------+
     * |    $s寄存器       |     
     * +-------------------+
     * |     $ra           |     totalStackSize - 4
     * +-------------------+ <- 调用前的 $sp
     */
    public AllocationResult allocate(Function function) {
        AllocationResult result = new AllocationResult();

        // 1. 计算指令编号
        Map<Instruction, Integer> instNumbers = new HashMap<>();
        int instNum = 0;
        for (BasicBlock bb : function.getBasicBlocks()) {
            for (Instruction inst : bb.getInstructions()) {
                instNumbers.put(inst, instNum++);
            }
        }

        LivenessAnalyzer analyzer = new LivenessAnalyzer(function, instNumbers);
        List<LiveInterval> intervals = analyzer.analyze();

        // 3. 处理alloca指令 - 这些分配在栈上，不需要寄存器
        // 偏移从0开始，向上增长
        int localOffset = 0;
        for (BasicBlock bb : function.getBasicBlocks()) {
            for (Instruction inst : bb.getInstructions()) {
                if (inst instanceof AllocaInst) {
                    AllocaInst alloca = (AllocaInst) inst;
                    int size = getTypeSize(alloca.getAllocatedType());
                    // 变量的起始地址就是当前偏移
                    result.allocaOffsets.put(inst, localOffset);
                    localOffset += size;
                }
            }
        }

        // 4. 处理函数参数 - 前4个在$a0-$a3，其余在栈上
        List<Argument> args = function.getArguments();
        for (int i = 0; i < args.size(); i++) {
            Argument arg = args.get(i);
            if (i < 4) {
                // 参数在$a0-$a3，需要将它们保存到栈上
                result.allocaOffsets.put(arg, localOffset);
                localOffset += 4;
            } else {
                // 参数在栈上，调用者的栈帧中（负偏移表示在调用者栈帧）
                result.valueToSpill.put(arg, -(i - 4 + 1) * 4);
            }
        }
        result.localVarsSize = localOffset;
        result.spillAreaOffset = localOffset;

        // 5. 线性扫描分配
        int spillEnd = linearScanAllocation(intervals, result, localOffset);

        // 6. 计算总栈大小
        // 栈布局: [局部变量 + 参数保存] [溢出区] [$s寄存器] [$ra]
        int savedRegsSize = result.usedSavedRegs.size() * 4 + 4; // +4 for $ra
        result.totalStackSize = spillEnd + savedRegsSize;
        
        // 对齐到8字节
//        result.totalStackSize = (result.totalStackSize + 7) / 8 * 8;
//        if (result.totalStackSize < 8) {
//            result.totalStackSize = 8;
//        }

        return result;
    }

    /**
     * 线性扫描寄存器分配算法
     * @return 当前栈偏移量（包含溢出区）
     */
    private int linearScanAllocation(List<LiveInterval> intervals, AllocationResult result, int startOffset) {
        // 空闲寄存器池 - 不使用$t8和$t9，它们用于临时操作
        Set<String> freeRegs = new LinkedHashSet<>();
        for (int i = 0; i < 8; i++) {
            freeRegs.add("$t" + i);
        }
        Collections.addAll(freeRegs, SAVED_REGS);

        // 活跃区间列表（按结束点排序）
        List<LiveInterval> active = new ArrayList<>();

        // 溢出偏移
        int spillOffset = startOffset;

        for (LiveInterval current : intervals) {
            // 1. 过期旧区间
            Iterator<LiveInterval> iter = active.iterator();
            while (iter.hasNext()) {
                LiveInterval interval = iter.next();
                if (interval.end < current.start) {
                    // 区间已过期，释放寄存器
                    if (interval.assignedReg != null) {
                        freeRegs.add(interval.assignedReg);
                    }
                    iter.remove();
                }
            }

            // 2. 分配寄存器
            if (!freeRegs.isEmpty()) {
                // 有空闲寄存器，分配一个
                String reg = freeRegs.iterator().next();
                freeRegs.remove(reg);
                current.assignedReg = reg;
                result.valueToReg.put(current.value, reg);

                // 记录使用的保存寄存器
                for (String s : SAVED_REGS) {
                    if (s.equals(reg)) {
                        result.usedSavedRegs.add(reg);
                        break;
                    }
                }

                // 添加到活跃列表
                active.add(current);
                // 按结束点排序
                active.sort(Comparator.comparingInt(a -> a.end));
            } else {
                // 没有空闲寄存器，需要溢出
                // 选择结束最晚的区间溢出
                LiveInterval spillCandidate = active.get(active.size() - 1);
                if (spillCandidate.end > current.end) {
                    // 溢出spillCandidate，将其寄存器给current
                    current.assignedReg = spillCandidate.assignedReg;
                    result.valueToReg.put(current.value, current.assignedReg);
                    result.valueToReg.remove(spillCandidate.value);

                    spillOffset += 4;
                    spillCandidate.assignedReg = null;
                    spillCandidate.spillOffset = spillOffset;
                    result.valueToSpill.put(spillCandidate.value, spillOffset);

                    active.remove(spillCandidate);
                    active.add(current);
                    active.sort(Comparator.comparingInt(a -> a.end));
                } else {
                    // 溢出current
                    spillOffset += 4;
                    current.spillOffset = spillOffset;
                    result.valueToSpill.put(current.value, spillOffset);
                }
            }
        }
        
        return spillOffset;
    }

    /**
     * 获取类型的大小（字节数）
     */
    private int getTypeSize(llvm.type.ValueType type) {
        if (type instanceof llvm.type.IntegerType) {
            return 4; // i32 = 4 bytes
        } else if (type instanceof llvm.type.ArrayType) {
            llvm.type.ArrayType arrayType = (llvm.type.ArrayType) type;
            return arrayType.getNumElements() * getTypeSize(arrayType.getElementType());
        } else if (type instanceof llvm.type.PointerType) {
            return 4; // 指针 = 4 bytes
        }
        return 4;
    }
}
