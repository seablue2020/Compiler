package llvm.pass;

import llvm.Value;
import llvm.analysis.DominatorTree;
import llvm.instruction.*;
import llvm.type.PointerType;
import llvm.type.ValueType;
import llvm.value.BasicBlock;
import llvm.value.Function;
import llvm.value.constant.ConstantInt;

import java.util.*;

/**
 * Mem2Reg Pass
 * 将可提升的 alloca 指令转换为 SSA 形式
 * 
 * 算法概述：
 * 1. 识别可提升的 alloca（只被 load/store 使用，没有取地址）
 * 2. 使用支配边界算法插入 phi 节点
 * 3. 重命名变量，用 SSA 值替换 load，消除 store
 */
public class Mem2RegPass extends Pass {
    
    private boolean debugMode = false;
    
    public Mem2RegPass() {
        super("Mem2Reg");
    }
    
    public void setDebugMode(boolean debug) {
        this.debugMode = debug;
    }
    
    @Override
    public boolean runOnFunction(Function func) {
        if (func.getBasicBlocks().isEmpty()) {
            return false;
        }
        
        // Step 1: 收集可提升的 alloca 指令
        List<AllocaInst> promotableAllocas = collectPromotableAllocas(func);
        
        if (promotableAllocas.isEmpty()) {
            return false;
        }
        
        if (debugMode) {
            System.out.println("[Mem2Reg] Found " + promotableAllocas.size() + 
                             " promotable allocas in " + func.getName());
        }
        
        // Step 2: 构建支配树
        DominatorTree domTree = new DominatorTree(func);
        
        if (debugMode) {
            System.out.println(domTree.printDomTree());
        }
        
        // Step 3: 对每个可提升的 alloca 执行提升
        for (AllocaInst alloca : promotableAllocas) {
            promoteAlloca(alloca, func, domTree);
        }
        
        return true;
    }
    
    /**
     * 收集可提升的 alloca 指令
     * 条件：
     * 1. 只被 load 和 store 使用
     * 2. 没有被取地址（没有被 GEP 使用或作为函数参数）
     * 3. 是标量类型（不是数组）
     */
    private List<AllocaInst> collectPromotableAllocas(Function func) {
        List<AllocaInst> result = new ArrayList<>();
        
        BasicBlock entryBlock = func.getBasicBlocks().get(0);
        
        for (Instruction inst : entryBlock.getInstructions()) {
            if (inst instanceof AllocaInst) {
                AllocaInst alloca = (AllocaInst) inst;
                if (isPromotable(alloca, func)) {
                    result.add(alloca);
                }
            }
        }
        
        return result;
    }
    
    /**
     * 判断 alloca 是否可提升
     */
    private boolean isPromotable(AllocaInst alloca, Function func) {
        // 获取 alloca 分配的类型
        ValueType allocatedType = ((PointerType) alloca.getType()).getPointToType();
        
        // 只处理标量类型（i32, i1 等），不处理数组
        if (!allocatedType.isIntegerType()) {
            return false;
        }
        
        // 检查所有使用：只能是 load 和 store
        for (BasicBlock bb : func.getBasicBlocks()) {
            for (Instruction inst : bb.getInstructions()) {
                if (inst instanceof LoadInst) {
                    LoadInst load = (LoadInst) inst;
                    // load 的指针是这个 alloca，OK
                    // 不需要额外检查
                } else if (inst instanceof StoreInst) {
                    StoreInst store = (StoreInst) inst;
                    // store 的指针是这个 alloca，OK
                    // 但如果 alloca 被存储的值是这个 alloca，则不可提升
                    if (store.getValue() == alloca) {
                        return false;
                    }
                } else if (inst instanceof GetElementPtrInst) {
                    GetElementPtrInst gep = (GetElementPtrInst) inst;
                    if (gep.getPointer() == alloca) {
                        // alloca 被 GEP 使用，不可提升
                        return false;
                    }
                } else if (inst instanceof CallInst) {
                    CallInst call = (CallInst) inst;
                    for (Value arg : call.getArgs()) {
                        if (arg == alloca) {
                            // alloca 被作为函数参数，不可提升
                            return false;
                        }
                    }
                }
            }
        }
        
        return true;
    }
    
    /**
     * 提升单个 alloca
     */
    private void promoteAlloca(AllocaInst alloca, Function func, DominatorTree domTree) {
        // 收集定义点（store 指令所在的基本块）和使用点（load 指令）
        Set<BasicBlock> defBlocks = new HashSet<>();
        List<StoreInst> stores = new ArrayList<>();
        List<LoadInst> loads = new ArrayList<>();
        
        for (BasicBlock bb : func.getBasicBlocks()) {
            for (Instruction inst : bb.getInstructions()) {
                if (inst instanceof StoreInst) {
                    StoreInst store = (StoreInst) inst;
                    if (store.getPointer() == alloca) {
                        defBlocks.add(bb);
                        stores.add(store);
                    }
                } else if (inst instanceof LoadInst) {
                    LoadInst load = (LoadInst) inst;
                    if (load.getPointer() == alloca) {
                        loads.add(load);
                    }
                }
            }
        }
        
        if (debugMode) {
            System.out.println("[Mem2Reg] Promoting " + alloca.getName() + 
                             ": " + stores.size() + " stores, " + loads.size() + " loads");
        }
        
        // 获取 alloca 分配的类型
        ValueType allocatedType = ((PointerType) alloca.getType()).getPointToType();
        
        // Step 1: 使用支配边界算法确定需要插入 phi 的位置
        Map<BasicBlock, PhiInst> phiNodes = insertPhiNodes(alloca, defBlocks, func, domTree, allocatedType);
        
        // Step 2: 重命名变量
        renameVariables(alloca, func, domTree, phiNodes, allocatedType);
        
        // Step 3: 删除 alloca 和相关的 store 指令
        BasicBlock entryBlock = func.getBasicBlocks().get(0);
        entryBlock.removeInstruction(alloca);
        
        for (StoreInst store : stores) {
            store.getParent().removeInstruction(store);
        }
    }
    
    /**
     * 使用支配边界算法插入 phi 节点
     */
    private Map<BasicBlock, PhiInst> insertPhiNodes(AllocaInst alloca, Set<BasicBlock> defBlocks,
                                                     Function func, DominatorTree domTree,
                                                     ValueType type) {
        Map<BasicBlock, PhiInst> phiNodes = new HashMap<>();
        
        // 工作列表算法
        Set<BasicBlock> hasAlready = new HashSet<>();
        Set<BasicBlock> everOnWorklist = new HashSet<>(defBlocks);
        Queue<BasicBlock> worklist = new LinkedList<>(defBlocks);
        
        while (!worklist.isEmpty()) {
            BasicBlock bb = worklist.poll();
            
            // 对于 bb 的每个支配边界
            for (BasicBlock df : domTree.getDominanceFrontier(bb)) {
                if (!hasAlready.contains(df)) {
                    // 在 df 的开头插入 phi 节点
                    String phiName = alloca.getName() + ".phi." + phiNodes.size();
                    PhiInst phi = new PhiInst(type, phiName);
                    
                    // 插入到基本块的开头
                    insertPhiAtBeginning(df, phi);
                    phiNodes.put(df, phi);
                    
                    hasAlready.add(df);
                    
                    if (!everOnWorklist.contains(df)) {
                        everOnWorklist.add(df);
                        worklist.add(df);
                    }
                }
            }
        }
        
        if (debugMode && !phiNodes.isEmpty()) {
            System.out.println("[Mem2Reg] Inserted " + phiNodes.size() + " phi nodes");
        }
        
        return phiNodes;
    }
    
    /**
     * 在基本块开头插入 phi 指令
     */
    private void insertPhiAtBeginning(BasicBlock block, PhiInst phi) {
        phi.setParent(block);
        List<Instruction> instructions = block.getInstructions();
        instructions.add(0, phi);
    }
    
    /**
     * 重命名变量
     * 使用支配树的 DFS 遍历
     */
    private void renameVariables(AllocaInst alloca, Function func, DominatorTree domTree,
                                  Map<BasicBlock, PhiInst> phiNodes, ValueType type) {
        // 值栈：存储每个定义点的值
        Deque<Value> valueStack = new ArrayDeque<>();
        
        // 初始值（未定义时使用 0）
        // 默认使用 i32 类型的 0
        ConstantInt initValue = new ConstantInt(0);
        valueStack.push(initValue);
        
        // 从入口块开始 DFS
        BasicBlock entry = func.getBasicBlocks().get(0);
        renameBlock(entry, alloca, domTree, phiNodes, valueStack);
    }
    
    /**
     * 重命名单个基本块
     */
    private void renameBlock(BasicBlock block, AllocaInst alloca, DominatorTree domTree,
                              Map<BasicBlock, PhiInst> phiNodes, Deque<Value> valueStack) {
        int pushCount = 0;  // 记录在这个块中压入栈的次数
        
        // 如果这个块有 phi 节点，它定义了新值
        if (phiNodes.containsKey(block)) {
            PhiInst phi = phiNodes.get(block);
            valueStack.push(phi);
            pushCount++;
        }
        
        // 处理块中的指令
        List<Instruction> instructions = new ArrayList<>(block.getInstructions());
        for (Instruction inst : instructions) {
            if (inst instanceof LoadInst) {
                LoadInst load = (LoadInst) inst;
                if (load.getPointer() == alloca) {
                    // 用栈顶的值替换这个 load 的所有使用
                    Value currentValue = valueStack.peek();
                    replaceAllUses(load, currentValue, block.getParent());
                    block.removeInstruction(load);
                }
            } else if (inst instanceof StoreInst) {
                StoreInst store = (StoreInst) inst;
                if (store.getPointer() == alloca) {
                    // 将存储的值压入栈
                    valueStack.push(store.getValue());
                    pushCount++;
                    // store 指令稍后会被删除
                }
            }
        }
        
        // 填充后继块的 phi 节点
        for (BasicBlock succ : block.getSuccessors()) {
            if (phiNodes.containsKey(succ)) {
                PhiInst phi = phiNodes.get(succ);
                Value currentValue = valueStack.peek();
                phi.addIncoming(currentValue, block);
            }
        }
        
        // 递归处理支配树的子节点
        for (BasicBlock child : domTree.getDomTreeChildren(block)) {
            renameBlock(child, alloca, domTree, phiNodes, valueStack);
        }
        
        // 恢复栈
        for (int i = 0; i < pushCount; i++) {
            valueStack.pop();
        }
    }
    
    /**
     * 替换值的所有使用
     */
    private void replaceAllUses(Value oldValue, Value newValue, Function func) {
        for (BasicBlock bb : func.getBasicBlocks()) {
            for (Instruction inst : bb.getInstructions()) {
                replaceUsesInInstruction(inst, oldValue, newValue);
            }
        }
    }
    
    /**
     * 在指令中替换值的使用
     */
    private void replaceUsesInInstruction(Instruction inst, Value oldValue, Value newValue) {
        if (inst instanceof BinaryInst) {
            BinaryInst binary = (BinaryInst) inst;
            if (binary.getLeft() == oldValue) {
                binary.setLeft(newValue);
            }
            if (binary.getRight() == oldValue) {
                binary.setRight(newValue);
            }
        } else if (inst instanceof IcmpInst) {
            IcmpInst icmp = (IcmpInst) inst;
            if (icmp.getLeft() == oldValue) {
                icmp.setLeft(newValue);
            }
            if (icmp.getRight() == oldValue) {
                icmp.setRight(newValue);
            }
        } else if (inst instanceof StoreInst) {
            StoreInst store = (StoreInst) inst;
            if (store.getValue() == oldValue) {
                store.setValue(newValue);
            }
        } else if (inst instanceof ReturnInst) {
            ReturnInst ret = (ReturnInst) inst;
            if (ret.getValue() == oldValue) {
                ret.setValue(newValue);
            }
        } else if (inst instanceof BranchInst) {
            BranchInst branch = (BranchInst) inst;
            if (branch.isConditional() && branch.getCondition() == oldValue) {
                branch.setCondition(newValue);
            }
        } else if (inst instanceof CallInst) {
            CallInst call = (CallInst) inst;
            List<Value> args = call.getArgs();
            for (int i = 0; i < args.size(); i++) {
                if (args.get(i) == oldValue) {
                    call.setArgument(i, newValue);
                }
            }
        } else if (inst instanceof ZextInst) {
            ZextInst zext = (ZextInst) inst;
            if (zext.getValue() == oldValue) {
                zext.setValue(newValue);
            }
        } else if (inst instanceof PhiInst) {
            PhiInst phi = (PhiInst) inst;
            for (BasicBlock bb : phi.getIncomingBlocks()) {
                if (phi.getValueForBlock(bb) == oldValue) {
                    phi.setValueForBlock(bb, newValue);
                }
            }
        } else if (inst instanceof GetElementPtrInst) {
            GetElementPtrInst gep = (GetElementPtrInst) inst;
            if (gep.getPointer() == oldValue) {
                gep.setPointer(newValue);
            }
            List<Value> indices = gep.getIndices();
            for (int i = 0; i < indices.size(); i++) {
                if (indices.get(i) == oldValue) {
                    gep.setIndex(i, newValue);
                }
            }
        } else if (inst instanceof LoadInst) {
            LoadInst load = (LoadInst) inst;
            if (load.getPointer() == oldValue) {
                load.setPointer(newValue);
            }
        }
    }
}
