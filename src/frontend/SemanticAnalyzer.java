package frontend;

import error.Error;
import error.ErrorRecorder;
import error.ErrorType;
import frontend.ast.*;
import frontend.symbol.Symbol;
import frontend.symbol.SymbolTableStack;
import frontend.symbol.SymbolType;

import java.util.ArrayList;
import java.util.List;

public class SemanticAnalyzer implements Decl.Visitor<Void>, Stmt.Visitor<Void>, Expr.Visitor<SymbolType> {

    private final SymbolTableStack symbolTableStack = new SymbolTableStack();
    private SymbolType currentFuncReturnType = null; // Track current function return type
    private int loopDepth = 0; // Track if we're inside a loop

    public void analyze(CompUnit compUnit) {
        // Enter global scope
        symbolTableStack.enterScope();
        
        // Add built-in functions (not in output)
        symbolTableStack.defineBuiltin("getint", SymbolType.INT_FUNCTION, new ArrayList<>());
        symbolTableStack.defineBuiltin("getchar", SymbolType.INT_FUNCTION, new ArrayList<>());
        
        // Analyze global declarations
        for (Decl decl : compUnit.decls) {
            decl.accept(this);
        }
        
        // Analyze function definitions
        for (Decl.FuncDef funcDef : compUnit.funcDefs) {
            funcDef.accept(this);
        }
        
        // Analyze main function
        if (compUnit.mainFuncDef != null) {
            compUnit.mainFuncDef.accept(this);
        }
        
        // Exit global scope
        symbolTableStack.exitScope();
    }
    
    public List<Symbol> getAllSymbols() {
        return symbolTableStack.getAllSymbols();
    }

    @Override
    public Void visitConstDecl(Decl.ConstDecl constDecl) {
        for (Decl.ConstDef constDef : constDecl.constDefs) {
            constDef.accept(this);
        }
        return null;
    }

    @Override
    public Void visitConstDef(Decl.ConstDef constDef) {
        String name = constDef.identifier.getContent();
        int line = constDef.identifier.getLineNumber();
        SymbolType type = constDef.arraySize != null ? SymbolType.CONST_INT_ARRAY : SymbolType.CONST_INT;
        symbolTableStack.define(name, type, null, line);
        
        // Analyze the initial value
        if (constDef.constInitVal != null) {
            constDef.constInitVal.accept(this);
        }
        return null;
    }

    @Override
    public Void visitVarDecl(Decl.VarDecl varDecl) {
        for (Decl.VarDef varDef : varDecl.varDefs) {
            String name = varDef.identifier.getContent();
            int line = varDef.identifier.getLineNumber();
            SymbolType type;
            
            if (varDecl.isStatic) {
                type = varDef.arraySize != null ? SymbolType.STATIC_INT_ARRAY : SymbolType.STATIC_INT;
            } else {
                type = varDef.arraySize != null ? SymbolType.INT_ARRAY : SymbolType.INT;
            }
            
            symbolTableStack.define(name, type, null, line);
            
            // Analyze initial value if present
            if (varDef.initVal != null) {
                varDef.initVal.accept(this);
            }
        }
        return null;
    }

    @Override
    public Void visitVarDef(Decl.VarDef varDef) {
        // Handled in visitVarDecl
        return null;
    }

    @Override
    public Void visitFuncDef(Decl.FuncDef funcDef) {
        String funcName = funcDef.identifier.getContent();
        int line = funcDef.identifier.getLineNumber();
        
        // Determine function type
        SymbolType funcType;
        if (funcDef.funcType.getType() == TokenType.VOID) {
            funcType = SymbolType.VOID_FUNCTION;
            currentFuncReturnType = SymbolType.VOID_FUNCTION;
        } else {
            funcType = SymbolType.INT_FUNCTION;
            currentFuncReturnType = SymbolType.INT_FUNCTION;
        }
        
        // Collect parameters
        ArrayList<Symbol> params = new ArrayList<>();
        if (funcDef.funcFParams != null) {
            for (Decl.FuncFParam param : funcDef.funcFParams.funcFParams) {
                SymbolType paramType = param.isArray ? SymbolType.INT_ARRAY : SymbolType.INT;
                params.add(new Symbol(param.identifier.getContent(), paramType, 0, null));
            }
        }
        
        // Define function in current scope
        symbolTableStack.define(funcName, funcType, params, line);
        
        // Enter function scope
        symbolTableStack.enterScope();
        
        // Add parameters to function scope
        if (funcDef.funcFParams != null) {
            funcDef.funcFParams.accept(this);
        }
        
        // Analyze function body - but don't let the block create a new scope
        if (funcDef.funcBody != null) {
            visitFunctionBodyBlock(funcDef.funcBody);
        }
        
        // Check for missing return in int functions (error g applies to main only)
        
        // Exit function scope
        symbolTableStack.exitScope();
        currentFuncReturnType = null;
        
        return null;
    }
    
    // Special handler for function body blocks - doesn't create a new scope
    private void visitFunctionBodyBlock(Stmt.Block block) {
        for (BlockItem item : block.items) {
            if (item.isDecl()) {
                item.getDecl().accept(this);
            } else if (item.isStmt()) {
                item.getStmt().accept(this);
            }
        }
    }

    @Override
    public Void visitFuncFParams(Decl.FuncFParams funcFParams) {
        for (Decl.FuncFParam param : funcFParams.funcFParams) {
            param.accept(this);
        }
        return null;
    }

    @Override
    public Void visitFuncFParam(Decl.FuncFParam funcFParam) {
        String name = funcFParam.identifier.getContent();
        int line = funcFParam.identifier.getLineNumber();
        SymbolType type = funcFParam.isArray ? SymbolType.INT_ARRAY : SymbolType.INT;
        symbolTableStack.define(name, type, null, line);
        return null;
    }

    @Override
    public Void visitMainFuncDef(Decl.MainFuncDef mainFuncDef) {
        currentFuncReturnType = SymbolType.INT_FUNCTION;
        
        // Enter main function scope
        symbolTableStack.enterScope();
        
        // Analyze main body - but don't let the block create a new scope
        if (mainFuncDef.funcBody != null) {
            visitFunctionBodyBlock(mainFuncDef.funcBody);
        }
        
        // Check for missing return statement (error g)
        if (!hasReturnStatement(mainFuncDef.funcBody)) {
            // Get the line number of the last token in main
            int lastLine = getLastLineNumber(mainFuncDef.funcBody);
            ErrorRecorder.addError(new Error(ErrorType.MISS_RETURN, lastLine));
        }
        
        // Exit main function scope
        symbolTableStack.exitScope();
        currentFuncReturnType = null;
        
        return null;
    }
    
    private boolean hasReturnStatement(Stmt.Block block) {
        if (block == null || block.items == null || block.items.isEmpty()) {
            return false;
        }
        
        BlockItem lastItem = block.items.get(block.items.size() - 1);
        if (lastItem.isStmt()) {
            Stmt stmt = lastItem.getStmt();
            return stmt instanceof Stmt.Return;
        }
        return false;
    }
    
    private int getLastLineNumber(Stmt.Block block) {
        if (block != null && block.rightBrace != null) {
            return block.rightBrace.getLineNumber();
        }
        return 1;
    }

    @Override
    public Void visitBlock(Stmt.Block block) {
        // Enter new scope for block
        symbolTableStack.enterScope();
        
        for (BlockItem item : block.items) {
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
    public Void visitAssignment(Stmt.Assignment assignment) {
        // Check if LVal is a constant (error h)
        String name = assignment.lVal.ident.getContent();
        int line = assignment.lVal.ident.getLineNumber();
        Symbol symbol = symbolTableStack.resolve(name);
        
        if (symbol == null) {
            // Name undefined error will be caught elsewhere
        } else if (symbol.getType() == SymbolType.CONST_INT || 
                   symbol.getType() == SymbolType.CONST_INT_ARRAY) {
            // Trying to change const (error h)
            ErrorRecorder.addError(new Error(ErrorType.CHANGE_CONST, line));
        }
        
        // Analyze the expression
        if (assignment.exp != null) {
            assignment.exp.accept(this);
        }
        
        return null;
    }

    @Override
    public Void visitExprStmt(Stmt.ExprStmt exprStmt) {
        if (exprStmt.exp != null) {
            exprStmt.exp.accept(this);
        }
        return null;
    }

    @Override
    public Void visitIfStmt(Stmt.If ifStmt) {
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
    public Void visitFor(Stmt.For forStmt) {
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
    public Void visitForstmt(Stmt.Forstmt forstmt) {
        // Check assignments in for statement
        for (int i = 0; i < forstmt.lVals.size(); i++) {
            Expr.LVal lval = forstmt.lVals.get(i);
            String name = lval.ident.getContent();
            int line = lval.ident.getLineNumber();
            Symbol symbol = symbolTableStack.resolve(name);
            
            if (symbol != null && (symbol.getType() == SymbolType.CONST_INT || 
                                   symbol.getType() == SymbolType.CONST_INT_ARRAY)) {
                // Trying to change const (error h)
                ErrorRecorder.addError(new Error(ErrorType.CHANGE_CONST, line));
            }
            
            if (i < forstmt.exps.size()) {
                forstmt.exps.get(i).accept(this);
            }
        }
        return null;
    }

    @Override
    public Void visitBreakStmt(Stmt.Break breakStmt) {
        // Check if break is inside a loop (error m)
        if (loopDepth == 0) {
            int line = breakStmt.breakToken.getLineNumber();
            ErrorRecorder.addError(new Error(ErrorType.BREAK_CONTINUE_OUTSIDE_LOOP, line));
        }
        return null;
    }

    @Override
    public Void visitContinueStmt(Stmt.Continue continueStmt) {
        // Check if continue is inside a loop (error m)
        if (loopDepth == 0) {
            int line = continueStmt.continueToken.getLineNumber();
            ErrorRecorder.addError(new Error(ErrorType.BREAK_CONTINUE_OUTSIDE_LOOP, line));
        }
        return null;
    }

    @Override
    public Void visitReturnStmt(Stmt.Return returnStmt) {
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
    public Void visitPrintfStmt(Stmt.Printf printfStmt) {
        // Check printf format string vs arguments (error l)
        String formatStr = printfStmt.formatString.getContent();
        int formatCount = countFormatSpecifiers(formatStr);
        int argCount = printfStmt.args != null ? printfStmt.args.size() : 0;
        
        if (formatCount != argCount) {
            int line = printfStmt.formatString.getLineNumber();
            ErrorRecorder.addError(new Error(ErrorType.PRINTF_ARG_MISMATCH, line));
        }
        
        // Analyze arguments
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

    // Expression visitors
    @Override
    public SymbolType visitExp(Expr.Exp expr) {
        return expr.addExp.accept(this);
    }

    @Override
    public SymbolType visitConstExp(Expr.ConstExp expr) {
        return expr.addExp.accept(this);
    }

    @Override
    public SymbolType visitCond(Expr.Cond expr) {
        return expr.lorExp.accept(this);
    }

    @Override
    public SymbolType visitLOrExp(Expr.LOrExp expr) {
        for (Expr.LAndExp landExp : expr.landExps) {
            landExp.accept(this);
        }
        return SymbolType.INT;
    }

    @Override
    public SymbolType visitLAndExp(Expr.LAndExp expr) {
        for (Expr.EqExp eqExp : expr.eqExps) {
            eqExp.accept(this);
        }
        return SymbolType.INT;
    }

    @Override
    public SymbolType visitEqExp(Expr.EqExp expr) {
        for (Expr.RelExp relExp : expr.relExps) {
            relExp.accept(this);
        }
        return SymbolType.INT;
    }

    @Override
    public SymbolType visitRelExp(Expr.RelExp expr) {
        for (Expr.AddExp addExp : expr.addExps) {
            addExp.accept(this);
        }
        return SymbolType.INT;
    }

    @Override
    public SymbolType visitAddExp(Expr.AddExp expr) {
        // For simple cases with only one MulExp, return its type
        // For complex expressions with operators, return INT
        if (expr.mulExps.size() == 1 && (expr.operators == null || expr.operators.isEmpty())) {
            return expr.mulExps.get(0).accept(this);
        }
        
        for (Expr.MulExp mulExp : expr.mulExps) {
            mulExp.accept(this);
        }
        return SymbolType.INT;
    }

    @Override
    public SymbolType visitMulExp(Expr.MulExp expr) {
        // For simple cases with only one UnaryExp, return its type
        // For complex expressions with operators, return INT
        if (expr.unaryExps.size() == 1 && (expr.operators == null || expr.operators.isEmpty())) {
            return expr.unaryExps.get(0).accept(this);
        }
        
        for (Expr.UnaryExp unaryExp : expr.unaryExps) {
            unaryExp.accept(this);
        }
        return SymbolType.INT;
    }

    @Override
    public SymbolType visitUnaryExpPrimary(Expr.UnaryExpPrimary expr) {
        return expr.primaryExp.accept(this);
    }

    @Override
    public SymbolType visitUnaryExpFuncCall(Expr.UnaryExpFuncCall expr) {
        String funcName = expr.funcName.getContent();
        int line = expr.funcName.getLineNumber();
        Symbol symbol = symbolTableStack.resolve(funcName);
        
        if (symbol == null) {
            // Function undefined (not our responsibility)
            return SymbolType.UNDEFINED;
        }
        
        // Check parameter count and types (error e)
        ArrayList<Symbol> expectedParams = symbol.getParams();
        int expectedCount = expectedParams != null ? expectedParams.size() : 0;
        int actualCount = expr.funcRParams != null && expr.funcRParams.params != null ? 
                         expr.funcRParams.params.size() : 0;
        
        if (expectedCount != actualCount) {
            // Parameter count mismatch (error d - not our responsibility)
        } else if (expr.funcRParams != null && expectedParams != null) {
            // Check parameter types (error e)
            for (int i = 0; i < expectedParams.size(); i++) {
                Symbol expectedParam = expectedParams.get(i);
                Expr.Exp actualArg = expr.funcRParams.params.get(i);
                
                // Get the type of the actual argument
                SymbolType actualType = actualArg.accept(this);
                SymbolType expectedType = expectedParam.getType();
                
                // Check if expected is array but actual is not (or vice versa)
                boolean expectedIsArray = (expectedType == SymbolType.INT_ARRAY || 
                                          expectedType == SymbolType.CONST_INT_ARRAY ||
                                          expectedType == SymbolType.STATIC_INT_ARRAY);
                boolean actualIsArray = (actualType == SymbolType.INT_ARRAY || 
                                        actualType == SymbolType.CONST_INT_ARRAY ||
                                        actualType == SymbolType.STATIC_INT_ARRAY);
                
                if (expectedIsArray != actualIsArray) {
                    // Type mismatch (error e)
                    ErrorRecorder.addError(new Error(ErrorType.FUNC_PARAM_TYPE_MISMATCH, line));
                    break; // Only report one error per function call
                }
            }
        }
        
        return symbol.getType();
    }

    @Override
    public SymbolType visitUnaryExpOp(Expr.UnaryExpOp expr) {
        return expr.unaryExp.accept(this);
    }

    @Override
    public SymbolType visitUnaryOp(Expr.UnaryOp expr) {
        return SymbolType.INT;
    }

    @Override
    public SymbolType visitPrimaryExpParen(Expr.PrimaryExpParen expr) {
        return expr.exp.accept(this);
    }

    @Override
    public SymbolType visitPrimaryExpLVal(Expr.PrimaryExpLVal expr) {
        return expr.lVal.accept(this);
    }

    @Override
    public SymbolType visitPrimaryExpNumber(Expr.PrimaryExpNumber expr) {
        return SymbolType.INT;
    }

    @Override
    public SymbolType visitLVal(Expr.LVal expr) {
        String name = expr.ident.getContent();
        Symbol symbol = symbolTableStack.resolve(name);
        
        if (symbol == null) {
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
        
        // Return the symbol's type
        return symbol.getType();
    }

    @Override
    public SymbolType visitNumber(Expr.Number expr) {
        return SymbolType.INT;
    }

    @Override
    public SymbolType visitFuncRParams(Expr.FuncRParams expr) {
        for (Expr.Exp param : expr.params) {
            param.accept(this);
        }
        return SymbolType.INT;
    }

    @Override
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
