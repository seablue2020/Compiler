package llvm;

import frontend.ast.*;
import frontend.ast.Decl.*;
import frontend.ast.Expr.*;
import frontend.ast.Stmt.*;
import frontend.TokenType;
import llvm.instruction.*;
import llvm.type.*;
import llvm.value.*;
import llvm.value.constant.*;

import java.util.*;

public class IrBuilder implements Decl.Visitor<Value>, Expr.Visitor<Value>, Stmt.Visitor<Value> {
    
    private final CompUnit compUnit;
    private final Module module;
    
    // Symbol table for tracking variables
    private final Map<String, Value> symbolTable = new HashMap<>();
    private final Map<String, Value> globalSymbolTable = new HashMap<>();
    
    // Current function being built
    private Function currentFunction;
    
    // Current basic block being built
    private BasicBlock currentBlock;
    
    // Counter for generating unique names
    private int tempCounter = 0;
    private int blockCounter = 0;
    
    // Stack to track loop contexts for break/continue
    private final Stack<LoopContext> loopStack = new Stack<>();
    
    // Track which builtin functions are used
    private final Set<String> usedBuiltins = new HashSet<>();
    
    // Registry to track defined functions and their types
    private final Map<String, Function> functionRegistry = new HashMap<>();
    
    // Global variable counter
    private int globalCounter = 0;

    // 控制流上下文：当前条件成立/不成立时应跳转的目标块
    private BasicBlock trueBlock = null;
    private BasicBlock falseBlock = null;

    public IrBuilder(CompUnit compUnit) {
        this.compUnit = compUnit;
        this.module = new Module();
    }
    
    public Module build() {
        buildCompUnit();
        return module;
    }

    // Helper class for loop context
    private static class LoopContext {
        BasicBlock continueBlock;
        BasicBlock breakBlock;
        
        LoopContext(BasicBlock continueBlock, BasicBlock breakBlock) {
            this.continueBlock = continueBlock;
            this.breakBlock = breakBlock;
        }
    }

    // Generate unique temporary name
    private String nextTemp() {
        return "%t" + (tempCounter++);
    }
    
    // Generate unique block label
    private String nextBlock() {
        return "b" + (blockCounter++);
    }
    
    // Generate unique global name
    private String nextGlobal(String base) {
        return "@" + base + "_" + (globalCounter++);
    }

    // CompUnit -> {Decl} {FuncDef} MainFuncDef
    private void buildCompUnit() {
        // Process global declarations
        for (Decl decl : compUnit.decls) {
            decl.accept(this);
        }

        // Process function definitions
        for (FuncDef funcDef : compUnit.funcDefs) {
            funcDef.accept(this);
        }

        // Process main function
        compUnit.mainFuncDef.accept(this);
        
        // Add builtin function declarations
        addBuiltinDeclarations();
    }
    
    private void addBuiltinDeclarations() {
        // Only add declarations for functions that are actually used
        if (usedBuiltins.contains("@getint")) {
            FunctionType getintType = new FunctionType(IntegerType.I32, new ArrayList<>());
            Function getint = new Function(getintType, "@getint", true);
            module.addFunction(getint);
        }
        
        if (usedBuiltins.contains("@putint")) {
            List<ValueType> putintParams = new ArrayList<>();
            putintParams.add(IntegerType.I32);
            FunctionType putintType = new FunctionType(VoidType.VOID, putintParams);
            Function putint = new Function(putintType, "@putint", true);
            module.addFunction(putint);
        }
        
        if (usedBuiltins.contains("@putch")) {
            List<ValueType> putchParams = new ArrayList<>();
            putchParams.add(IntegerType.I32);
            FunctionType putchType = new FunctionType(VoidType.VOID, putchParams);
            Function putch = new Function(putchType, "@putch", true);
            module.addFunction(putch);
        }
        
        if (usedBuiltins.contains("@putstr")) {
            List<ValueType> putstrParams = new ArrayList<>();
            putstrParams.add(new PointerType(IntegerType.I32));
            FunctionType putstrType = new FunctionType(VoidType.VOID, putstrParams);
            Function putstr = new Function(putstrType, "@putstr", true);
            module.addFunction(putstr);
        }
    }

    // ========== Decl Visitors ==========
    
    @Override
    public Value visitConstDecl(ConstDecl constDecl) {
        for (ConstDef constDef : constDecl.constDefs) {
            constDef.accept(this);
        }
        return null;
    }

    @Override
    public Value visitConstDef(ConstDef constDef) {
        String name = constDef.identifier.getContent();
        
        if (currentFunction == null) {
            // Global constant
            String globalName = "@" + name;
            
            if (constDef.arraySize == null) {
                // Scalar constant
                int value = evaluateConstExp(constDef.constInitVal.singleValue);
                GlobalValue global = new GlobalValue(IntegerType.I32, globalName, true);
                global.setInitializer(new ConstantInt(value));
                module.addGlobalVariable(global);
                symbolTable.put(name, global);
                globalSymbolTable.put(name, global);
            } else {
                // Array constant
                int size = evaluateConstExp(constDef.arraySize);
                ArrayType arrayType = new ArrayType(IntegerType.I32, size);
                GlobalValue global = new GlobalValue(arrayType, globalName, true);
                
                List<ConstantInt> elements = new ArrayList<>();
                if (constDef.constInitVal.arrayValues != null) {
                    for (ConstExp exp : constDef.constInitVal.arrayValues) {
                        elements.add(new ConstantInt(evaluateConstExp(exp)));
                    }
                }
                // Fill remaining with zeros
                while (elements.size() < size) {
                    elements.add(ConstantInt.ZERO);
                }
                
                global.setInitializer(new ConstantArray(arrayType, elements));
                module.addGlobalVariable(global);
                symbolTable.put(name, global);
                globalSymbolTable.put(name, global);
            }
        } else {
            // Local constant - treat as regular variable with constant initializer
            if (constDef.arraySize == null) {
                // Scalar constant
                AllocaInst alloca = new AllocaInst(IntegerType.I32, nextTemp());
                currentBlock.addInstruction(alloca);
                
                int value = evaluateConstExp(constDef.constInitVal.singleValue);
                StoreInst store = new StoreInst(new ConstantInt(value), alloca);
                currentBlock.addInstruction(store);
                
                symbolTable.put(name, alloca);
            } else {
                // Array constant
                int size = evaluateConstExp(constDef.arraySize);
                ArrayType arrayType = new ArrayType(IntegerType.I32, size);
                AllocaInst alloca = new AllocaInst(arrayType, nextTemp());
                currentBlock.addInstruction(alloca);
                
                if (constDef.constInitVal.arrayValues != null) {
                    for (int i = 0; i < constDef.constInitVal.arrayValues.size(); i++) {
                        ConstExp exp = constDef.constInitVal.arrayValues.get(i);
                        int value = evaluateConstExp(exp);
                        
                        // GEP to get element pointer
                        List<Value> indices = new ArrayList<>();
                        indices.add(ConstantInt.ZERO);
                        indices.add(new ConstantInt(i));
                        GetElementPtrInst gep = new GetElementPtrInst(alloca, indices, nextTemp());
                        currentBlock.addInstruction(gep);
                        
                        // Store value
                        StoreInst store = new StoreInst(new ConstantInt(value), gep);
                        currentBlock.addInstruction(store);
                    }
                }
                
                symbolTable.put(name, alloca);
            }
        }
        
        return null;
    }

    @Override
    public Value visitVarDecl(VarDecl varDecl) {
        for (VarDef varDef : varDecl.varDefs) {
            // Pass static information through context
            visitVarDefWithContext(varDef, varDecl.isStatic);
        }
        return null;
    }
    
    private void visitVarDefWithContext(VarDef varDef, boolean isStatic) {
        String name = varDef.identifier.getContent();
        
        if (currentFunction == null || isStatic) {
            // Global or static variable
            String globalName = currentFunction == null ? "@" + name : currentFunction.getName() + "." + name;
            
            if (varDef.arraySize == null) {
                // Scalar variable
                GlobalValue global = new GlobalValue(IntegerType.I32, globalName, false);
                
                if (varDef.initVal != null && varDef.initVal.singleValue != null) {
                    int value = evaluateConstExp(varDef.initVal.singleValue.addExp);
                    global.setInitializer(new ConstantInt(value));
                } else {
                    global.setInitializer(ConstantInt.ZERO);
                }
                
                module.addGlobalVariable(global);
                symbolTable.put(name, global);
                globalSymbolTable.put(name, global);
            } else {
                // Array variable
                int size = evaluateConstExp(varDef.arraySize);
                ArrayType arrayType = new ArrayType(IntegerType.I32, size);
                GlobalValue global = new GlobalValue(arrayType, globalName, false);
                
                List<ConstantInt> elements = new ArrayList<>();
                if (varDef.initVal != null && varDef.initVal.arrayValues != null) {
                    for (Exp exp : varDef.initVal.arrayValues) {
                        elements.add(new ConstantInt(evaluateConstExp(exp.addExp)));
                    }
                }
                // Fill remaining with zeros
                while (elements.size() < size) {
                    elements.add(ConstantInt.ZERO);
                }
                
                global.setInitializer(new ConstantArray(arrayType, elements));
                module.addGlobalVariable(global);
                symbolTable.put(name, global);
                globalSymbolTable.put(name, global);
            }
        } else {
            // Local variable
            if (varDef.arraySize == null) {
                // Scalar variable
                AllocaInst alloca = new AllocaInst(IntegerType.I32, nextTemp());
                currentBlock.addInstruction(alloca);
                
                if (varDef.initVal != null && varDef.initVal.singleValue != null) {
                    Value initValue = varDef.initVal.singleValue.accept(this);
                    StoreInst store = new StoreInst(initValue, alloca);
                    currentBlock.addInstruction(store);
                }
                
                symbolTable.put(name, alloca);
            } else {
                // Array variable
                int size = evaluateConstExp(varDef.arraySize);
                ArrayType arrayType = new ArrayType(IntegerType.I32, size);
                AllocaInst alloca = new AllocaInst(arrayType, nextTemp());
                currentBlock.addInstruction(alloca);
                
                if (varDef.initVal != null && varDef.initVal.arrayValues != null) {
                    for (int i = 0; i < varDef.initVal.arrayValues.size(); i++) {
                        Exp exp = varDef.initVal.arrayValues.get(i);
                        Value value = exp.accept(this);
                        
                        // GEP to get element pointer
                        List<Value> indices = new ArrayList<>();
                        indices.add(ConstantInt.ZERO);
                        indices.add(new ConstantInt(i));
                        GetElementPtrInst gep = new GetElementPtrInst(alloca, indices, nextTemp());
                        currentBlock.addInstruction(gep);
                        
                        // Store value
                        StoreInst store = new StoreInst(value, gep);
                        currentBlock.addInstruction(store);
                    }
                }
                
                symbolTable.put(name, alloca);
            }
        }
    }

    @Override
    public Value visitVarDef(VarDef varDef) {
        // This should not be called directly; use visitVarDefWithContext
        visitVarDefWithContext(varDef, false);
        return null;
    }

    @Override
    public Value visitFuncDef(FuncDef funcDef) {
        String funcName = "@" + funcDef.identifier.getContent();
        
        // Determine return type
        ValueType returnType = funcDef.funcType.getContent().equals("void") ? 
                              VoidType.VOID : IntegerType.I32;
        
        // Determine parameter types
        List<ValueType> paramTypes = new ArrayList<>();
        if (funcDef.funcFParams != null) {
            for (FuncFParam param : funcDef.funcFParams.funcFParams) {
                if (param.isArray) {
                    paramTypes.add(new PointerType(IntegerType.I32));
                } else {
                    paramTypes.add(IntegerType.I32);
                }
            }
        }
        
        FunctionType funcType = new FunctionType(returnType, paramTypes);
        currentFunction = new Function(funcType, funcName, false);
        
        // Register the function in the function registry
        functionRegistry.put(funcName, currentFunction);
        
        // Save old symbol table
        Map<String, Value> oldSymbolTable = new HashMap<>(symbolTable);
        symbolTable.clear();
        
        // Add parameters
        if (funcDef.funcFParams != null) {
            for (int i = 0; i < funcDef.funcFParams.funcFParams.size(); i++) {
                FuncFParam param = funcDef.funcFParams.funcFParams.get(i);
                Argument arg = new Argument(paramTypes.get(i), "%" + param.identifier.getContent(), i);
                currentFunction.addArgument(arg);
            }
        }
        
        // Create entry block
        currentBlock = new BasicBlock(nextBlock());
        currentFunction.addBasicBlock(currentBlock);
        
        // Allocate space for parameters and store them
        if (funcDef.funcFParams != null) {
            for (int i = 0; i < funcDef.funcFParams.funcFParams.size(); i++) {
                FuncFParam param = funcDef.funcFParams.funcFParams.get(i);
                Argument arg = currentFunction.getArguments().get(i);
                
                if (param.isArray) {
                    // For array parameters, use the argument directly (it's already a pointer)
                    symbolTable.put(param.identifier.getContent(), arg);
                } else {
                    // For scalar parameters, allocate and store
                    AllocaInst alloca = new AllocaInst(arg.getType(), "%" + param.identifier.getContent() + ".addr");
                    currentBlock.addInstruction(alloca);
                    
                    StoreInst store = new StoreInst(arg, alloca);
                    currentBlock.addInstruction(store);
                    
                    symbolTable.put(param.identifier.getContent(), alloca);
                }
            }
        }
        
        // Build function body
        funcDef.funcBody.accept(this);
        
        // Add default return if needed
        if (currentBlock != null && !hasTerminator(currentBlock)) {
            if (returnType.isVoidType()) {
                currentBlock.addInstruction(new ReturnInst());
            } else {
                currentBlock.addInstruction(new ReturnInst(ConstantInt.ZERO));
            }
        }
        
        module.addFunction(currentFunction);
        
        // Restore symbol table
        symbolTable.clear();
        symbolTable.putAll(oldSymbolTable);
        currentFunction = null;
        currentBlock = null;
        
        return null;
    }

    @Override
    public Value visitFuncFParams(FuncFParams funcFParams) {
        // Handled in visitFuncDef
        return null;
    }

    @Override
    public Value visitFuncFParam(FuncFParam funcFParam) {
        // Handled in visitFuncDef
        return null;
    }

    @Override
    public Value visitMainFuncDef(MainFuncDef mainFuncDef) {
        String funcName = "@main";
        
        FunctionType funcType = new FunctionType(IntegerType.I32, new ArrayList<>());
        currentFunction = new Function(funcType, funcName, false);
        
        // Register the function in the function registry
        functionRegistry.put(funcName, currentFunction);
        
        // Save old symbol table
        Map<String, Value> oldSymbolTable = new HashMap<>(symbolTable);
        symbolTable.clear();
        
        // Create entry block
        currentBlock = new BasicBlock(nextBlock());
        currentFunction.addBasicBlock(currentBlock);
        
        // Build function body
        mainFuncDef.funcBody.accept(this);
        
        // Add default return if needed
        if (currentBlock != null && !hasTerminator(currentBlock)) {
            currentBlock.addInstruction(new ReturnInst(ConstantInt.ZERO));
        }
        
        module.addFunction(currentFunction);
        
        // Restore symbol table
        symbolTable.clear();
        symbolTable.putAll(oldSymbolTable);
        currentFunction = null;
        currentBlock = null;
        
        return null;
    }
    
    private boolean hasTerminator(BasicBlock block) {
        List<Instruction> insts = block.getInstructions();
        if (insts.isEmpty()) return false;
        Instruction last = insts.get(insts.size() - 1);
        return last instanceof ReturnInst || last instanceof BranchInst;
    }

    // ========== Stmt Visitors ==========
    
    @Override
    public Value visitBlock(Block block) {
        // Save symbol table
        Map<String, Value> savedSymbols = new HashMap<>(symbolTable);
        
        for (BlockItem item : block.items) {
            if (currentBlock == null || hasTerminator(currentBlock)) {
                break; // Don't process unreachable code
            }
            
            item.accept(new frontend.ast.BlockItemVisitor<Value>() {
                @Override
                public Value visitDecl(Decl decl) {
                    return decl.accept(IrBuilder.this);
                }

                @Override
                public Value visitStmt(Stmt stmt) {
                    return stmt.accept(IrBuilder.this);
                }
            });
        }
        
        // Restore symbol table
        symbolTable.clear();
        symbolTable.putAll(savedSymbols);
        
        return null;
    }

    @Override
    public Value visitAssignment(Assignment assignment) {
        Value rvalue = assignment.exp.accept(this);
        
        String varName = assignment.lVal.ident.getContent();
        Value pointer = lookupVariable(varName);
        
        if (assignment.lVal.arrayIndex != null) {
            // Array element assignment
            Value index = assignment.lVal.arrayIndex.accept(this);
            
            // Check if pointer is array type or pointer type
            ValueType ptrType = pointer.getType();
            List<Value> indices = new ArrayList<>();
            
            if (ptrType instanceof PointerType) {
                PointerType pointerType = (PointerType) ptrType;
                if (pointerType.getPointToType() instanceof ArrayType) {
                    // This is a pointer to an array (local array variable)
                    indices.add(ConstantInt.ZERO);
                    indices.add(index);
                } else if (pointerType.getPointToType() instanceof IntegerType) {
                    // This is a pointer to int (array parameter)
                    indices.add(index);
                } else {
                    // Default case
                    indices.add(ConstantInt.ZERO);
                    indices.add(index);
                }
            } else {
                // Default case
                indices.add(ConstantInt.ZERO);
                indices.add(index);
            }
            
            GetElementPtrInst gep = new GetElementPtrInst(pointer, indices, nextTemp());
            currentBlock.addInstruction(gep);
            
            pointer = gep;
        }
        
        StoreInst store = new StoreInst(rvalue, pointer);
        currentBlock.addInstruction(store);
        
        return null;
    }

    @Override
    public Value visitExprStmt(ExprStmt exprStmt) {
        if (exprStmt.exp != null) {
            exprStmt.exp.accept(this);
        }
        return null;
    }

    @Override
    public Value visitIfStmt(If ifStmt) {
        BasicBlock thenBlock = new BasicBlock(nextBlock());
        BasicBlock elseBlock = ifStmt.elseStmt != null ? new BasicBlock(nextBlock()) : null;
        BasicBlock mergeBlock = new BasicBlock(nextBlock());

        // 设置上下文
        // 如果没有else, false直接跳转到mergeBlock
        this.trueBlock = thenBlock;
        this.falseBlock = elseBlock != null ? elseBlock : mergeBlock;

        // 访问Cond
        // Cond 内部 (LOr/LAnd/Rel/Eq) 会读取 trueBlock/falseBlock 并生成 br 指令
        Value val = ifStmt.condition.accept(this);
        // 处理可能的叶子节点返回值 (例如 if(1) 或 if(a))
        consumeConditionValue(val);

        // 恢复上下文
        this.trueBlock = null;
        this.falseBlock = null;

        // 生成then块
        currentFunction.addBasicBlock(thenBlock);
        currentBlock = thenBlock;
        ifStmt.thenStmt.accept(this);
        // 如果 then 块没有返回/break/continue，需要跳到 mergeBlock
        if (!hasTerminator(currentBlock)) {
            currentBlock.addInstruction(new BranchInst(mergeBlock));
        }
        
        // 生成 Else 块 (如果有)
        if (elseBlock != null) {
            currentFunction.addBasicBlock(elseBlock);
            currentBlock = elseBlock;
            ifStmt.elseStmt.accept(this);
            if (!hasTerminator(currentBlock)) {
                currentBlock.addInstruction(new BranchInst(mergeBlock));
            }
        }
        
        // 设置merge块
        currentFunction.addBasicBlock(mergeBlock);
        currentBlock = mergeBlock;
        
        return null;
    }

    @Override
    public Value visitFor(For forStmt) {
        // Init statement
        if (forStmt.initStmt != null) {
            forStmt.initStmt.accept(this);
        }
        
        BasicBlock condBlock = new BasicBlock(nextBlock());
        BasicBlock bodyBlock = new BasicBlock(nextBlock());
        BasicBlock updateBlock = new BasicBlock(nextBlock());
        BasicBlock exitBlock = new BasicBlock(nextBlock());
        
        // Jump to condition
        currentBlock.addInstruction(new BranchInst(condBlock));
        
        // Build condition block
        currentFunction.addBasicBlock(condBlock);
        currentBlock = condBlock;
        
        if (forStmt.condition != null) {
            // 设置上下文
            this.trueBlock = bodyBlock;
            this.falseBlock = exitBlock;

            Value val = forStmt.condition.accept(this);
            consumeConditionValue(val);

            // 恢复上下文
            this.trueBlock = null;
            this.falseBlock = null;
        } else {
            // 无条件 (for(;;))，直接跳转到 body
            currentBlock.addInstruction(new BranchInst(bodyBlock));
        }
        
        // Push loop context
        loopStack.push(new LoopContext(updateBlock, exitBlock));
        
        // Build body block
        currentFunction.addBasicBlock(bodyBlock);
        currentBlock = bodyBlock;
        forStmt.body.accept(this);
        if (!hasTerminator(currentBlock)) {
            currentBlock.addInstruction(new BranchInst(updateBlock));
        }
        
        // Build update block
        currentFunction.addBasicBlock(updateBlock);
        currentBlock = updateBlock;
        if (forStmt.updateStmt != null) {
            forStmt.updateStmt.accept(this);
        }
        currentBlock.addInstruction(new BranchInst(condBlock));
        
        // Pop loop context
        loopStack.pop();
        
        // Continue with exit block
        currentFunction.addBasicBlock(exitBlock);
        currentBlock = exitBlock;
        
        return null;
    }

    @Override
    public Value visitForstmt(Forstmt forstmt) {
        for (int i = 0; i < forstmt.lVals.size(); i++) {
            LVal lVal = forstmt.lVals.get(i);
            Exp exp = forstmt.exps.get(i);
            
            Value rvalue = exp.accept(this);
            
            String varName = lVal.ident.getContent();
            Value pointer = lookupVariable(varName);
            
            if (lVal.arrayIndex != null) {
                // Array element assignment
                Value index = lVal.arrayIndex.accept(this);
                
                // Check if pointer is array type or pointer type
                ValueType ptrType = pointer.getType();
                List<Value> indices = new ArrayList<>();
                
                if (ptrType instanceof PointerType) {
                    PointerType pointerType = (PointerType) ptrType;
                    if (pointerType.getPointToType() instanceof ArrayType) {
                        // This is a pointer to an array (local array variable)
                        indices.add(ConstantInt.ZERO);
                        indices.add(index);
                    } else if (pointerType.getPointToType() instanceof IntegerType) {
                        // This is a pointer to int (array parameter)
                        indices.add(index);
                    } else {
                        // Default case
                        indices.add(ConstantInt.ZERO);
                        indices.add(index);
                    }
                } else {
                    // Default case
                    indices.add(ConstantInt.ZERO);
                    indices.add(index);
                }
                
                GetElementPtrInst gep = new GetElementPtrInst(pointer, indices, nextTemp());
                currentBlock.addInstruction(gep);
                
                pointer = gep;
            }
            
            StoreInst store = new StoreInst(rvalue, pointer);
            currentBlock.addInstruction(store);
        }
        return null;
    }

    @Override
    public Value visitBreakStmt(Break breakStmt) {
        if (!loopStack.isEmpty()) {
            LoopContext loop = loopStack.peek();
            currentBlock.addInstruction(new BranchInst(loop.breakBlock));
        }
        return null;
    }

    @Override
    public Value visitContinueStmt(Continue continueStmt) {
        if (!loopStack.isEmpty()) {
            LoopContext loop = loopStack.peek();
            currentBlock.addInstruction(new BranchInst(loop.continueBlock));
        }
        return null;
    }

    @Override
    public Value visitReturnStmt(Return returnStmt) {
        if (returnStmt.returnExp != null) {
            Value retVal = returnStmt.returnExp.accept(this);
            currentBlock.addInstruction(new ReturnInst(retVal));
        } else {
            currentBlock.addInstruction(new ReturnInst());
        }
        return null;
    }

    @Override
    public Value visitPrintfStmt(Printf printfStmt) {
        String formatStr = printfStmt.formatString.getContent();
        // Remove quotes
        formatStr = formatStr.substring(1, formatStr.length() - 1);
        
        int argIndex = 0;
        for (int i = 0; i < formatStr.length(); i++) {
            char ch = formatStr.charAt(i);
            
            if (ch == '%' && i + 1 < formatStr.length() && formatStr.charAt(i + 1) == 'd') {
                // Integer placeholder
                if (argIndex < printfStmt.args.size()) {
                    Value arg = printfStmt.args.get(argIndex).accept(this);
                    
                    // Call putint
                    usedBuiltins.add("@putint");
                    List<ValueType> putintParams = new ArrayList<>();
                    putintParams.add(IntegerType.I32);
                    FunctionType putintType = new FunctionType(VoidType.VOID, putintParams);
                    Value putintFunc = new Value(putintType, "@putint");
                    
                    List<Value> args = new ArrayList<>();
                    args.add(arg);
                    CallInst call = new CallInst(putintFunc, args, "");
                    currentBlock.addInstruction(call);
                    
                    argIndex++;
                }
                i++; // Skip 'd'
            } else if (ch == '\\' && i + 1 < formatStr.length() && formatStr.charAt(i + 1) == 'n') {
                // Newline
                usedBuiltins.add("@putch");
                List<ValueType> putchParams = new ArrayList<>();
                putchParams.add(IntegerType.I32);
                FunctionType putchType = new FunctionType(VoidType.VOID, putchParams);
                Value putchFunc = new Value(putchType, "@putch");
                
                List<Value> args = new ArrayList<>();
                args.add(new ConstantInt(10)); // '\n' = 10
                CallInst call = new CallInst(putchFunc, args, "");
                currentBlock.addInstruction(call);
                
                i++; // Skip 'n'
            } else {
                // Regular character
                usedBuiltins.add("@putch");
                List<ValueType> putchParams = new ArrayList<>();
                putchParams.add(IntegerType.I32);
                FunctionType putchType = new FunctionType(VoidType.VOID, putchParams);
                Value putchFunc = new Value(putchType, "@putch");
                
                List<Value> args = new ArrayList<>();
                args.add(new ConstantInt((int) ch));
                CallInst call = new CallInst(putchFunc, args, "");
                currentBlock.addInstruction(call);
            }
        }
        
        return null;
    }

    // ========== Expr Visitors ==========
    
    @Override
    public Value visitExp(Exp expr) {
        return expr.addExp.accept(this);
    }

    @Override
    public Value visitConstExp(ConstExp expr) {
        return new ConstantInt(evaluateConstExp(expr));
    }

    @Override
    public Value visitCond(Cond expr) {
        return expr.lorExp.accept(this);
    }

    @Override
    public Value visitLOrExp(LOrExp expr) {
        // 保存当前的falseBlock
        BasicBlock finalFalseBlock = this.falseBlock;

        for (int i = 0; i < expr.landExps.size(); i++) {
            LAndExp landExp = expr.landExps.get(i);

            if (i == expr.landExps.size() - 1) {
                // 最后一项：
                // 如果真 -> 跳全局 trueBlock
                // 如果假 -> 跳全局 finalFalseBlock
                this.falseBlock = finalFalseBlock;
                Value val = landExp.accept(this);
                consumeConditionValue(val); // 如果 landExp 返回了数值（如 if(a||b) 中的 b），手动跳转
            } else {
                // 不是最后一项：
                // 如果真 -> 跳全局 trueBlock (短路)
                // 如果假 -> 跳下一个检查块
                BasicBlock nextCheckBlock = new BasicBlock(nextBlock());

                this.falseBlock = nextCheckBlock; // 修改上下文
                Value val = landExp.accept(this);
                consumeConditionValue(val); // 同样处理返回值

                // 切换到下一个块
                currentFunction.addBasicBlock(nextCheckBlock);
                currentBlock = nextCheckBlock;
            }
        }

        // 恢复上下文
        this.falseBlock = finalFalseBlock;
        return null; // 控制流指令不返回 Value
    }

    /**
     * 需要遵守短路求值的规则
     * 将 1 转化成 2
     * 1. if (cond1 && cond2)
     * 2. if (cond1)
     *        if (cond2)
     */
    @Override
    public Value visitLAndExp(LAndExp expr) {
        // 保存当前的 trueBlock
        BasicBlock finalTrueBlock = this.trueBlock;

        for (int i = 0; i < expr.eqExps.size(); i++) {
            EqExp eqExp = expr.eqExps.get(i);

            if (i == expr.eqExps.size() - 1) {
                // 最后一项：
                // 如果真 -> 跳全局 finalTrueBlock
                // 如果假 -> 跳全局 falseBlock
                this.trueBlock = finalTrueBlock;
                Value val = eqExp.accept(this);
                consumeConditionValue(val);
            } else {
                // 不是最后一项：
                // 如果真 -> 跳下一个检查块
                // 如果假 -> 跳全局 falseBlock (短路)
                BasicBlock nextCheckBlock = new BasicBlock(nextBlock());

                this.trueBlock = nextCheckBlock; // 修改上下文
                Value val = eqExp.accept(this);
                consumeConditionValue(val);

                // 切换到下一个块
                currentFunction.addBasicBlock(nextCheckBlock);
                currentBlock = nextCheckBlock;
            }
        }

        // 恢复上下文
        this.trueBlock = finalTrueBlock;
        return null;
    }

    @Override
    public Value visitEqExp(EqExp expr) {
        Value result = expr.relExps.get(0).accept(this);
        
        for (int i = 0; i < expr.operators.size(); i++) {
            Value right = expr.relExps.get(i + 1).accept(this);
            String op = expr.operators.get(i).getContent();
            
            IcmpInst.IcmpOp icmpOp = op.equals("==") ? IcmpInst.IcmpOp.EQ : IcmpInst.IcmpOp.NE;
            IcmpInst icmp = new IcmpInst(icmpOp, result, right, nextTemp());
            currentBlock.addInstruction(icmp);
            
            // Keep boolean as i1 for branching and logical ops
            result = icmp;
        }
        // 检查上下文，如果是条件判断，立即跳转！
        if (trueBlock != null && falseBlock != null) {
            currentBlock.addInstruction(new BranchInst(result, trueBlock, falseBlock));
            return null; // 已处理控制流，返回 null
        }

        // 如果不是条件上下文（理论上当前文法不存在这种情况，但为了健壮性保留）
        return new ZextInst(result, IntegerType.I32, nextTemp());
    }

    @Override
    public Value visitRelExp(RelExp expr) {
        Value result = expr.addExps.get(0).accept(this);
        
        for (int i = 0; i < expr.operators.size(); i++) {
            Value right = expr.addExps.get(i + 1).accept(this);
            String op = expr.operators.get(i).getContent();
            
            IcmpInst.IcmpOp icmpOp;
            switch (op) {
                case "<": icmpOp = IcmpInst.IcmpOp.SLT; break;
                case ">": icmpOp = IcmpInst.IcmpOp.SGT; break;
                case "<=": icmpOp = IcmpInst.IcmpOp.SLE; break;
                case ">=": icmpOp = IcmpInst.IcmpOp.SGE; break;
                default: icmpOp = IcmpInst.IcmpOp.EQ;
            }
            
            IcmpInst icmp = new IcmpInst(icmpOp, result, right, nextTemp());
            currentBlock.addInstruction(icmp);
            
            // Keep boolean as i1
            result = icmp;
        }

        // 关键点：因为 RelExp 也是 Cond 的一部分，计算完必须立刻跳转！
        if (trueBlock != null && falseBlock != null) {
            currentBlock.addInstruction(new BranchInst(result, trueBlock, falseBlock));
            return null; // 已处理控制流
        }

        // 理论上在这套文法里不会走到这里，除非你支持 int x = a < b;
        // 如果为了健壮性，可以返回 zext 后的 result
        return new ZextInst(result, IntegerType.I32, nextTemp());
    }

    @Override
    public Value visitAddExp(AddExp expr) {
        Value result = expr.mulExps.get(0).accept(this);
        
        for (int i = 0; i < expr.operators.size(); i++) {
            Value right = expr.mulExps.get(i + 1).accept(this);
            String op = expr.operators.get(i).getContent();
            
            BinaryInst.BinaryOp binaryOp = op.equals("+") ? BinaryInst.BinaryOp.ADD : BinaryInst.BinaryOp.SUB;
            BinaryInst binary = new BinaryInst(binaryOp, result, right, nextTemp());
            currentBlock.addInstruction(binary);
            
            result = binary;
        }
        
        return result;
    }

    @Override
    public Value visitMulExp(MulExp expr) {
        Value result = expr.unaryExps.get(0).accept(this);
        
        for (int i = 0; i < expr.operators.size(); i++) {
            Value right = expr.unaryExps.get(i + 1).accept(this);
            String op = expr.operators.get(i).getContent();
            
            BinaryInst.BinaryOp binaryOp;
            switch (op) {
                case "*": binaryOp = BinaryInst.BinaryOp.MUL; break;
                case "/": binaryOp = BinaryInst.BinaryOp.SDIV; break;
                case "%": binaryOp = BinaryInst.BinaryOp.SREM; break;
                default: binaryOp = BinaryInst.BinaryOp.MUL;
            }
            
            BinaryInst binary = new BinaryInst(binaryOp, result, right, nextTemp());
            currentBlock.addInstruction(binary);
            
            result = binary;
        }
        
        return result;
    }

    @Override
    public Value visitUnaryExpPrimary(UnaryExpPrimary expr) {
        return expr.primaryExp.accept(this);
    }

//    @Override
//    public Value visitUnaryExpFuncCall(UnaryExpFuncCall expr) {
//        String funcName = "@" + expr.funcName.getContent();
//
//        // Check if it's a builtin
//        if (funcName.equals("@getint") || funcName.equals("@putint") ||
//            funcName.equals("@putch") || funcName.equals("@putstr")) {
//            usedBuiltins.add(funcName);
//        }
//
//        // Prepare arguments
//        List<Value> args = new ArrayList<>();
//        if (expr.funcRParams != null) {
//            for (Exp param : expr.funcRParams.params) {
//                args.add(param.accept(this));
//            }
//        }
//
//        // Determine function type
//        ValueType returnType;
//        if (funcName.equals("@getint")) {
//            returnType = IntegerType.I32;
//        } else if (funcName.equals("@putint") || funcName.equals("@putch") || funcName.equals("@putstr")) {
//            returnType = VoidType.VOID;
//        } else {
//            // User-defined function - look it up from the function registry
//            Function func = functionRegistry.get(funcName);
//            if (func != null) {
//                returnType = func.getFunctionType().getReturnType();
//            } else {
//                // Function not yet defined - default to i32 for forward references
//                returnType = IntegerType.I32;
//            }
//        }
//
//        List<ValueType> paramTypes = new ArrayList<>();
//        for (Value arg : args) {
//            paramTypes.add(arg.getType());
//        }
//
//        FunctionType funcType = new FunctionType(returnType, paramTypes);
//        Value funcValue = new Value(funcType, funcName);
//
//        String resultName = returnType.isVoidType() ? "" : nextTemp();
//        CallInst call = new CallInst(funcValue, args, resultName);
//        currentBlock.addInstruction(call);
//
//        return call;
//    }

    @Override
    public Value visitUnaryExpFuncCall(UnaryExpFuncCall expr) {
        String funcName = "@" + expr.funcName.getContent();

        // Check if it's a builtin
        if (funcName.equals("@getint") || funcName.equals("@putint") ||
                funcName.equals("@putch") || funcName.equals("@putstr")) {
            usedBuiltins.add(funcName);
        }

        // Prepare arguments
        List<Value> args = new ArrayList<>();

        // Get function to check parameter types
        Function func = functionRegistry.get(funcName);
        List<ValueType> expectedParamTypes = null;
        if (func != null) {
            expectedParamTypes = func.getFunctionType().getParamTypes();
        }

        if (expr.funcRParams != null) {
            for (int i = 0; i < expr.funcRParams.params.size(); i++) {
                Exp param = expr.funcRParams.params.get(i);
                Value argValue;

                // Check if this parameter should be a pointer (array parameter)
                boolean expectsPointer = false;
                if (expectedParamTypes != null && i < expectedParamTypes.size()) {
                    expectsPointer = expectedParamTypes.get(i).isPointerType();
                }

                // Special handling for LVal to support array-to-pointer decay
                LVal lVal = extractLVal(param);
                if (lVal != null && expectsPointer) {
                    argValue = visitLValAsPointer(lVal);
                } else {
                    argValue = param.accept(this);
                }

                args.add(argValue);
            }
        }

        // Determine function type
        ValueType returnType;
        if (funcName.equals("@getint")) {
            returnType = IntegerType.I32;
        } else if (funcName.equals("@putint") || funcName.equals("@putch") || funcName.equals("@putstr")) {
            returnType = VoidType.VOID;
        } else {
            // User-defined function - look it up from the function registry
            if (func != null) {
                returnType = func.getFunctionType().getReturnType();
            } else {
                // Function not yet defined - default to i32 for forward references
                returnType = IntegerType.I32;
            }
        }

        Value callee;
        if (func != null) {
            callee = func;  // 真正的 Function 对象，里面类型是定义时那份
        } else {
            // builtin 或前向声明，暂时还没有对应 Function 对象，就保留你原来的写法
            List<ValueType> paramTypes = new ArrayList<>();
            for (Value arg : args) {
                paramTypes.add(arg.getType());
            }
            FunctionType funcType = new FunctionType(returnType, paramTypes);
            callee = new Value(funcType, funcName);
        }

        String resultName = returnType.isVoidType() ? "" : nextTemp();
        CallInst call = new CallInst(callee, args, resultName);
        currentBlock.addInstruction(call);

        return call;
    }

    // Helper method to get LVal as a pointer (for array-to-pointer decay)
    private Value visitLValAsPointer(LVal expr) {
        String varName = expr.ident.getContent();
        Value pointer = lookupVariable(varName);

        if (expr.arrayIndex != null) {
            // Array element access - return pointer to the element
            Value index = expr.arrayIndex.accept(this);

            ValueType ptrType = pointer.getType();
            List<Value> indices = new ArrayList<>();

            if (ptrType instanceof PointerType) {
                PointerType pointerType = (PointerType) ptrType;
                if (pointerType.getPointToType() instanceof ArrayType) {
                    // This is a pointer to an array (local array variable)
                    indices.add(ConstantInt.ZERO);
                    indices.add(index);
                } else if (pointerType.getPointToType() instanceof IntegerType) {
                    // This is a pointer to int (array parameter)
                    indices.add(index);
                } else {
                    indices.add(ConstantInt.ZERO);
                    indices.add(index);
                }
            } else {
                indices.add(ConstantInt.ZERO);
                indices.add(index);
            }

            GetElementPtrInst gep = new GetElementPtrInst(pointer, indices, nextTemp());
            currentBlock.addInstruction(gep);

            return gep;
        } else {
            // No array index - check if this is an array variable
            ValueType ptrType = pointer.getType();

            if (ptrType instanceof PointerType) {
                PointerType pointerType = (PointerType) ptrType;
                if (pointerType.getPointToType() instanceof ArrayType) {
                    // Array-to-pointer decay: get pointer to first element
                    List<Value> indices = new ArrayList<>();
                    indices.add(ConstantInt.ZERO);
                    indices.add(ConstantInt.ZERO);

                    GetElementPtrInst gep = new GetElementPtrInst(pointer, indices, nextTemp());
                    currentBlock.addInstruction(gep);

                    return gep;
                } else if (pointerType.getPointToType() instanceof IntegerType) {
                    // This is already a pointer (array parameter) - return directly
                    return pointer;
                }
            }

            // For non-array types, load the value
            LoadInst load = new LoadInst(pointer, nextTemp());
            currentBlock.addInstruction(load);
            return load;
        }
    }

    @Override
    public Value visitUnaryExpOp(UnaryExpOp expr) {
        Value operand = expr.unaryExp.accept(this);
        String op = expr.op.operator.getContent();
        
        if (op.equals("+")) {
            return operand;
        } else if (op.equals("-")) {
            BinaryInst neg = new BinaryInst(BinaryInst.BinaryOp.SUB, ConstantInt.ZERO, operand, nextTemp());
            currentBlock.addInstruction(neg);
            return neg;
        } else if (op.equals("!")) {
            // Convert to bool and negate
            Value boolVal = convertToBool(operand);
            IcmpInst cmp = new IcmpInst(IcmpInst.IcmpOp.EQ, boolVal, ConstantInt.FALSE, nextTemp());
            currentBlock.addInstruction(cmp);
            
            // Extend back to i32
            ZextInst zext = new ZextInst(cmp, IntegerType.I32, nextTemp());
            currentBlock.addInstruction(zext);
            
            return zext;
        }
        
        return operand;
    }

    @Override
    public Value visitUnaryOp(UnaryOp expr) {
        // Should not be called directly
        return null;
    }

    @Override
    public Value visitPrimaryExpParen(PrimaryExpParen expr) {
        return expr.exp.accept(this);
    }

    @Override
    public Value visitPrimaryExpLVal(PrimaryExpLVal expr) {
        return expr.lVal.accept(this);
    }

    @Override
    public Value visitPrimaryExpNumber(PrimaryExpNumber expr) {
        return expr.number.accept(this);
    }

    @Override
    public Value visitLVal(LVal expr) {
        String varName = expr.ident.getContent();
        Value pointer = lookupVariable(varName);
        
        if (expr.arrayIndex != null) {
            // Array element access
            Value index = expr.arrayIndex.accept(this);
            
            // Check if pointer is array type or pointer type
            ValueType ptrType = pointer.getType();
            List<Value> indices = new ArrayList<>();
            
            if (ptrType instanceof PointerType) {
                PointerType pointerType = (PointerType) ptrType;
                if (pointerType.getPointToType() instanceof ArrayType) {
                    // This is a pointer to an array (local array variable)
                    indices.add(ConstantInt.ZERO);
                    indices.add(index);
                } else if (pointerType.getPointToType() instanceof IntegerType) {
                    // This is a pointer to int (array parameter)
                    indices.add(index);
                } else {
                    // Default case
                    indices.add(ConstantInt.ZERO);
                    indices.add(index);
                }
            } else {
                // Default case
                indices.add(ConstantInt.ZERO);
                indices.add(index);
            }
            
            GetElementPtrInst gep = new GetElementPtrInst(pointer, indices, nextTemp());
            currentBlock.addInstruction(gep);
            
            pointer = gep;
        }
        
        // Load the value
        LoadInst load = new LoadInst(pointer, nextTemp());
        currentBlock.addInstruction(load);
        
        return load;
    }

    @Override
    public Value visitNumber(Expr.Number expr) {
        int value = expr.value.getValue();
        return new ConstantInt(value);
    }

    @Override
    public Value visitFuncRParams(FuncRParams expr) {
        // Should not be called directly
        return null;
    }

    @Override
    public Value visitConstInitVal(ConstInitVal expr) {
        // Should not be called directly
        return null;
    }

    @Override
    public Value visitInitVal(InitVal expr) {
        // Should not be called directly
        return null;
    }

    // ========== Helper Methods ==========
    
    // Extract LVal from expression hierarchy (for array-to-pointer decay detection)
    private LVal extractLVal(Exp exp) {
        if (exp == null || exp.addExp == null) {
            return null;
        }
        return extractLVal(exp.addExp);
    }
    
    private LVal extractLVal(AddExp exp) {
        if (exp == null || exp.mulExps == null || exp.mulExps.isEmpty()) {
            return null;
        }
        // If there are operators, this is a complex expression, not a simple LVal
        if (!exp.operators.isEmpty()) {
            return null;
        }
        return extractLVal(exp.mulExps.get(0));
    }
    
    private LVal extractLVal(MulExp exp) {
        if (exp == null || exp.unaryExps == null || exp.unaryExps.isEmpty()) {
            return null;
        }
        // If there are operators, this is a complex expression, not a simple LVal
        if (!exp.operators.isEmpty()) {
            return null;
        }
        return extractLVal(exp.unaryExps.get(0));
    }
    
    private LVal extractLVal(UnaryExp exp) {
        if (exp instanceof UnaryExpPrimary) {
            return extractLVal(((UnaryExpPrimary) exp).primaryExp);
        }
        return null;
    }
    
    private LVal extractLVal(PrimaryExp exp) {
        if (exp instanceof PrimaryExpLVal) {
            return ((PrimaryExpLVal) exp).lVal;
        }
        return null;
    }
    
    // Look up variable in symbol table (checks local first, then global)
    private Value lookupVariable(String name) {
        Value value = symbolTable.get(name);
        if (value == null) {
            value = globalSymbolTable.get(name);
        }
        return value;
    }
    
    private int evaluateConstExp(ConstExp expr) {
        return evaluateConstExp(expr.addExp);
    }
    
    private int evaluateConstExp(AddExp expr) {
        int result = evaluateConstExp(expr.mulExps.get(0));
        
        for (int i = 0; i < expr.operators.size(); i++) {
            int right = evaluateConstExp(expr.mulExps.get(i + 1));
            String op = expr.operators.get(i).getContent();
            
            if (op.equals("+")) {
                result += right;
            } else {
                result -= right;
            }
        }
        
        return result;
    }
    
    private int evaluateConstExp(MulExp expr) {
        int result = evaluateConstExp(expr.unaryExps.get(0));
        
        for (int i = 0; i < expr.operators.size(); i++) {
            int right = evaluateConstExp(expr.unaryExps.get(i + 1));
            String op = expr.operators.get(i).getContent();
            
            switch (op) {
                case "*": result *= right; break;
                case "/": result /= right; break;
                case "%": result %= right; break;
            }
        }
        
        return result;
    }
    
    private int evaluateConstExp(UnaryExp expr) {
        if (expr instanceof UnaryExpPrimary) {
            return evaluateConstExp(((UnaryExpPrimary) expr).primaryExp);
        } else if (expr instanceof UnaryExpOp) {
            UnaryExpOp opExpr = (UnaryExpOp) expr;
            int operand = evaluateConstExp(opExpr.unaryExp);
            String op = opExpr.op.operator.getContent();
            
            if (op.equals("-")) {
                return -operand;
            } else if (op.equals("!")) {
                return operand == 0 ? 1 : 0;
            }
            return operand;
        }
        return 0;
    }
    
    private int evaluateConstExp(PrimaryExp expr) {
        if (expr instanceof PrimaryExpNumber) {
            return ((PrimaryExpNumber) expr).number.value.getValue();
        } else if (expr instanceof PrimaryExpParen) {
            return evaluateConstExp(((PrimaryExpParen) expr).exp.addExp);
        } else if (expr instanceof PrimaryExpLVal) {
            // Handle LVal case - lookup constant value from symbol table
            LVal lVal = ((PrimaryExpLVal) expr).lVal;
            String varName = lVal.ident.getContent();

            // Look up in global symbol table (constants should be global)
            Value value = globalSymbolTable.get(varName);
            if (value instanceof GlobalValue) {
                GlobalValue globalValue = (GlobalValue) value;
                Value initializer = globalValue.getInitializer();
                if (initializer instanceof ConstantInt) {
                    return ((ConstantInt) initializer).getValue();
                }
            }

            // If not found in global table, try local symbol table
            value = symbolTable.get(varName);
            if (value instanceof GlobalValue) {
                GlobalValue globalValue = (GlobalValue) value;
                Value initializer = globalValue.getInitializer();
                if (initializer instanceof ConstantInt) {
                    return ((ConstantInt) initializer).getValue();
                }
            }
        }
        return 0;
    }
    
    private Value convertToBool(Value value) {
        if (value.getType() instanceof IntegerType) {
            IntegerType intType = (IntegerType) value.getType();
            if (intType.getBits() == 1) {
                return value;
            }
        }
        
        // Compare with zero
        IcmpInst cmp = new IcmpInst(IcmpInst.IcmpOp.NE, value, ConstantInt.ZERO, nextTemp());
        currentBlock.addInstruction(cmp);
        return cmp;
    }

    /**
     * 辅助方法：处理条件的“叶子”情况。
     * 如果子节点（如 AddExp）返回了一个具体的数值 (i32)，
     * 我们需要在这里将其转化为跳转指令 (icmp ne 0 -> br)。
     */
    private void consumeConditionValue(Value val) {
        if (val != null && trueBlock != null && falseBlock != null) {
            // 将 i32 转换为 i1 (val != 0)
            Value cond;
            if (val.getType() instanceof IntegerType && ((IntegerType) val.getType()).getBits() == 1) {
                cond = val;
            } else {
                cond = new IcmpInst(IcmpInst.IcmpOp.NE, val, ConstantInt.ZERO, nextTemp());
                currentBlock.addInstruction((Instruction) cond);
            }
            // 生成跳转
            currentBlock.addInstruction(new BranchInst(cond, trueBlock, falseBlock));
        }
    }
}
