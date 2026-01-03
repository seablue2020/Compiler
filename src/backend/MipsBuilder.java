package backend;

import llvm.Module;
import llvm.Value;
import llvm.instruction.*;
import llvm.type.*;
import llvm.value.*;
import llvm.value.constant.*;
import optimizer.DivOptimizer;
import optimizer.MulOptimizer;

import java.util.*;

/**
 * MIPS代码生成器
 * 将LLVM IR翻译为MIPS汇编代码
 */
public class MipsBuilder {
    private final MipsCode code = new MipsCode();
    private RegisterAllocator.AllocationResult allocResult;
    private int currentStackSize;
    // 追踪 $sp 相对于函数入口时的额外偏移（用于函数调用时传递额外参数）
    private int spAdjustment = 0;
    // Lazy prologue 开关与状态
    private boolean useLazyPrologue = false;
    private boolean prologueEmitted = false;
    // 收集使用到的getint, putint, putch, putstr等内置函数
    private Set<String> usedBuiltins = new HashSet<>();
    private Function currentFunction;

    /**
     * 生成整个模块的MIPS代码
     */
    public String emitModule(Module module) {
        // 1. 收集使用的内置函数
        collectBuiltins(module);

        // 2. 输出宏定义
        emitMacros();

        // 3. 输出数据段
        emitDataSection(module);

        // 4. 输出代码段
        emitTextSection(module);

        return code.toString();
    }

    /**
     * 收集使用的内置函数
     */
    private void collectBuiltins(Module module) {
        for (Function func : module.functions) {
            if (func.isBuiltin()) {
                usedBuiltins.add(func.getName());
            }
        }
    }

    /**
     * 输出宏定义
     */
    private void emitMacros() {
        if (usedBuiltins.contains("@getint")) {
            code.emitDirective(".macro GETINT()");
            code.emitLine("li $v0, 5");
            code.emitLine("syscall");
            code.emitDirective(".end_macro");
            code.emitNewLine();
        }

        if (usedBuiltins.contains("@putint")) {
            code.emitDirective(".macro PUTINT()");
            code.emitLine("li $v0, 1");
            code.emitLine("syscall");
            code.emitDirective(".end_macro");
            code.emitNewLine();
        }
        if (usedBuiltins.contains("@putch")) {
            code.emitDirective(".macro PUTCH()");
            code.emitLine("li $v0, 11");
            code.emitLine("syscall");
            code.emitDirective(".end_macro");
            code.emitNewLine();
        }
        if (usedBuiltins.contains("@putstr")) {
            code.emitDirective(".macro PUTSTR()");
            code.emitLine("li $v0, 4");
            code.emitLine("syscall");
            code.emitDirective(".end_macro");
            code.emitNewLine();
        }
    }

    /**
     * 输出数据段
     */
    private void emitDataSection(Module module) {
        if (!module.globalVariables.isEmpty()) {
            code.emitDirective(".data");

            for (GlobalValue global : module.globalVariables) {
                String name = global.getName().substring(1); // 去掉@符号
                Value init = global.getInitializer();
                ValueType valueType = global.getValueType();

                if (valueType instanceof ArrayType) {
                    ArrayType arrayType = (ArrayType) valueType;
                    code.emitLabel(name);
                    if (init instanceof ConstantArray) {
                        ConstantArray arr = (ConstantArray) init;
                        List<ConstantInt> elements = arr.getElements();
                        if (elements == null || elements.isEmpty()) {
                            // zeroinitializer
                            int size = arrayType.getNumElements() * 4;
                            code.emitLine(".space " + size);
                        } else {
                            StringBuilder sb = new StringBuilder(".word ");
                            for (int i = 0; i < elements.size(); i++) {
                                if (i > 0) sb.append(", ");
                                sb.append(elements.get(i).getValue());
                            }
                            code.emitRaw("    " + sb.toString());
                        }
                    } else {
                        int size = arrayType.getNumElements() * 4;
                        code.emitLine(".space " + size);
                    }
                } else {
                    // 标量变量
                    code.emitLabel(name);
                    if (init instanceof ConstantInt) {
                        code.emitLine(".word " + ((ConstantInt) init).getValue());
                    } else {
                        code.emitLine(".word 0");
                    }
                }
            }
            code.emitNewLine();
        }
    }

    /**
     * 输出代码段
     */
    private void emitTextSection(Module module) {
        code.emitDirective(".text");
        code.emitLine("jal main"); // 程序入口
        code.emitLine("li $v0, 10"); // 程序退出syscall
        code.emitLine("syscall");    // 执行退出

        for (Function func : module.functions) {
            if (!func.isBuiltin()) {
                emitFunction(func);
            }
        }
    }

    /**
     * 判断是否可以使用 lazy prologue：
     * 仅在有函数调用、无局部 alloca、不使用 $s 寄存器、需要栈但不是 main 时启用。
     * 
     * 关键：如果函数使用了 $s 寄存器，必须在入口保存（因为 $s 是 callee-saved），
     * 不能延迟到第一次函数调用时才保存。
     */
    private boolean canUseLazyPrologue(Function function) {
        if (function.getName().equals("@main")) return false;
        if (allocResult == null) return false;
        if (!allocResult.hasFunctionCall) return false;
        if (currentStackSize == 0) return false;
        if (!allocResult.allocaOffsets.isEmpty()) return false;
        // 如果使用了 $s 寄存器，必须立即保存，不能 lazy
        if (!allocResult.usedSavedRegs.isEmpty()) return false;
        return true;
    }

    // 记录参数对应的 alloca 指令（用于优化）
    private Map<Argument, AllocaInst> argToAlloca = new HashMap<>();
    private Map<AllocaInst, Argument> allocaToArg = new HashMap<>();

    /**
     * 生成函数代码
     */
    private void emitFunction(Function function) {
        currentFunction = function;
        String funcName = function.getName().substring(1); // 去掉@符号
        
        // 清空参数到 alloca 的映射
        argToAlloca.clear();
        allocaToArg.clear();
        
        // 重置 sp 调整量
        spAdjustment = 0;
        // 进行寄存器分配
        RegisterAllocator allocator = new RegisterAllocator();
        allocResult = allocator.allocate(function);
        currentStackSize = allocResult.totalStackSize;

        // 重置 lazy prologue 状态（依赖分配结果）
        useLazyPrologue = canUseLazyPrologue(function);
        prologueEmitted = false;
        
        // 分析参数到 alloca 的映射（用于优化）
        analyzeArgToAlloca(function);

        code.emitLabel(funcName);

        // 非 lazy 场景直接输出序言
        if (!useLazyPrologue) {
            emitPrologue(function);
        }

        // 生成基本块代码
        for (BasicBlock bb : function.getBasicBlocks()) {
            emitBasicBlock(bb, function);
        }
    }
    
    /**
     * 分析参数到 alloca 的映射
     * 识别模式: alloca + store arg -> alloca
     */
    private void analyzeArgToAlloca(Function function) {
        List<Argument> args = function.getArguments();
        if (args.isEmpty()) return;
        
        // 查找第一个基本块中的 store 指令
        BasicBlock entryBlock = function.getBasicBlocks().get(0);
        for (Instruction inst : entryBlock.getInstructions()) {
            if (inst instanceof StoreInst) {
                StoreInst store = (StoreInst) inst;
                Value value = store.getValue();
                Value pointer = store.getPointer();
                
                // 如果是 store 参数到 alloca
                if (value instanceof Argument && pointer instanceof AllocaInst) {
                    argToAlloca.put((Argument) value, (AllocaInst) pointer);
                    allocaToArg.put((AllocaInst) pointer, (Argument) value);
                }
            }
        }
    }

    /**
     * 生成函数序言
     */
    private void emitPrologue(Function function) {
        prologueEmitted = true;
        // main 函数不需要保存任何寄存器（使用 syscall 10 退出，永远不返回）
        boolean isMain = function.getName().equals("@main");

        // 分配栈空间
        if (currentStackSize > 0) {
            emitAddi("$sp", "$sp", -currentStackSize);
        }

        // main 函数不需要保存 $ra
        // 其他函数只在有函数调用时保存 $ra（叶子函数不需要保存）
        if (allocResult.hasFunctionCall && !isMain) {
            int raOffset = currentStackSize - 4;
            code.emitLine("sw $ra, " + raOffset + "($sp)");
        }

        // main 函数不需要保存 $s 寄存器（永远不返回）
        // 其他函数需要保存使用的 $s 寄存器
        int offset = currentStackSize - 4;
        if (allocResult.hasFunctionCall && !isMain) {
            offset -= 4; // $ra 已经占用了一个位置
        }
        if (!isMain) {
            for (String reg : allocResult.usedSavedRegs) {
                code.emitLine("sw " + reg + ", " + offset + "($sp)");
                offset -= 4;
            }
        }

        // 保存参数：优先保存到对应的 alloca 位置，否则保存到 argOffset
        List<Argument> args = function.getArguments();
        
        // 处理前 4 个参数（通过 $a0-$a3 传递）
        for (int i = 0; i < Math.min(4, args.size()); i++) {
            Argument arg = args.get(i);
            
            // 检查是否有对应的 alloca
            AllocaInst alloca = argToAlloca.get(arg);
            if (alloca != null) {
                // 直接保存到 alloca 的位置
                Integer allocaOffset = allocResult.allocaOffsets.get(alloca);
                if (allocaOffset != null) {
                    code.emitLine("sw $a" + i + ", " + allocaOffset + "($sp)");
                    continue;
                }
            }
            
            // 否则保存到 argOffset（如果存在）
            if (allocResult.argOffsets.containsKey(arg)) {
                int argOffset = allocResult.argOffsets.get(arg);
                code.emitLine("sw $a" + i + ", " + argOffset + "($sp)");
            }
        }
        
        // 处理第 5+ 个参数（通过调用者栈帧传递）
        for (int i = 4; i < args.size(); i++) {
            Argument arg = args.get(i);
            AllocaInst alloca = argToAlloca.get(arg);
            if (alloca != null) {
                Integer allocaOffset = allocResult.allocaOffsets.get(alloca);
                if (allocaOffset != null) {
                    // 从调用者栈帧读取参数，存到 alloca 位置
                    int callerOffset = currentStackSize + (i - 4) * 4;
                    code.emitLine("lw $t8, " + callerOffset + "($sp)");
                    code.emitLine("sw $t8, " + allocaOffset + "($sp)");
                }
            }
        }
    }

    /**
     * 生成函数尾声
     */
    private void emitEpilogue(Function function) {
        // 恢复 $s 寄存器（逆序）
        int offset = currentStackSize - 4;
        if (allocResult.hasFunctionCall) {
            offset -= 4;
        }
        List<String> savedRegs = new ArrayList<>(allocResult.usedSavedRegs);
        for (String reg : savedRegs) {
            code.emitLine("lw " + reg + ", " + offset + "($sp)");
            offset -= 4;
        }

        // 恢复 $ra（只有有函数调用时才需要）
        if (allocResult.hasFunctionCall) {
            int raOffset = currentStackSize - 4;
            code.emitLine("lw $ra, " + raOffset + "($sp)");
        }

        // 释放栈空间
        if (currentStackSize > 0) {
            emitAddi("$sp", "$sp", currentStackSize);
        }
    }

    /**
     * 生成基本块代码
     */
    private void emitBasicBlock(BasicBlock bb, Function function) {
        String funcName = function.getName().substring(1);
        String bbName = bb.getName();
        
        // 不输出第一个基本块的标签（它紧跟在函数名后面）
        if (!bb.equals(function.getBasicBlocks().get(0))) {
            code.emitLabel(funcName + "_" + bbName);
        }

        for (Instruction inst : bb.getInstructions()) {
            emitInstruction(inst, function, bb);
        }
    }

    /**
     * 生成指令代码
     */
    private void emitInstruction(Instruction inst, Function function, BasicBlock currentBlock) {
        if (inst instanceof AllocaInst) {
            // alloca指令不生成代码，空间在函数序言中分配
        } else if (inst instanceof PhiInst) {
            // Phi指令的处理在跳转时完成，这里不生成代码
        } else if (inst instanceof StoreInst) {
            emitStore((StoreInst) inst);
        } else if (inst instanceof LoadInst) {
            emitLoad((LoadInst) inst);
        } else if (inst instanceof BinaryInst) {
            emitBinary((BinaryInst) inst);
        } else if (inst instanceof IcmpInst) {
            emitIcmp((IcmpInst) inst);
        } else if (inst instanceof BranchInst) {
            emitBranch((BranchInst) inst, function, currentBlock);
        } else if (inst instanceof ReturnInst) {
            emitReturn((ReturnInst) inst, function);
        } else if (inst instanceof CallInst) {
            emitCall((CallInst) inst);
        } else if (inst instanceof GetElementPtrInst) {
            emitGep((GetElementPtrInst) inst);
        } else if (inst instanceof ZextInst) {
            emitZext((ZextInst) inst);
        }
    }

    /**
     * 生成store指令
     */
    private void emitStore(StoreInst inst) {
        Value value = inst.getValue();
        Value pointer = inst.getPointer();
        
        // 优化：跳过 "store 参数到 alloca" 的指令（已在序言中处理）
        if (value instanceof Argument && pointer instanceof AllocaInst) {
            if (argToAlloca.get(value) == pointer) {
                return; // 已在函数序言中处理
            }
        }

        String valueReg = loadValueToReg(value, "$t8");
        
        if (pointer instanceof GlobalValue) {
            String name = pointer.getName().substring(1);
            code.emitLine("la $t9, " + name);
            code.emitLine("sw " + valueReg + ", 0($t9)");
        } else if (pointer instanceof AllocaInst) {
            int offset = allocResult.allocaOffsets.get(pointer);
            code.emitLine("sw " + valueReg + ", " + offset + "($sp)");
        } else if (pointer instanceof Argument) {
            Integer offset = allocResult.allocaOffsets.get(pointer);
            if (offset != null) {
                code.emitLine("sw " + valueReg + ", " + offset + "($sp)");
            } else {
                Integer spillOffset = allocResult.valueToSpill.get(pointer);
                if (spillOffset != null && spillOffset < 0) {
                    // 参数在调用者栈帧中
                    code.emitLine("sw " + valueReg + ", " + (currentStackSize - spillOffset) + "($sp)");
                }
            }
        } else if (pointer instanceof GetElementPtrInst) {
            String ptrReg = loadValueToReg(pointer, "$t9");
            code.emitLine("sw " + valueReg + ", 0(" + ptrReg + ")");
        } else {
            String ptrReg = loadValueToReg(pointer, "$t9");
            code.emitLine("sw " + valueReg + ", 0(" + ptrReg + ")");
        }
    }

    /**
     * 生成load指令
     */
    private void emitLoad(LoadInst inst) {
        Value pointer = inst.getPointer();
        String destReg = getRegOrTemp(inst, "$t8");

        if (pointer instanceof GlobalValue) {
            String name = pointer.getName().substring(1);
            code.emitLine("la $t9, " + name);
            code.emitLine("lw " + destReg + ", 0($t9)");
        } else if (pointer instanceof AllocaInst) {
            // 对应参数的 alloca 在 lazy 模式下可直接从实参位置读取，避免提前建栈
            if (useLazyPrologue && !prologueEmitted && allocaToArg.containsKey(pointer)) {
                Argument arg = allocaToArg.get(pointer);
                int argIndex = currentFunction.getArguments().indexOf(arg);
                if (argIndex >= 0 && argIndex < 4) {
                    String argReg = "$a" + argIndex;
                    if (!destReg.equals(argReg)) {
                        code.emitLine("move " + destReg + ", " + argReg);
                    }
                } else if (argIndex >= 4) {
                    int callerOffset = spAdjustment + (argIndex - 4) * 4;
                    code.emitLine("lw " + destReg + ", " + callerOffset + "($sp)");
                }
            } else {
                int offset = allocResult.allocaOffsets.get(pointer);
                code.emitLine("lw " + destReg + ", " + offset + "($sp)");
            }
        } else if (pointer instanceof Argument) {
            Integer offset = allocResult.allocaOffsets.get(pointer);
            if (offset != null) {
                code.emitLine("lw " + destReg + ", " + offset + "($sp)");
            } else {
                Integer spillOffset = allocResult.valueToSpill.get(pointer);
                if (spillOffset != null && spillOffset < 0) {
                    code.emitLine("lw " + destReg + ", " + (currentStackSize - spillOffset) + "($sp)");
                }
            }
        } else if (pointer instanceof GetElementPtrInst) {
            String ptrReg = loadValueToReg(pointer, "$t9");
            code.emitLine("lw " + destReg + ", 0(" + ptrReg + ")");
        } else {
            String ptrReg = loadValueToReg(pointer, "$t9");
            code.emitLine("lw " + destReg + ", 0(" + ptrReg + ")");
        }

        storeIfSpilled(inst, destReg);
    }

    /**
     * 生成二元运算指令
     */
    private void emitBinary(BinaryInst inst) {
        Value left = inst.getLeft();
        Value right = inst.getRight();
        String destReg = getRegOrTemp(inst, "$t8");

        switch (inst.getOp()) {
            case ADD: {
                String leftReg = loadValueToReg(left, "$t8");
                String rightReg = loadValueToReg(right, "$t9");
                code.emitLine("addu " + destReg + ", " + leftReg + ", " + rightReg);
                break;
            }
            case SUB: {
                String leftReg = loadValueToReg(left, "$t8");
                String rightReg = loadValueToReg(right, "$t9");
                code.emitLine("subu " + destReg + ", " + leftReg + ", " + rightReg);
                break;
            }
            case MUL: {
                // 尝试优化乘法
                if (right instanceof ConstantInt) {
                    int val = ((ConstantInt) right).getValue();
                    if (tryEmitOptimizedMul(left, val, destReg)) {
                        break;
                    }
                }
                if (left instanceof ConstantInt) {
                    int val = ((ConstantInt) left).getValue();
                    if (tryEmitOptimizedMul(right, val, destReg)) {
                        break;
                    }
                }
                // 一般情况使用mult
                String leftReg = loadValueToReg(left, "$t8");
                String rightReg = loadValueToReg(right, "$t9");
                code.emitLine("mult " + leftReg + ", " + rightReg);
                code.emitLine("mflo " + destReg);
                break;
            }
            case SDIV: {
                // 尝试除法优化：将除以常数转换为乘法和移位
                if (right instanceof ConstantInt) {
                    int divisor = ((ConstantInt) right).getValue();
                    if (tryEmitOptimizedDiv(left, divisor, destReg)) {
                        break;
                    }
                }
                // 无法优化，使用 div 指令
                String leftReg = loadValueToReg(left, "$t8");
                String rightReg = loadValueToReg(right, "$t9");
                code.emitLine("div " + leftReg + ", " + rightReg);
                code.emitLine("mflo " + destReg);
                break;
            }
            case SREM: {
                // 尝试取模优化：使用除法优化计算商，然后 rem = n - q * d
                if (right instanceof ConstantInt) {
                    int divisor = ((ConstantInt) right).getValue();
                    if (tryEmitOptimizedRem(left, divisor, destReg)) {
                        break;
                    }
                }
                // 无法优化，使用 div 指令
                String leftReg = loadValueToReg(left, "$t8");
                String rightReg = loadValueToReg(right, "$t9");
                code.emitLine("div " + leftReg + ", " + rightReg);
                code.emitLine("mfhi " + destReg);
                break;
            }
            case AND: {
                String leftReg = loadValueToReg(left, "$t8");
                String rightReg = loadValueToReg(right, "$t9");
                code.emitLine("and " + destReg + ", " + leftReg + ", " + rightReg);
                break;
            }
            case OR: {
                String leftReg = loadValueToReg(left, "$t8");
                String rightReg = loadValueToReg(right, "$t9");
                code.emitLine("or " + destReg + ", " + leftReg + ", " + rightReg);
                break;
            }
        }

        storeIfSpilled(inst, destReg);
    }

    /**
     * 判断是否为2的幂
     */
    private boolean isPowerOfTwo(int n) {
        return n > 0 && (n & (n - 1)) == 0;
    }

    /**
     * 尝试生成优化的乘法代码
     * @param operand 被乘数
     * @param multiplier 乘数常量
     * @param destReg 目标寄存器
     * @return 如果成功优化返回true，否则返回false
     */
    private boolean tryEmitOptimizedMul(Value operand, int multiplier, String destReg) {
        // 处理特殊情况
        if (multiplier == 0) {
            code.emitLine("li " + destReg + ", 0");
            return true;
        }
        if (multiplier == 1) {
            String opReg = loadValueToReg(operand, "$t8");
            if (!opReg.equals(destReg)) {
                code.emitLine("move " + destReg + ", " + opReg);
            }
            return true;
        }
        if (multiplier == -1) {
            String opReg = loadValueToReg(operand, "$t8");
            code.emitLine("subu " + destReg + ", $zero, " + opReg);
            return true;
        }

        // 处理负数乘法：x * (-n) = -(x * n)
        boolean isNegative = multiplier < 0;
        int absMultiplier = isNegative ? -multiplier : multiplier;

        // 使用MulOptimizer尝试分解乘数为移位和加减法的组合
        MulOptimizer.MulDecomposition decomp = MulOptimizer.tryDecompose(absMultiplier);
        if (decomp != null) {
            emitMulDecomposition(operand, decomp, destReg, isNegative);
            return true;
        }

        return false;
    }

    /**
     * 生成乘法分解后的代码
     */
    private void emitMulDecomposition(Value operand, MulOptimizer.MulDecomposition decomp, String destReg, boolean negate) {
        String opReg = loadValueToReg(operand, "$t8");

        if (decomp.shifts.size() == 1 && decomp.isAdd.get(0)) {
            // 单次移位
            int shift = decomp.shifts.get(0);
            if (shift == 0) {
                if (negate) {
                    code.emitLine("subu " + destReg + ", $zero, " + opReg);
                } else if (!opReg.equals(destReg)) {
                    code.emitLine("move " + destReg + ", " + opReg);
                }
            } else {
                code.emitLine("sll " + destReg + ", " + opReg + ", " + shift);
                if (negate) {
                    code.emitLine("subu " + destReg + ", $zero, " + destReg);
                }
            }
            return;
        }

        // 多次操作，需要使用临时寄存器
        // 第一个操作：初始化结果
        int firstShift = decomp.shifts.get(0);
        if (firstShift == 0) {
            if (!opReg.equals(destReg)) {
                code.emitLine("move " + destReg + ", " + opReg);
            }
        } else {
            code.emitLine("sll " + destReg + ", " + opReg + ", " + firstShift);
        }

        // 后续操作
        for (int i = 1; i < decomp.shifts.size(); i++) {
            int shift = decomp.shifts.get(i);
            boolean isAdd = decomp.isAdd.get(i);

            if (shift == 0) {
                // 直接加减 opReg
                if (isAdd) {
                    code.emitLine("addu " + destReg + ", " + destReg + ", " + opReg);
                } else {
                    code.emitLine("subu " + destReg + ", " + destReg + ", " + opReg);
                }
            } else {
                // 先移位到临时寄存器，再加减
                code.emitLine("sll $t9, " + opReg + ", " + shift);
                if (isAdd) {
                    code.emitLine("addu " + destReg + ", " + destReg + ", $t9");
                } else {
                    code.emitLine("subu " + destReg + ", " + destReg + ", $t9");
                }
            }
        }

        // 如果是负数乘法，取反结果
        if (negate) {
            code.emitLine("subu " + destReg + ", $zero, " + destReg);
        }
    }

    /**
     * 尝试生成优化的除法代码
     * 将除以常数转换为乘法和移位操作
     * 
     * 核心公式：quotient = (n * m) >> (32 + shift)
     * 其中 m 是魔数，通过 DivOptimizer 计算得到
     * 
     * @param dividend 被除数
     * @param divisor 除数常量
     * @param destReg 目标寄存器
     * @return 如果成功优化返回true，否则返回false
     */
    private boolean tryEmitOptimizedDiv(Value dividend, int divisor, String destReg) {
        // 特殊情况处理
        if (divisor == 0) {
            return false; // 除以0不优化
        }
        if (divisor == 1) {
            String divReg = loadValueToReg(dividend, "$t8");
            if (!divReg.equals(destReg)) {
                code.emitLine("move " + destReg + ", " + divReg);
            }
            return true;
        }
        if (divisor == -1) {
            String divReg = loadValueToReg(dividend, "$t8");
            code.emitLine("subu " + destReg + ", $zero, " + divReg);
            return true;
        }
        
        // 处理负除数：使用绝对值计算，最后取反
        boolean negDivisor = divisor < 0;
        int absDivisor = negDivisor ? -divisor : divisor;
        
        // 对于 2 的幂次方，使用特殊优化
        if (DivOptimizer.isPowerOfTwo(absDivisor)) {
            return emitPowerOfTwoDiv(dividend, absDivisor, destReg, negDivisor);
        }
        
        // 使用魔数方法优化
        DivOptimizer.DivMagic magic = DivOptimizer.computeSignedMagic(absDivisor);
        if (magic == null) {
            return false;
        }
        
        return emitMagicDiv(dividend, magic, destReg, negDivisor);
    }
    
    /**
     * 生成 2 的幂次方除法优化代码
     * 对于有符号除法，需要处理负数向零取整的问题
     * 
     * 算法：
     * if (n < 0) {
     *     q = (n + (2^k - 1)) >> k;
     * } else {
     *     q = n >> k;
     * }
     * 
     * 优化实现（无分支）：
     * sign = n >> 31                    // 符号位扩展：n < 0 时为 -1，否则为 0
     * bias = sign >>> (32 - k)          // n < 0 时为 2^k - 1，否则为 0
     * q = (n + bias) >> k
     */
    private boolean emitPowerOfTwoDiv(Value dividend, int absDivisor, String destReg, boolean negDivisor) {
        int k = DivOptimizer.getPowerOfTwo(absDivisor);
        if (k < 0 || k > 30) {
            return false;
        }
        
        String divReg = loadValueToReg(dividend, "$t8");
        
        if (k == 0) {
            // 除以 1
            if (!divReg.equals(destReg)) {
                code.emitLine("move " + destReg + ", " + divReg);
            }
        } else {
            // sign = n >> 31
            code.emitLine("sra $t9, " + divReg + ", 31");
            // bias = sign >>> (32 - k) = (2^k - 1) if n < 0, else 0
            code.emitLine("srl $t9, $t9, " + (32 - k));
            // n + bias
            code.emitLine("addu $t9, " + divReg + ", $t9");
            // (n + bias) >> k
            code.emitLine("sra " + destReg + ", $t9, " + k);
        }
        
        // 如果原除数为负，结果取反
        if (negDivisor) {
            code.emitLine("subu " + destReg + ", $zero, " + destReg);
        }
        
        return true;
    }
    
    /**
     * 使用魔数方法生成除法优化代码
     * 
     * 核心算法：
     * 1. 计算 n * m（使用 multu/mult 得到 64 位结果）
     * 2. 取 HI 寄存器（高 32 位）
     * 3. 如果 needAdd，加上 n（处理 m >= 2^32 的情况）
     * 4. 算术右移 shift 位
     * 5. 处理符号：加上 n 的符号位（向零取整修正）
     */
    private boolean emitMagicDiv(Value dividend, DivOptimizer.DivMagic magic, String destReg, boolean negDivisor) {
        String divReg = loadValueToReg(dividend, "$t8");
        
        // 加载魔数到寄存器
        long m = magic.multiplier;
        code.emitLine("li $t9, " + (int)m);
        
        // 有符号乘法：n * m
        // 使用 mult 得到有符号乘法结果
        code.emitLine("mult " + divReg + ", $t9");
        
        // 取 HI 寄存器（高 32 位）
        code.emitLine("mfhi " + destReg);
        
        // 如果 needAdd，需要加上被除数
        // 这是因为实际的 m 超过了 32 位，我们用 m' = m - 2^32
        // (n * m) >> 32 = (n * (m' + 2^32)) >> 32 = (n * m') >> 32 + n
        if (magic.needAdd) {
            code.emitLine("addu " + destReg + ", " + destReg + ", " + divReg);
        }
        
        // 算术右移 shift 位
        if (magic.shift > 0) {
            code.emitLine("sra " + destReg + ", " + destReg + ", " + magic.shift);
        }
        
        // 符号修正：对于有符号除法，需要处理向零取整
        // 如果被除数为负且结果不精确，需要加 1
        // 简化处理：加上被除数的符号位（n >> 31）
        code.emitLine("srl $t9, " + divReg + ", 31");
        code.emitLine("addu " + destReg + ", " + destReg + ", $t9");
        
        // 如果原除数为负，结果取反
        if (negDivisor) {
            code.emitLine("subu " + destReg + ", $zero, " + destReg);
        }
        
        return true;
    }
    
    /**
     * 尝试生成优化的取模代码
     * 使用公式：rem = n - (n / d) * d
     * 
     * @param dividend 被除数
     * @param divisor 除数常量
     * @param destReg 目标寄存器
     * @return 如果成功优化返回true，否则返回false
     */
    private boolean tryEmitOptimizedRem(Value dividend, int divisor, String destReg) {
        // 特殊情况处理
        if (divisor == 0) {
            return false;
        }
        if (divisor == 1 || divisor == -1) {
            // n % 1 = 0, n % -1 = 0
            code.emitLine("li " + destReg + ", 0");
            return true;
        }
        
        int absDivisor = divisor < 0 ? -divisor : divisor;
        
        // 对于 2 的幂次方，使用特殊优化
        if (DivOptimizer.isPowerOfTwo(absDivisor)) {
            return emitPowerOfTwoRem(dividend, absDivisor, destReg);
        }
        
        // 使用魔数方法：先计算商，再计算 rem = n - q * d
        DivOptimizer.DivMagic magic = DivOptimizer.computeSignedMagic(absDivisor);
        if (magic == null) {
            return false;
        }
        
        return emitMagicRem(dividend, divisor, magic, destReg);
    }
    
    /**
     * 生成 2 的幂次方取模优化代码
     * 
     * 对于有符号数，n % (2^k) 的结果符号与 n 相同
     * 
     * 算法：
     * if (n >= 0) {
     *     rem = n & (2^k - 1);
     * } else {
     *     rem = -(-n & (2^k - 1));
     * }
     * 
     * 优化实现（使用除法结果）：
     * q = n / (2^k)  // 使用 emitPowerOfTwoDiv
     * rem = n - q * (2^k)
     */
    private boolean emitPowerOfTwoRem(Value dividend, int absDivisor, String destReg) {
        int k = DivOptimizer.getPowerOfTwo(absDivisor);
        if (k < 0 || k > 30) {
            return false;
        }
        
        String divReg = loadValueToReg(dividend, "$t8");
        
        // 方法：计算 q = n / 2^k，然后 rem = n - q * 2^k = n - (q << k)
        // 计算商（复用 2 的幂次方除法逻辑）
        // sign = n >> 31
        code.emitLine("sra $t9, " + divReg + ", 31");
        // bias = sign >>> (32 - k)
        code.emitLine("srl $t9, $t9, " + (32 - k));
        // n + bias
        code.emitLine("addu $t9, " + divReg + ", $t9");
        // q = (n + bias) >> k
        code.emitLine("sra $t9, $t9, " + k);
        // q * 2^k = q << k
        code.emitLine("sll $t9, $t9, " + k);
        // rem = n - q * 2^k
        code.emitLine("subu " + destReg + ", " + divReg + ", $t9");
        
        return true;
    }
    
    /**
     * 使用魔数方法生成取模优化代码
     * rem = n - q * d
     * 
     * 注意：不能使用 $at 作为临时寄存器，因为 li 加载大常数时会隐式使用 $at
     * 解决方案：使用栈来保存商
     */
    private boolean emitMagicRem(Value dividend, int divisor, DivOptimizer.DivMagic magic, String destReg) {
        String divReg = loadValueToReg(dividend, "$t8");
        int absDivisor = divisor < 0 ? -divisor : divisor;
        
        // 分配栈空间：[0] = 被除数，[4] = 商
        code.emitLine("addiu $sp, $sp, -8");
        code.emitLine("sw " + divReg + ", 0($sp)");
        
        // 计算商
        // 加载魔数
        code.emitLine("li $t9, " + (int)magic.multiplier);
        
        // 有符号乘法
        code.emitLine("mult " + divReg + ", $t9");
        code.emitLine("mfhi $t9");  // 商的初始值放到 $t9
        
        // 如果 needAdd
        if (magic.needAdd) {
            code.emitLine("addu $t9, $t9, " + divReg);
        }
        
        // 算术右移
        if (magic.shift > 0) {
            code.emitLine("sra $t9, $t9, " + magic.shift);
        }
        
        // 符号修正：加上被除数的符号位
        code.emitLine("srl $t8, " + divReg + ", 31");
        code.emitLine("addu $t9, $t9, $t8");
        
        // 将商保存到栈上
        code.emitLine("sw $t9, 4($sp)");
        
        // 现在 $t9 中是商（除以 |d| 的结果）
        // rem = n - q * |d|
        
        // 计算 q * |d|
        // 尝试使用乘法优化
        MulOptimizer.MulDecomposition mulDecomp = MulOptimizer.tryDecompose(absDivisor);
        if (mulDecomp != null) {
            // 使用优化的乘法
            // 从栈上加载商到 $t8
            code.emitLine("lw $t8, 4($sp)");
            // 计算 q * |d|，结果放到 destReg
            emitMulForRem(mulDecomp, "$t8", destReg);
            // 从栈上恢复被除数，计算 rem = n - q * |d|
            code.emitLine("lw $t9, 0($sp)");
            code.emitLine("subu " + destReg + ", $t9, " + destReg);
        } else {
            // 使用普通乘法
            // 从栈上加载商
            code.emitLine("lw $t8, 4($sp)");
            code.emitLine("li $t9, " + absDivisor);
            code.emitLine("mult $t8, $t9");
            code.emitLine("mflo $t9");
            // 从栈上恢复被除数
            code.emitLine("lw $t8, 0($sp)");
            code.emitLine("subu " + destReg + ", $t8, $t9");
        }
        
        // 恢复栈指针
        code.emitLine("addiu $sp, $sp, 8");
        
        return true;
    }
    
    /**
     * 为取模运算生成优化的乘法代码
     * 
     * 注意：不使用 $at 作为临时寄存器，因为 li 加载大常数时会隐式覆盖 $at
     * 
     * @param decomp 乘法分解结果
     * @param srcReg 源寄存器（商）- 应该使用 $t8
     * @param destReg 目标寄存器
     */
    private void emitMulForRem(MulOptimizer.MulDecomposition decomp, String srcReg, String destReg) {
        if (decomp.shifts.size() == 1 && decomp.isAdd.get(0)) {
            int shift = decomp.shifts.get(0);
            if (shift == 0) {
                code.emitLine("move " + destReg + ", " + srcReg);
            } else {
                code.emitLine("sll " + destReg + ", " + srcReg + ", " + shift);
            }
            return;
        }
        
        // 第一个操作
        int firstShift = decomp.shifts.get(0);
        if (firstShift == 0) {
            code.emitLine("move " + destReg + ", " + srcReg);
        } else {
            code.emitLine("sll " + destReg + ", " + srcReg + ", " + firstShift);
        }
        
        // 后续操作，使用 $t9 作为临时寄存器（不使用 $at）
        String tempReg = "$t9";
        for (int i = 1; i < decomp.shifts.size(); i++) {
            int shift = decomp.shifts.get(i);
            boolean isAdd = decomp.isAdd.get(i);
            
            if (shift == 0) {
                if (isAdd) {
                    code.emitLine("addu " + destReg + ", " + destReg + ", " + srcReg);
                } else {
                    code.emitLine("subu " + destReg + ", " + destReg + ", " + srcReg);
                }
            } else {
                if (isAdd) {
                    code.emitLine("sll " + tempReg + ", " + srcReg + ", " + shift);
                    code.emitLine("addu " + destReg + ", " + destReg + ", " + tempReg);
                } else {
                    code.emitLine("sll " + tempReg + ", " + srcReg + ", " + shift);
                    code.emitLine("subu " + destReg + ", " + destReg + ", " + tempReg);
                }
            }
        }
    }

    /**
     * 生成比较指令
     */
    private void emitIcmp(IcmpInst inst) {
        Value left = inst.getLeft();
        Value right = inst.getRight();
        String destReg = getRegOrTemp(inst, "$t8");

        String leftReg = loadValueToReg(left, "$t8");
        String rightReg = loadValueToReg(right, "$t9");

        switch (inst.getOp()) {
            case EQ:
                code.emitLine("seq " + destReg + ", " + leftReg + ", " + rightReg);
                break;
            case NE:
                code.emitLine("sne " + destReg + ", " + leftReg + ", " + rightReg);
                break;
            case SGT:
                code.emitLine("sgt " + destReg + ", " + leftReg + ", " + rightReg);
                break;
            case SGE:
                code.emitLine("sge " + destReg + ", " + leftReg + ", " + rightReg);
                break;
            case SLT:
                code.emitLine("slt " + destReg + ", " + leftReg + ", " + rightReg);
                break;
            case SLE:
                code.emitLine("sle " + destReg + ", " + leftReg + ", " + rightReg);
                break;
        }

        storeIfSpilled(inst, destReg);
    }

    /**
     * 生成分支指令
     */
    private void emitBranch(BranchInst inst, Function function, BasicBlock currentBlock) {
        String funcName = function.getName().substring(1);

        if (inst.isConditional()) {
            Value cond = inst.getCondition();
            String condReg = loadValueToReg(cond, "$t8");

            BasicBlock trueBlock = inst.getTrueBlock();
            BasicBlock falseBlock = inst.getFalseBlock();
            
            String trueLabel = funcName + "_" + trueBlock.getName();
            String falseLabel = funcName + "_" + falseBlock.getName();

            // 生成条件分支，需要处理Phi节点
            // 使用跳转表的方式处理：先生成到false块的Phi moves，然后beq跳到false
            // 然后生成到true块的Phi moves，然后跳转到true块
            
            // 检查目标块是否有Phi节点
            boolean trueHasPhi = hasPhiNodes(trueBlock);
            boolean falseHasPhi = hasPhiNodes(falseBlock);
            
            if (!trueHasPhi && !falseHasPhi) {
                // 没有Phi节点，使用简单的跳转
                code.emitLine("bne " + condReg + ", $zero, " + trueLabel);
                code.emitLine("j " + falseLabel);
            } else {
                // 有Phi节点，需要特殊处理
                // 生成：如果条件为真，跳到处理true块Phi的代码
                //       否则，处理false块Phi后跳转
                String phiTrueLabel = funcName + "_phi_true_" + currentBlock.getName();
                String phiFalseLabel = funcName + "_phi_false_" + currentBlock.getName();
                
                code.emitLine("bne " + condReg + ", $zero, " + phiTrueLabel);
                
                // False分支的Phi moves
                code.emitLabel(phiFalseLabel);
                emitPhiMoves(currentBlock, falseBlock);
                code.emitLine("j " + falseLabel);
                
                // True分支的Phi moves  
                code.emitLabel(phiTrueLabel);
                emitPhiMoves(currentBlock, trueBlock);
                code.emitLine("j " + trueLabel);
            }
        } else {
            BasicBlock targetBlock = inst.getTrueBlock();
            String targetLabel = funcName + "_" + targetBlock.getName();
            
            // 无条件跳转，处理目标块的Phi节点
            emitPhiMoves(currentBlock, targetBlock);
            code.emitLine("j " + targetLabel);
        }
    }
    
    /**
     * 检查基本块是否有Phi节点
     */
    private boolean hasPhiNodes(BasicBlock block) {
        for (Instruction inst : block.getInstructions()) {
            if (inst instanceof PhiInst) {
                return true;
            }
        }
        return false;
    }

    /**
     * 跳转线程化：获取无条件跳转链的最终目标块
     * 如果目标块只有一个无条件跳转且没有Phi节点，则跟踪到最终目标
     */
    private BasicBlock getJumpTarget(BasicBlock block) {
        Set<BasicBlock> visited = new HashSet<>();
        BasicBlock current = block;
        
        while (!visited.contains(current)) {
            visited.add(current);
            
            // 检查是否只有一个无条件跳转（可能还有Phi，但如果有Phi就不能跳过）
            List<Instruction> instructions = current.getInstructions();
            if (instructions.isEmpty()) {
                break;
            }
            
            // 过滤掉Phi指令，检查剩下的指令
            List<Instruction> nonPhiInsts = new ArrayList<>();
            for (Instruction inst : instructions) {
                if (!(inst instanceof PhiInst)) {
                    nonPhiInsts.add(inst);
                }
            }
            
            // 如果只有一个无条件跳转，且当前块没有Phi节点
            if (nonPhiInsts.size() == 1 && 
                nonPhiInsts.get(0) instanceof BranchInst &&
                !hasPhiNodes(current)) {
                BranchInst br = (BranchInst) nonPhiInsts.get(0);
                if (!br.isConditional()) {
                    current = br.getTrueBlock();
                    continue;
                }
            }
            break;
        }
        return current;
    }
    
    /**
     * 生成从sourceBlock跳转到targetBlock时需要的Phi moves
     * Phi节点的语义是：根据来源基本块选择对应的值
     */
    private void emitPhiMoves(BasicBlock sourceBlock, BasicBlock targetBlock) {
        // 收集所有Phi节点的moves，需要使用临时存储避免覆盖问题
        List<PhiInst> phiNodes = new ArrayList<>();
        for (Instruction inst : targetBlock.getInstructions()) {
            if (inst instanceof PhiInst) {
                phiNodes.add((PhiInst) inst);
            }
        }
        
        if (phiNodes.isEmpty()) {
            return;
        }
        
        // 为了避免Phi moves之间的相互覆盖，使用临时寄存器/栈
        // 简单策略：先将所有源值加载到临时位置，然后再move到目标
        // 这里使用栈来保存中间值
        
        if (phiNodes.size() == 1) {
            // 只有一个Phi节点，直接move
            PhiInst phi = phiNodes.get(0);
            Value srcValue = phi.getValueForBlock(sourceBlock);
            if (srcValue != null) {
                String srcReg = loadValueToReg(srcValue, "$t8");
                String destReg = getRegOrTemp(phi, "$t9");
                if (!srcReg.equals(destReg)) {
                    code.emitLine("move " + destReg + ", " + srcReg);
                }
                storeIfSpilled(phi, destReg);
            }
        } else {
            // 多个Phi节点，需要避免覆盖问题
            // 先将所有源值保存到栈上临时位置
            int tempStackSpace = phiNodes.size() * 4;
            emitAddi("$sp", "$sp", -tempStackSpace);
            spAdjustment += tempStackSpace;
            
            // 加载所有源值到临时栈位置
            for (int i = 0; i < phiNodes.size(); i++) {
                PhiInst phi = phiNodes.get(i);
                Value srcValue = phi.getValueForBlock(sourceBlock);
                if (srcValue != null) {
                    String srcReg = loadValueToReg(srcValue, "$t8");
                    code.emitLine("sw " + srcReg + ", " + (i * 4) + "($sp)");
                }
            }
            
            // 从临时栈位置加载到目标寄存器
            for (int i = 0; i < phiNodes.size(); i++) {
                PhiInst phi = phiNodes.get(i);
                Value srcValue = phi.getValueForBlock(sourceBlock);
                if (srcValue != null) {
                    String destReg = getRegOrTemp(phi, "$t8");
                    code.emitLine("lw " + destReg + ", " + (i * 4) + "($sp)");
                    storeIfSpilled(phi, destReg);
                }
            }
            
            // 恢复栈指针
            emitAddi("$sp", "$sp", tempStackSpace);
            spAdjustment -= tempStackSpace;
        }
    }

    /**
     * 生成返回指令
     */
    private void emitReturn(ReturnInst inst, Function function) {
        // 判断是否是main函数
        String funcName = function.getName().substring(1);
        boolean isMain = funcName.equals("main");

        Value retVal = inst.getReturnValue();

        // main 函数不需要设置返回值（因为后面直接 syscall 10 退出，$v0 会被覆盖）
        if (retVal != null && !isMain) {
            String retReg = loadValueToReg(retVal, "$v0");
            if (!retReg.equals("$v0")) {
                code.emitLine("move $v0, " + retReg);
            }
        }

        if (isMain) {
            // main函数使用syscall退出
            code.emitLine("li $v0, 10");
            code.emitLine("syscall");
        } else if (useLazyPrologue && !prologueEmitted) {
            // 未建立栈帧的路径，直接返回
            code.emitLine("jr $ra");
        } else {
            // 其他函数正常返回
            emitEpilogue(function);
            code.emitLine("jr $ra");
        }
    }

    /**
     * 生成函数调用指令
     */
    private void emitCall(CallInst inst) {
        Value callee = inst.getCallee();
        List<Value> args = inst.getArguments();
        String calleeName = callee.getName().substring(1);

        // 处理内置函数
        if (calleeName.equals("getint")) {
            code.emitLine("GETINT()");
            String destReg = getRegOrTemp(inst, "$t8");
            if (!destReg.equals("$v0")) {
                code.emitLine("move " + destReg + ", $v0");
            }
            storeIfSpilled(inst, destReg);
            return;
        } else if (calleeName.equals("putint")) {
            String argReg = loadValueToReg(args.get(0), "$a0");
            if (!argReg.equals("$a0")) {
                code.emitLine("move $a0, " + argReg);
            }
            code.emitLine("PUTINT()");
            return;
        } else if (calleeName.equals("putch")) {
            String argReg = loadValueToReg(args.get(0), "$a0");
            if (!argReg.equals("$a0")) {
                code.emitLine("move $a0, " + argReg);
            }
            code.emitLine("PUTCH()");
            return;
        } else if (calleeName.equals("putstr")) {
            String argReg = loadValueToReg(args.get(0), "$a0");
            if (!argReg.equals("$a0")) {
                code.emitLine("move $a0, " + argReg);
            }
            code.emitLine("PUTSTR()");
            return;
        }

        // 保存调用者保存的寄存器（$t0-$t9, $a0-$a3）
        // 简化处理：只保存$a0-$a3如果有参数的话

        // 对普通函数调用，如果使用 lazy prologue 且尚未生成，则先生成
        if (useLazyPrologue && !prologueEmitted) {
            emitPrologue(currentFunction);
        }

        // 传递额外参数（第5个及以后）
        // 关键：在每次修改 $sp 后，必须同步更新 spAdjustment
        // 这样 loadValueToReg 计算偏移时才能得到正确的值
        int extraArgsSpace = 0;
        if (args.size() > 4) {
            // 从最后一个参数开始倒序压栈
            for (int i = args.size() - 1; i >= 4; i--) {
                Value arg = args.get(i);
                // 加载参数值（此时 spAdjustment 用于调整偏移）
                String argReg = loadValueToReg(arg, "$t8");
                // 压栈
                emitAddi("$sp", "$sp", -4);
                code.emitLine("sw " + argReg + ", 0($sp)");
                // 关键：更新 spAdjustment 以便后续 loadValueToReg 正确计算偏移
                spAdjustment += 4;
                extraArgsSpace += 4;
            }
        }
        
        // 传递前4个参数（通过 $a0-$a3）
        for (int i = 0; i < Math.min(4, args.size()); i++) {
            Value arg = args.get(i);
            String argReg = loadValueToReg(arg, "$a" + i);
            if (!argReg.equals("$a" + i)) {
                code.emitLine("move $a" + i + ", " + argReg);
            }
        }

        // 调用函数
        code.emitLine("jal " + calleeName);

        // 恢复栈指针（如果有额外参数）
        if (extraArgsSpace > 0) {
            emitAddi("$sp", "$sp", extraArgsSpace);
            // 恢复 spAdjustment
            spAdjustment -= extraArgsSpace;
        }

        // 保存返回值
        if (inst.getName() != null && !inst.getName().isEmpty()) {
            String destReg = getRegOrTemp(inst, "$t8");
            if (!destReg.equals("$v0")) {
                code.emitLine("move " + destReg + ", $v0");
            }
            storeIfSpilled(inst, destReg);
        }
    }

    /**
     * 生成GEP指令
     */
    private void emitGep(GetElementPtrInst inst) {
        Value pointer = inst.getPointer();
        List<Value> indices = inst.getIndices();
        String destReg = getRegOrTemp(inst, "$t8");

        // 计算基地址
        if (pointer instanceof GlobalValue) {
            String name = pointer.getName().substring(1);
            code.emitLine("la " + destReg + ", " + name);
        } else if (pointer instanceof AllocaInst) {
            int offset = allocResult.allocaOffsets.get(pointer);
            emitAddi(destReg, "$sp", offset);
        } else if (pointer instanceof Argument) {
            Integer offset = allocResult.allocaOffsets.get(pointer);
            if (offset != null) {
                emitAddi(destReg, "$sp", offset);
            } else {
                // 指针参数，需要先加载
                String ptrReg = loadValueToReg(pointer, destReg);
                if (!ptrReg.equals(destReg)) {
                    code.emitLine("move " + destReg + ", " + ptrReg);
                }
            }
        } else {
            String ptrReg = loadValueToReg(pointer, destReg);
            if (!ptrReg.equals(destReg)) {
                code.emitLine("move " + destReg + ", " + ptrReg);
            }
        }

        // 计算偏移量
        ValueType currentType = ((PointerType) pointer.getType()).getPointToType();
        for (int i = 0; i < indices.size(); i++) {
            Value index = indices.get(i);
            int elementSize = 4; // 默认i32大小

            if (currentType instanceof ArrayType) {
                elementSize = getTypeSize(((ArrayType) currentType).getElementType());
                currentType = ((ArrayType) currentType).getElementType();
            }

            if (index instanceof ConstantInt) {
                int indexVal = ((ConstantInt) index).getValue();
                if (indexVal != 0) {
                    int offset = indexVal * elementSize;
                    emitAddi(destReg, destReg, offset);
                }
            } else {
                String indexReg = loadValueToReg(index, "$t9");
                // offset = index * elementSize
                if (isPowerOfTwo(elementSize)) {
                    int shift = Integer.numberOfTrailingZeros(elementSize);
                    if (shift > 0) {
                        code.emitLine("sll $t9, " + indexReg + ", " + shift);
                        code.emitLine("addu " + destReg + ", " + destReg + ", $t9");
                    } else {
                        code.emitLine("addu " + destReg + ", " + destReg + ", " + indexReg);
                    }
                } else {
                    code.emitLine("li $at, " + elementSize);
                    code.emitLine("mult " + indexReg + ", $at");
                    code.emitLine("mflo $t9");
                    code.emitLine("addu " + destReg + ", " + destReg + ", $t9");
                }
            }
        }

        storeIfSpilled(inst, destReg);
    }

    /**
     * 生成Zext指令（零扩展）
     */
    private void emitZext(ZextInst inst) {
        Value value = inst.getValue();
        String destReg = getRegOrTemp(inst, "$t8");
        String srcReg = loadValueToReg(value, "$t8");

        if (!srcReg.equals(destReg)) {
            code.emitLine("move " + destReg + ", " + srcReg);
        }
        // i1到i32的零扩展，值已经是0或1，不需要额外操作

        storeIfSpilled(inst, destReg);
    }

    /**
     * 将值加载到寄存器中
     */
    private String loadValueToReg(Value value, String tempReg) {
        if (value instanceof ConstantInt) {
            int val = ((ConstantInt) value).getValue();
            if (val == 0) {
                return "$zero";
            }
            code.emitLine("li " + tempReg + ", " + val);
            return tempReg;
        }

        // 处理函数参数 - 必须在valueToReg检查之前
        // 因为参数被保存到栈上(saveArguments)，需要从栈上加载
        if (value instanceof Argument) {
            Argument arg = (Argument) value;
            int argIndex = -1;
            List<Argument> args = currentFunction.getArguments();
            for (int i = 0; i < args.size(); i++) {
                if (args.get(i) == arg) {
                    argIndex = i;
                    break;
                }
            }
            
            if (argIndex >= 0 && argIndex < 4) {
                // 前4个参数
                if (useLazyPrologue && !prologueEmitted) {
                    return "$a" + argIndex;
                }
                if (allocResult.argOffsets.containsKey(arg)) {
                    // 参数已保存到栈上，从栈加载
                    // 需要加上 spAdjustment 来调整偏移
                    int offset = allocResult.argOffsets.get(arg) + spAdjustment;
                    code.emitLine("lw " + tempReg + ", " + offset + "($sp)");
                    return tempReg;
                } else {
                    // 参数还在 $a 寄存器中
                    return "$a" + argIndex;
                }
            } else if (argIndex >= 4) {
                // 第5个及以后的参数在调用者栈帧中
                if (useLazyPrologue && !prologueEmitted) {
                    int callerOffset = spAdjustment + (argIndex - 4) * 4;
                    code.emitLine("lw " + tempReg + ", " + callerOffset + "($sp)");
                    return tempReg;
                }
                // 需要加上 spAdjustment 来调整偏移
                int callerOffset = currentStackSize + spAdjustment + (argIndex - 4) * 4;
                code.emitLine("lw " + tempReg + ", " + callerOffset + "($sp)");
                return tempReg;
            }
        }

        // 检查是否有分配的寄存器
        String reg = allocResult.valueToReg.get(value);
        if (reg != null) {
            return reg;
        }

        // 检查是否溢出到栈
        Integer spillOffset = allocResult.valueToSpill.get(value);
        if (spillOffset != null) {
            if (spillOffset >= 0) {
                // 需要加上 spAdjustment 来调整偏移
                code.emitLine("lw " + tempReg + ", " + (spillOffset + spAdjustment) + "($sp)");
            } else {
                // 负偏移表示在调用者栈帧
                code.emitLine("lw " + tempReg + ", " + (currentStackSize + spAdjustment - spillOffset) + "($sp)");
            }
            return tempReg;
        }

        // 检查是否是alloca
        Integer allocaOffset = allocResult.allocaOffsets.get(value);
        if (allocaOffset != null) {
            // 需要加上 spAdjustment 来调整偏移
            code.emitLine("lw " + tempReg + ", " + (allocaOffset + spAdjustment) + "($sp)");
            return tempReg;
        }

        // 默认情况
        return tempReg;
    }

    /**
     * 获取值的寄存器或使用临时寄存器
     */
    private String getRegOrTemp(Value value, String tempReg) {
        String reg = allocResult.valueToReg.get(value);
        return reg != null ? reg : tempReg;
    }

    /**
     * 如果值溢出到栈，则存储
     */
    private void storeIfSpilled(Value value, String reg) {
        Integer spillOffset = allocResult.valueToSpill.get(value);
        if (spillOffset != null && spillOffset >= 0) {
            // 需要加上 spAdjustment 来调整偏移
            code.emitLine("sw " + reg + ", " + (spillOffset + spAdjustment) + "($sp)");
        }
    }

    /**
     * 获取类型大小
     */
    private int getTypeSize(ValueType type) {
        if (type instanceof IntegerType) {
            return 4;
        } else if (type instanceof ArrayType) {
            ArrayType arrayType = (ArrayType) type;
            return arrayType.getNumElements() * getTypeSize(arrayType.getElementType());
        } else if (type instanceof PointerType) {
            return 4;
        }
        return 4;
    }

    /**
     * 生成addi指令（处理立即数范围）
     */
    private void emitAddi(String dest, String src, int imm) {
        if (imm == 0) {
            if (!dest.equals(src)) {
                code.emitLine("move " + dest + ", " + src);
            }
        } else if (imm >= -32768 && imm <= 32767) {
            code.emitLine("addiu " + dest + ", " + src + ", " + imm);
        } else {
            code.emitLine("li $at, " + imm);
            code.emitLine("addu " + dest + ", " + src + ", $at");
        }
    }
}
