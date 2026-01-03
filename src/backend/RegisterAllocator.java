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
            "$t0", "$t1", "$t2", "$t3", "$t4", "$t5", "$t6", "$t7"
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
        public Map<Argument, Integer> argOffsets = new HashMap<>();   // 参数保存位置（前4个参数如果需要保存）
        public int totalStackSize = 0;                                 // 总栈大小
        public int localVarsSize = 0;                                  // 局部变量区大小
        public int spillAreaOffset = 0;                                // 溢出区起始偏移
        public Set<String> usedSavedRegs = new LinkedHashSet<>();     // 使用的保存寄存器（保持插入顺序）
        public boolean hasFunctionCall = false;                       // 是否有函数调用（决定是否保存$ra）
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

        // 检查是否有函数调用
        for (BasicBlock bb : function.getBasicBlocks()) {
            for (Instruction inst : bb.getInstructions()) {
                if (inst instanceof CallInst) {
                    result.hasFunctionCall = true;
                    break;
                }
            }
            if (result.hasFunctionCall) break;
        }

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
        
        // 收集所有函数调用的位置
        Set<Integer> callPositions = new HashSet<>();
        for (BasicBlock bb : function.getBasicBlocks()) {
            for (Instruction inst : bb.getInstructions()) {
                if (inst instanceof CallInst) {
                    callPositions.add(instNumbers.get(inst));
                }
            }
        }
        
        // 标记跨越函数调用的活跃区间
        for (LiveInterval interval : intervals) {
            for (int callPos : callPositions) {
                if (interval.start < callPos && interval.end > callPos) {
                    interval.crossesCall = true;
                    break;
                }
            }
        }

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

        // 4. 处理函数参数
        // 前4个参数通过$a0-$a3 传递，如果函数内部有调用其他函数，需要保存这些参数
        // 第5个及以后的参数在调用者栈帧中
        List<Argument> args = function.getArguments();
        for (int i = 0; i < args.size(); i++) {
            Argument arg = args.get(i);
            if (i < 4) {
                // 前4个参数：如果有函数调用，需要保存到栈上
                if (result.hasFunctionCall) {
                    result.argOffsets.put(arg, localOffset);
                    localOffset += 4;
                }
                // 否则直接使用 $a0-$a3，不需要保存
            }
            // 第5个及以后的参数在调用者栈帧中，不需要在被调用者栈帧分配空间 
        }
        result.localVarsSize = localOffset;
        result.spillAreaOffset = localOffset;

        // 5. 线性扫描分配
        int spillEnd = linearScanAllocation(intervals, result, localOffset);

        // 6. 计算总栈大小
        // 栈布局: [局部变量 + 参数保存] [溢出区] [$s寄存器] [$ra]
        // main 函数不需要保存任何寄存器（使用 syscall 10 退出，永远不返回）
        boolean isMain = function.getName().equals("@main");
        int savedRegsSize = 0;
        if (!isMain) {
            savedRegsSize = result.usedSavedRegs.size() * 4;
            // 只有调用其他函数时才需要保存 $ra
            if (result.hasFunctionCall) {
                savedRegsSize += 4; // $ra
            }
        }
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
        // 空闲寄存器池 - 分开管理 $t 和 $s 寄存器
        Set<String> freeTempRegs = new LinkedHashSet<>();
        Set<String> freeSavedRegs = new LinkedHashSet<>();
        Collections.addAll(freeTempRegs, TEMP_REGS);
        Collections.addAll(freeSavedRegs, SAVED_REGS);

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
                        if (interval.assignedReg.startsWith("$t")) {
                            freeTempRegs.add(interval.assignedReg);
                        } else if (interval.assignedReg.startsWith("$s")) {
                            freeSavedRegs.add(interval.assignedReg);
                        }
                    }
                    iter.remove();
                }
            }

            // 2. 分配寄存器
            String reg = null;
            
            if (current.crossesCall) {
                // 跨越函数调用的值必须使用 $s 寄存器
                if (!freeSavedRegs.isEmpty()) {
                    reg = freeSavedRegs.iterator().next();
                    freeSavedRegs.remove(reg);
                }
            } else {
                // 不跨越函数调用的值优先使用 $t 寄存器
                if (!freeTempRegs.isEmpty()) {
                    reg = freeTempRegs.iterator().next();
                    freeTempRegs.remove(reg);
                } else if (!freeSavedRegs.isEmpty()) {
                    reg = freeSavedRegs.iterator().next();
                    freeSavedRegs.remove(reg);
                }
            }
            
            if (reg != null) {
                current.assignedReg = reg;
                result.valueToReg.put(current.value, reg);

                // 记录使用的保存寄存器
                if (reg.startsWith("$s")) {
                    result.usedSavedRegs.add(reg);
                }

                // 添加到活跃列表
                active.add(current);
                // 按结束点排序
                active.sort(Comparator.comparingInt(a -> a.end));
            } else {
                // 没有合适的空闲寄存器，需要溢出
                // 对于跨越调用的值，只考虑溢出其他跨越调用的值
                LiveInterval spillCandidate = null;
                
                if (current.crossesCall) {
                    // 从 active 中找一个使用 $s 寄存器且结束最晚的
                    for (int i = active.size() - 1; i >= 0; i--) {
                        LiveInterval candidate = active.get(i);
                        if (candidate.assignedReg != null && candidate.assignedReg.startsWith("$s")) {
                            spillCandidate = candidate;
                            break;
                        }
                    }
                } else {
                    // 选择结束最晚的区间
                    if (!active.isEmpty()) {
                        spillCandidate = active.get(active.size() - 1);
                    }
                }
                
                if (spillCandidate != null && spillCandidate.end > current.end) {
                    // 溢出spillCandidate，将其寄存器给current
                    current.assignedReg = spillCandidate.assignedReg;
                    result.valueToReg.put(current.value, current.assignedReg);
                    result.valueToReg.remove(spillCandidate.value);

                    spillCandidate.assignedReg = null;
                    spillCandidate.spillOffset = spillOffset;
                    result.valueToSpill.put(spillCandidate.value, spillOffset);
                    spillOffset += 4;

                    active.remove(spillCandidate);
                    active.add(current);
                    active.sort(Comparator.comparingInt(a -> a.end));
                } else {
                    // 溢出current
                    current.spillOffset = spillOffset;
                    result.valueToSpill.put(current.value, spillOffset);
                    spillOffset += 4;
                }
            }
        }
        
        return spillOffset;
    }

    /**
     * 选择寄存器 - 优先使用临时寄存器
     */
    private String selectRegister(Set<String> freeRegs) {
        // 优先选择 $t 寄存器
        for (String reg : freeRegs) {
            if (reg.startsWith("$t")) {
                return reg;
            }
        }
        // 否则选择 $s 寄存器
        return freeRegs.iterator().next();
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
