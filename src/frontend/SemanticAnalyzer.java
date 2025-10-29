package frontend;

import error.Error;
import error.ErrorRecorder;
import error.ErrorType;
import frontend.ast.BlockItem;
import frontend.ast.CompUnit;
import frontend.ast.Decl;
import frontend.ast.Decl.ConstDecl;
import frontend.ast.Decl.ConstDef;
import frontend.ast.Decl.FuncDef;
import frontend.ast.Decl.FuncFParam;
import frontend.ast.Decl.FuncFParams;
import frontend.ast.Decl.MainFuncDef;
import frontend.ast.Decl.VarDecl;
import frontend.ast.Decl.VarDef;
import frontend.ast.Expr;
import frontend.ast.Expr.AddExp;
import frontend.ast.Expr.Cond;
import frontend.ast.Expr.ConstExp;
import frontend.ast.Expr.ConstInitVal;
import frontend.ast.Expr.EqExp;
import frontend.ast.Expr.Exp;
import frontend.ast.Expr.FuncRParams;
import frontend.ast.Expr.InitVal;
import frontend.ast.Expr.LAndExp;
import frontend.ast.Expr.LOrExp;
import frontend.ast.Expr.LVal;
import frontend.ast.Expr.MulExp;
import frontend.ast.Expr.Number;
import frontend.ast.Expr.PrimaryExpLVal;
import frontend.ast.Expr.PrimaryExpNumber;
import frontend.ast.Expr.PrimaryExpParen;
import frontend.ast.Expr.RelExp;
import frontend.ast.Expr.UnaryExpFuncCall;
import frontend.ast.Expr.UnaryExpOp;
import frontend.ast.Expr.UnaryExpPrimary;
import frontend.ast.Expr.UnaryOp;
import frontend.ast.Stmt;
import frontend.ast.Stmt.Assignment;
import frontend.ast.Stmt.Block;
import frontend.ast.Stmt.Break;
import frontend.ast.Stmt.Continue;
import frontend.ast.Stmt.ExprStmt;
import frontend.ast.Stmt.For;
import frontend.ast.Stmt.Forstmt;
import frontend.ast.Stmt.If;
import frontend.ast.Stmt.Printf;
import frontend.ast.Stmt.Return;
import frontend.symbol.Symbol;
import frontend.symbol.SymbolTableStack;
import frontend.symbol.SymbolType;

import java.util.ArrayList;
import java.util.List;

public class SemanticAnalyzer implements Decl.Visitor<Void>,
        Expr.Visitor<SymbolType>, Stmt.Visitor<Void> {

    private final SymbolTableStack symbolTableStack = new SymbolTableStack();
    private SymbolType currentFuncReturnType = null; // Track current function return type
    private int loopDepth = 0; // Track if we are in a loop

    // CompUnit -> {Decl} {FuncDef} MainFuncDef
    public void analyze(CompUnit compUnit) {
        // Enter global scope
        symbolTableStack.enterScope();

        // Add built-in functions
        symbolTableStack.defineBuiltIn("getint", SymbolType.INT_FUNCTION, new ArrayList<>());

        for (Decl decl: compUnit.decls) {
            decl.accept(this);
        }

        for (Decl.FuncDef funcDef: compUnit.funcDefs) {
            funcDef.accept(this);
        }
        compUnit.mainFuncDef.accept(this);

        // Exit global scope
        symbolTableStack.exitScope();
    }

    public List<Symbol> getAllSymbols() {
        return symbolTableStack.getAllSymbols();
    }

    // ConstDecl → 'const' BType ConstDef { ',' ConstDef } ';'
    @Override
    public Void visitConstDecl(ConstDecl constDecl) {
        for (Decl.ConstDef constDef: constDecl.constDefs) {
            constDef.accept(this);
        }
        return null;
    }

    @Override
    public Void visitConstDef(ConstDef constDef) {
        String name = constDef.identifier.getContent();
        int line = constDef.identifier.getLineNumber();
        SymbolType type = constDef.arraySize != null ? SymbolType.CONST_INT_ARRAY : SymbolType.CONST_INT;
        // 向符号表中添加常量定义
        symbolTableStack.define(name, type, null, line);

        // Analyze ConstInitVal
        if (constDef.constInitVal != null) {
            constDef.constInitVal.accept(this);
        }
        return null;
    }

    @Override
    public Void visitVarDecl(VarDecl varDecl) {
        for (Decl.VarDef varDef: varDecl.varDefs) {
            String name = varDef.identifier.getContent();
            int line = varDef.identifier.getLineNumber();
            SymbolType type;

            if (varDecl.isStatic) {
                type = varDef.arraySize != null ? SymbolType.STATIC_INT_ARRAY : SymbolType.STATIC_INT;
            } else {
                type = varDef.arraySize != null ? SymbolType.INT_ARRAY : SymbolType.INT;
            }

            symbolTableStack.define(name, type, null, line);
            // Analyze InitVal if present
            if (varDef.initVal != null) {
                varDef.initVal.accept(this);
            }
        }
        return null;
    }

    @Override
    public Void visitVarDef(VarDef varDef) {
        return null;
    }

    @Override
    public Void visitFuncDef(FuncDef funcDef) {
        String funcName = funcDef.identifier.getContent();
        int line = funcDef.identifier.getLineNumber();

        SymbolType funcType;
        if (funcDef.funcType.getType() == TokenType.VOID) {
            funcType = SymbolType.VOID_FUNCTION;
            currentFuncReturnType = SymbolType.VOID_FUNCTION;
        } else {
            funcType = SymbolType.INT_FUNCTION;
            currentFuncReturnType = SymbolType.INT_FUNCTION;
        }

        // 第一次：收集参数信息用于函数签名（在外层作用域可见）
        ArrayList<SymbolType> params = new ArrayList<>();
        if (funcDef.funcFParams != null) {
            for (Decl.FuncFParam param : funcDef.funcFParams.funcFParams) {
                SymbolType paramType = param.isArray ? SymbolType.INT_ARRAY : SymbolType.INT;
                params.add(paramType);
            }
        }

        symbolTableStack.define(funcName, funcType, params, line);
        // Enter function scope
        symbolTableStack.enterScope();

        // 第二次：将参数作为局部变量加入函数作用域（函数体内可见）
        if (funcDef.funcFParams != null) {
            funcDef.funcFParams.accept(this);
        }

        if (funcDef.funcBody != null) {
            visitFunctionBlock(funcDef.funcBody);
        }

        if (funcType == SymbolType.INT_FUNCTION && !hasReturnStatement(funcDef.funcBody)) {
            int lastLine = getLastLineNumber(funcDef.funcBody);
            ErrorRecorder.addError(new Error(ErrorType.MISS_RETURN, lastLine));
        }

        symbolTableStack.exitScope();
        currentFuncReturnType = null; // Reset after exiting function

        return null;
    }

    // Special handler for function body block - don't create new scope
    private void visitFunctionBlock(Stmt.Block block) {
        for (BlockItem item: block.items) {
            if (item.isDecl()) {
                item.getDecl().accept(this);
            } else if (item.isStmt()) {
                item.getStmt().accept(this);
            }
        }
    }

    @Override
    public Void visitFuncFParams(FuncFParams funcFParams) {
        for (Decl.FuncFParam param : funcFParams.funcFParams) {
            param.accept(this);
        }
        return null;
    }

    @Override
    public Void visitFuncFParam(FuncFParam funcFParam) {
        String name = funcFParam.identifier.getContent();
        int line = funcFParam.identifier.getLineNumber();
        SymbolType type = funcFParam.isArray ? SymbolType.INT_ARRAY : SymbolType.INT;
        symbolTableStack.define(name, type, null, line);
        return null;
    }

    @Override
    public Void visitMainFuncDef(MainFuncDef mainFuncDef) {
        currentFuncReturnType = SymbolType.INT_FUNCTION;

        // Enter main function scope
        symbolTableStack.enterScope();
        if (mainFuncDef.funcBody != null) {
            visitFunctionBlock(mainFuncDef.funcBody);
        }

        if (!hasReturnStatement(mainFuncDef.funcBody)) {
            int lastLine = getLastLineNumber(mainFuncDef.funcBody);
            ErrorRecorder.addError(new Error(ErrorType.MISS_RETURN, lastLine));
        }

        // Exit main function scope
        symbolTableStack.exitScope();
        currentFuncReturnType = null;
        return null;
    }

    private boolean hasReturnStatement(Block block) {
        if (block == null || block.items == null || block.items.isEmpty()) {
            return false;
        }

        // 找到语句块中的最后一个stmt，检查是否是return语句
        BlockItem lastItem = block.items.get(block.items.size() - 1);
        if (lastItem.isStmt()) {
            Stmt stmt = lastItem.getStmt();
            return stmt instanceof Stmt.Return;
        }
        return false;
    }

    private int getLastLineNumber(Block block) {
        if (block != null && block.rightBrace != null) {
            return block.rightBrace.getLineNumber();
        }
        return -1; // Default line number if not found
    }

    @Override
    public Void visitBlock(Block block) {
        // Enter new scope for block
        symbolTableStack.enterScope();

        for (BlockItem item: block.items) {
            if (item.isDecl()) {
                item.getDecl().accept(this);
            } else if (item.isStmt()) {
                item.getStmt().accept(this);
            }
        }

        // Exit block scope
        symbolTableStack.exitScope();
        return null;
    }

    @Override
    public Void visitAssignment(Assignment assignment) {
        String name = assignment.lVal.ident.getContent();
        int line = assignment.lVal.ident.getLineNumber();
        Symbol symbol = symbolTableStack.resolve(name);

        if (symbol == null) {
            // Name undefined error will be caught by SymbolTableStack?
            ErrorRecorder.addError(new Error(ErrorType.NAME_UNDEFINE, line));
        } else if (symbol.getType() == SymbolType.CONST_INT || symbol.getType() == SymbolType.CONST_INT_ARRAY) {
            ErrorRecorder.addError(new Error(ErrorType.CHANGE_CONST, line));
        }

        if (assignment.exp != null) {
            assignment.exp.accept(this);
        }
        return null;
    }

    @Override
    public Void visitExprStmt(ExprStmt exprStmt) {
        if (exprStmt.exp != null) {
            exprStmt.exp.accept(this);
        }
        return null;
    }

    @Override
    public Void visitIfStmt(If ifStmt) {
        if (ifStmt.condition != null) {
            ifStmt.condition.accept(this);
        }
        if (ifStmt.thenStmt != null) {
            ifStmt.thenStmt.accept(this);
        }
        if (ifStmt.elseStmt != null) {
            ifStmt.elseStmt.accept(this);
        }
        return null;
    }

    @Override
    public Void visitFor(For forStmt) {
        loopDepth++;

        if (forStmt.initStmt != null) {
            forStmt.initStmt.accept(this);
        }
        if (forStmt.condition != null) {
            forStmt.condition.accept(this);
        }
        if (forStmt.updateStmt != null) {
            forStmt.updateStmt.accept(this);
        }
        if (forStmt.body != null) {
            forStmt.body.accept(this);
        }

        loopDepth--;
        return null;
    }

    @Override
    public Void visitForstmt(Forstmt forstmt) {
        for (int i = 0; i < forstmt.lVals.size(); i++) {
            LVal lVal = forstmt.lVals.get(i);
            String name = lVal.ident.getContent();
            int line = lVal.ident.getLineNumber();
            Symbol symbol = symbolTableStack.resolve(name);

            if (symbol != null && (symbol.getType() == SymbolType.CONST_INT ||
                    symbol.getType() == SymbolType.CONST_INT_ARRAY)) {
                // Trying to change const (error h)
                ErrorRecorder.addError(new Error(ErrorType.CHANGE_CONST, line));
            }

            if (forstmt.exps.get(i) != null) {
                forstmt.exps.get(i).accept(this);
            }
        }
        return null;
    }

    @Override
    public Void visitBreakStmt(Break breakStmt) {
        if (loopDepth == 0) {
            int line = breakStmt.breakToken.getLineNumber();
            ErrorRecorder.addError(new Error(ErrorType.BREAK_CONTINUE_OUTSIDE_LOOP, line));
        }
        return null;
    }

    @Override
    public Void visitContinueStmt(Continue continueStmt) {
        if (loopDepth == 0) {
            int line = continueStmt.continueToken.getLineNumber();
            ErrorRecorder.addError(new Error(ErrorType.BREAK_CONTINUE_OUTSIDE_LOOP, line));
        }
        return null;
    }

    @Override
    public Void visitReturnStmt(Return returnStmt) {
        int line = returnStmt.returnToken.getLineNumber();
        // Check return type matches function (error f)
        if (currentFuncReturnType == SymbolType.VOID_FUNCTION && returnStmt.returnExp != null) {
            // void function returning a value (error f)
            ErrorRecorder.addError(new Error(ErrorType.RETURN_TYPE_MISMATCH, line));
        }

        if (returnStmt.returnExp != null) {
            returnStmt.returnExp.accept(this);
        }
        return null;
    }

    @Override
    public Void visitPrintfStmt(Printf printfStmt) {
        String formatStr = printfStmt.formatString.getContent();
        int formatCount = countFormatSpecifiers(formatStr);
        int argCount = printfStmt.args != null ? printfStmt.args.size() : 0;

        if (formatCount != argCount) {
            int line = printfStmt.formatString.getLineNumber();
            ErrorRecorder.addError(new Error(ErrorType.PRINTF_ARG_MISMATCH, line));
        }

        if (printfStmt.args != null) {
            for (Expr.Exp arg : printfStmt.args) {
                arg.accept(this);
            }
        }
        return null;
    }

    private int countFormatSpecifiers(String formatStr) {
        int count = 0;
        for (int i = 0; i < formatStr.length() - 1; i++) {
            if (formatStr.charAt(i) == '%' && formatStr.charAt(i + 1) == 'd') {
                count++;
            }
        }
        return count;
    }

    // Expression Visitors
    @Override
    public SymbolType visitExp(Exp expr) {
        return expr.addExp.accept(this);
    }

    @Override
    public SymbolType visitConstExp(ConstExp expr) {
        return expr.addExp.accept(this);
    }

    @Override
    public SymbolType visitCond(Cond expr) {
        return expr.lorExp.accept(this);
    }

    @Override
    public SymbolType visitLOrExp(LOrExp expr) {
        for (LAndExp landExp : expr.landExps) {
            landExp.accept(this);
        }
        return SymbolType.INT;
    }

    @Override
    public SymbolType visitLAndExp(LAndExp expr) {
        for (EqExp eqExp : expr.eqExps) {
            eqExp.accept(this);
        }
        return SymbolType.INT;
    }

    @Override
    public SymbolType visitEqExp(EqExp expr) {
        for (RelExp relExp : expr.relExps) {
            relExp.accept(this);
        }
        return SymbolType.INT;
    }

    @Override
    public SymbolType visitRelExp(RelExp expr) {
        for (AddExp addExp : expr.addExps) {
            addExp.accept(this);
        }
        return SymbolType.INT;
    }

    @Override
    public SymbolType visitAddExp(AddExp expr) {
        // 如果只有一个 MulExp 且没有运算符，保留其类型
        if (expr.mulExps.size() == 1 &&
                (expr.operators == null || expr.operators.isEmpty())) {
            return expr.mulExps.get(0).accept(this);
        }
        for (MulExp mulExp : expr.mulExps) {
            mulExp.accept(this);
        }
        return SymbolType.INT;
    }

    @Override
    public SymbolType visitMulExp(MulExp expr) {
        // 如果只有一个 UnaryExp 且没有运算符，保留其类型
        if (expr.unaryExps.size() == 1 &&
                (expr.operators == null || expr.operators.isEmpty())) {
            return expr.unaryExps.get(0).accept(this);
        }

        for (Expr.UnaryExp unaryExp : expr.unaryExps) {
            unaryExp.accept(this);
        }
        return SymbolType.INT;
    }

    @Override
    public SymbolType visitUnaryExpPrimary(UnaryExpPrimary expr) {
        return expr.primaryExp.accept(this);
    }

    @Override
    public SymbolType visitUnaryExpFuncCall(UnaryExpFuncCall expr) {
        String funcName = expr.funcName.getContent();
        int line = expr.funcName.getLineNumber();

        Symbol symbol = symbolTableStack.resolve(funcName);
        if (symbol == null) {
            // Function undefined
            ErrorRecorder.addError(new Error(ErrorType.NAME_UNDEFINE, line));
            return SymbolType.UNDEFINED;
        }

        // Check parameter count and types
        ArrayList<SymbolType> expectedParams = symbol.getParams();
        int expectedCount = expectedParams != null ? expectedParams.size() : 0;
        int actualCount = expr.funcRParams != null && expr.funcRParams.params != null ?
                expr.funcRParams.params.size() : 0;
        if (expectedCount != actualCount) {
            // 参数个数不匹配，d型错误
            ErrorRecorder.addError(new Error(ErrorType.FUNC_PARAM_NUM_MISMATCH, line));
        } else if (expr.funcRParams != null && expr.funcRParams.params != null) {
            // Check parameter types
            for (int i = 0; i < expectedCount; i++) {
                SymbolType expectedType = expectedParams.get(i);
                Exp actualArg = expr.funcRParams.params.get(i);

                SymbolType actualType = actualArg.accept(this);

                boolean expectedIsArray = (expectedType == SymbolType.INT_ARRAY
                                        || expectedType == SymbolType.CONST_INT_ARRAY
                                        || expectedType == SymbolType.STATIC_INT_ARRAY);
                boolean actualIsArray = (actualType == SymbolType.INT_ARRAY
                                      || actualType == SymbolType.CONST_INT_ARRAY
                                      || actualType == SymbolType.STATIC_INT_ARRAY);
                if (expectedIsArray != actualIsArray) {
                    // 参数类型不匹配，e型错误
                    ErrorRecorder.addError(new Error(ErrorType.FUNC_PARAM_TYPE_MISMATCH, line));
                    break;
                }
            }
        }


        return symbol.getType();
    }

    @Override
    public SymbolType visitUnaryExpOp(UnaryExpOp expr) {
        return expr.unaryExp.accept(this);
    }

    @Override
    public SymbolType visitUnaryOp(UnaryOp expr) {
        return SymbolType.INT;
    }

    @Override
    public SymbolType visitPrimaryExpParen(PrimaryExpParen expr) {
        return expr.exp.accept(this);
    }

    @Override
    public SymbolType visitPrimaryExpLVal(PrimaryExpLVal expr) {
        return expr.lVal.accept(this);
    }

    @Override
    public SymbolType visitPrimaryExpNumber(PrimaryExpNumber expr) {
        return SymbolType.INT;
    }

    @Override
    public SymbolType visitLVal(LVal expr) {
        String name = expr.ident.getContent();
        int line = expr.ident.getLineNumber();
        Symbol symbol = symbolTableStack.resolve(name);

        if (symbol == null) {
            ErrorRecorder.addError(new Error(ErrorType.NAME_UNDEFINE, line));
            return SymbolType.UNDEFINED;
        }

        if (expr.arrayIndex != null) {
            // Accessing array element - evaluate the index
            expr.arrayIndex.accept(this);

            // If we're indexing an array, the result is a scalar int
            SymbolType symbolType = symbol.getType();
            if (symbolType == SymbolType.INT_ARRAY ||
                    symbolType == SymbolType.CONST_INT_ARRAY ||
                    symbolType == SymbolType.STATIC_INT_ARRAY) {
                // Array element access returns INT
                if (symbolType == SymbolType.CONST_INT_ARRAY) {
                    return SymbolType.CONST_INT;
                } else if (symbolType == SymbolType.STATIC_INT_ARRAY) {
                    return SymbolType.STATIC_INT;
                } else {
                    return SymbolType.INT;
                }
            }
        }

        return symbol.getType();
    }

    @Override
    public SymbolType visitNumber(Number expr) {
        return SymbolType.INT;
    }

    @Override
    public SymbolType visitFuncRParams(FuncRParams expr) {
        for (Expr.Exp param : expr.params) {
            param.accept(this);
        }
        return SymbolType.INT;
    }

    public SymbolType visitConstInitVal(Expr.ConstInitVal expr) {
        if (expr.singleValue != null) {
            return expr.singleValue.accept(this);
        }
        if (expr.arrayValues != null) {
            for (Expr.ConstExp val : expr.arrayValues) {
                val.accept(this);
            }
        }
        return SymbolType.INT;
    }

    @Override
    public SymbolType visitInitVal(Expr.InitVal expr) {
        if (expr.singleValue != null) {
            return expr.singleValue.accept(this);
        }
        if (expr.arrayValues != null) {
            for (Expr.Exp val : expr.arrayValues) {
                val.accept(this);
            }
        }
        return SymbolType.INT;
    }
}
