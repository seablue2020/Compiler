package frontend.ast;

import frontend.Token;
import frontend.TokenType;

import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;


public class AstPrinter implements
        Decl.Visitor<Void>, Stmt.Visitor<Void>,
        Expr.Visitor<Void>, BlockItemVisitor<Void>{
    private PrintWriter writer;

    public AstPrinter(String outputPath) throws IOException {
        this.writer = new PrintWriter(new FileWriter(outputPath));
    }

    public void print(CompUnit compUnit) {
        // 遍历所有声明并打印
        for (Decl decl : compUnit.decls) {
            decl.accept(this);
        }

        // 输出主函数
        if (compUnit.mainFuncDef != null) {
            compUnit.mainFuncDef.accept(this);
        }
        printGrammer("CompUnit");
        writer.flush();
    }

    public void close() {
        if (writer != null) {
            writer.close();
        }
    }

    // 输出'const'
    private void printToken(TokenType tokentype) {
        writer.println(tokentype.getTokenType() + " " + tokentype.getFixedContent());
    }

    // 输出identifier
    private void printToken(Token token) {
        writer.println(token.toString());
    }

    private void printGrammer(String name) {
        writer.println("<" + name + ">");
    }

    // BlockItem Visitor Methods
    @Override
    public Void visitDecl(Decl decl) {
        decl.accept(this);
        return null;
    }

    @Override
    public Void visitStmt(Stmt stmt) {
        if (stmt instanceof Stmt.Block) {
            visitBlock((Stmt.Block) stmt);
        } else if (stmt instanceof Stmt.Assignment) {
            visitAssignment((Stmt.Assignment) stmt);
        } else if (stmt instanceof Stmt.ExprStmt) {
            visitExprStmt((Stmt.ExprStmt) stmt);
        } else if (stmt instanceof Stmt.If) {
            visitIfStmt((Stmt.If) stmt);
        } else if (stmt instanceof Stmt.For) {
            visitForStmt((Stmt.For) stmt);
        } else if (stmt instanceof Stmt.Forstmt) {
            visitForstmt((Stmt.Forstmt) stmt);
        } else if (stmt instanceof Stmt.Break) {
            visitBreakStmt((Stmt.Break) stmt);
        } else if (stmt instanceof Stmt.Continue) {
            visitContinueStmt((Stmt.Continue) stmt);
        } else if (stmt instanceof Stmt.Return) {
            visitReturnStmt((Stmt.Return) stmt);
        } else if (stmt instanceof Stmt.Printf) {
            visitPrintfStmt((Stmt.Printf) stmt);
        }
        printGrammer("Stmt");
        return null;
    }

    // Decl Visitor Methods
    @Override
    public Void visitConstDecl(Decl.ConstDecl decl) {
        printToken(TokenType.CONST);
        printToken(TokenType.INT);

        // 遍历常量定义
        for (Decl.ConstDef constDef : decl.constDefs) {
            visitConstDef(constDef);
        }
        printToken(TokenType.SEMI);
        printGrammer("ConstDecl");
        return null;
    }

    @Override
    public Void visitConstDef(Decl.ConstDef constDef) {
        writer.println(constDef.identifier.getContent());
        if (constDef.arraySize != null) {
            printToken(TokenType.LBRACKET);
            constDef.arraySize.accept(this);
            printToken(TokenType.RBRACKET);
        }
        printToken(TokenType.ASSIGN);
        constDef.constInitVal.accept(this);
        printGrammer("ConstDef");
        return null;
    }

    @Override
    public Void visitVarDecl(Decl.VarDecl decl) {
        if (decl.isStatic) {
            printToken(TokenType.STATIC);
        }
        printToken(TokenType.INT);

        // 遍历变量定义
        for (Decl.VarDef varDef : decl.varDefs) {
            visitVarDef(varDef);
        }
        printToken(TokenType.SEMI);
        printGrammer("VarDecl");
        return null;
    }

    @Override
    public Void visitVarDef(Decl.VarDef varDef) {
        printToken(varDef.identifier);
        if (varDef.arraySize != null) {
            printToken(TokenType.LBRACKET); // '['
            varDef.arraySize.accept(this);
            printToken(TokenType.RBRACKET); // ']'
        }
        if (varDef.initVal != null) {
            printToken(TokenType.ASSIGN); // '='
            varDef.initVal.accept(this);
        }
        printGrammer("VarDef");
        return null;
    }

    @Override
    public Void visitFuncDef(Decl.FuncDef funcDef) {
        printToken(funcDef.funcType);
        printToken(funcDef.identifier);
        printToken(TokenType.LPAREN);
        if (funcDef.funcFParams != null) {
            funcDef.funcFParams.accept(this);
        }
        printToken(TokenType.RPAREN);
        visitBlock(funcDef.funcBody);
        printGrammer("FuncDef");
        return null;
    }

    @Override
    public Void visitFuncFParams(Decl.FuncFParams funcFParams) {
        for (int i = 0; i < funcFParams.funcFParams.size(); i++) {
            if (i > 0) {
                printToken(TokenType.COMMA);
            }
            funcFParams.funcFParams.get(i).accept(this);
        }
        printGrammer("FuncFParams");
        return null;
    }

    @Override
    public Void visitFuncFParam(Decl.FuncFParam funcFParam) {
        printToken(TokenType.INT);
        printToken(funcFParam.identifier);
        if (funcFParam.isArray) {
            printToken(TokenType.LBRACKET);
            printToken(TokenType.RBRACKET);
        }
        printGrammer("FuncFParam");
        return null;
    }

    @Override
    public Void visitMainFuncDef(Decl.MainFuncDef mainFuncDef) {
        printToken(TokenType.INT);
        printToken(TokenType.MAIN);
        printToken(TokenType.LPAREN);
        printToken(TokenType.RPAREN);
        visitBlock(mainFuncDef.funcBody);
        printGrammer("MainFuncDef");
        return null;
    }

    // Statement Visitor Methods
    @Override
    public Void visitBlock(Stmt.Block stmt) {
        printToken(TokenType.LBRACE); // '{'
        for (BlockItem item : stmt.items) {
            item.accept(this);
        }
        printToken(TokenType.RBRACE);
        printGrammer("Block");
        return null;
    }

    @Override
    public Void visitAssignment(Stmt.Assignment stmt) {
        stmt.lVal.accept(this);
        printToken(TokenType.ASSIGN);
        stmt.exp.accept(this);
        printToken(TokenType.SEMI);
        printGrammer("Stmt");
        return null;
    }

    @Override
    public Void visitExprStmt(Stmt.ExprStmt stmt) {
        if (stmt.exp != null) {
            stmt.exp.accept(this);
        }
        printToken(TokenType.SEMI);
        printGrammer("Stmt");
        return null;
    }

    @Override
    public Void visitIfStmt(Stmt.If stmt) {
        printToken(TokenType.IF);
        printToken(TokenType.LPAREN);
        stmt.condition.accept(this);
        printToken(TokenType.RPAREN);
        visitStmt(stmt.thenStmt);
        if (stmt.elseStmt != null) {
            printToken(TokenType.ELSE);
            visitStmt(stmt.elseStmt);
        }
        printGrammer("Stmt");
        return null;
    }

    @Override
    public Void visitForStmt(Stmt.For stmt) {
        printToken(TokenType.FOR);
        printToken(TokenType.LPAREN);
        if (stmt.initStmt != null) {
            visitForstmt(stmt.initStmt);
        }
        printToken(TokenType.SEMI);
        if (stmt.condition != null) {
            stmt.condition.accept(this);
        }
        printToken(TokenType.SEMI);
        if (stmt.updateStmt != null) {
            visitForstmt(stmt.updateStmt);
        }
        printToken(TokenType.RPAREN);
        visitStmt(stmt.body);
        printGrammer("Stmt");
        return null;
    }

    @Override
    public Void visitForstmt(Stmt.Forstmt stmt) {
        for (int i = 0; i < stmt.lVals.size(); i++) {
            if (i > 0) {
                printToken(TokenType.COMMA);
            }
            stmt.lVals.get(i).accept(this);
            printToken(TokenType.ASSIGN);
            stmt.exps.get(i).accept(this);
        }
        printGrammer("ForStmt");
        return null;
    }

    @Override
    public Void visitBreakStmt(Stmt.Break stmt) {
        printToken(TokenType.BREAK);
        printToken(TokenType.SEMI);
        printGrammer("Stmt");
        return null;
    }

    @Override
    public Void visitContinueStmt(Stmt.Continue stmt) {
        printToken(TokenType.CONTINUE);
        printToken(TokenType.SEMI);
        printGrammer("Stmt");
        return null;
    }

    @Override
    public Void visitReturnStmt(Stmt.Return stmt) {
        printToken(TokenType.RETURN);
        if (stmt.returnExp != null) {
            stmt.returnExp.accept(this);
        }
        printToken(TokenType.SEMI);
        printGrammer("Stmt");
        return null;
    }

    @Override
    public Void visitPrintfStmt(Stmt.Printf stmt) {
        printToken(TokenType.PRINTF);
        printToken(TokenType.LPAREN);
        writer.println(stmt.formatString.getContent());
        for (Expr.Exp arg : stmt.args) {
            printToken(TokenType.COMMA);
            arg.accept(this);
        }
        printToken(TokenType.RPAREN);
        printToken(TokenType.SEMI);
        printGrammer("Stmt");
        return null;
    }

    // Expression Visitor Methods
    @Override
    public Void visitExp(Expr.Exp expr) {
        expr.addExp.accept(this);
        printGrammer("Exp");
        return null;
    }

    @Override
    public Void visitConstExp(Expr.ConstExp expr) {
        expr.addExp.accept(this);
        printGrammer("ConstExp");
        return null;
    }

    @Override
    public Void visitCond(Expr.Cond expr) {
        expr.lorExp.accept(this);
        printGrammer("Cond");
        return null;
    }

    @Override
    public Void visitLOrExp(Expr.LOrExp expr) {
        for (int i = 0; i < expr.landExps.size(); i++) {
            if (i > 0) {
                printToken(TokenType.OR);
            }
            expr.landExps.get(i).accept(this);
        }
        printGrammer("LOrExp");
        return null;
    }

    @Override
    public Void visitLAndExp(Expr.LAndExp expr) {
        for (int i = 0; i < expr.eqExps.size(); i++) {
            if (i > 0) {
                printToken(TokenType.AND);
            }
            expr.eqExps.get(i).accept(this);
        }
        printGrammer("LAndExp");
        return null;
    }

    @Override
    public Void visitEqExp(Expr.EqExp expr) {
        for (int i = 0; i < expr.relExps.size(); i++) {
            if (i > 0) {
                printToken(expr.operators.get(i - 1));
            }
            expr.relExps.get(i).accept(this);
        }
        printGrammer("EqExp");
        return null;
    }

    @Override
    public Void visitRelExp(Expr.RelExp expr) {
        for (int i = 0; i < expr.addExps.size(); i++) {
            if (i > 0) {
                printToken(expr.operators.get(i - 1));
            }
            expr.addExps.get(i).accept(this);
        }
        printGrammer("RelExp");
        return null;
    }

    @Override
    public Void visitAddExp(Expr.AddExp expr) {
        for (int i = 0; i < expr.mulExps.size(); i++) {
            if (i > 0) {
                printToken(expr.operators.get(i - 1));
            }
            expr.mulExps.get(i).accept(this);
        }
        printGrammer("AddExp");
        return null;
    }

    @Override
    public Void visitMulExp(Expr.MulExp expr) {
        for (int i = 0; i < expr.unaryExps.size(); i++) {
            if (i > 0) {
                printToken(expr.operators.get(i - 1));
            }
            expr.unaryExps.get(i).accept(this);
        }
        printGrammer("MulExp");
        return null;
    }

    @Override
    public Void visitUnaryExpPrimary(Expr.UnaryExpPrimary expr) {
        expr.primaryExp.accept(this);
        printGrammer("UnaryExp");
        return null;
    }

    @Override
    public Void visitUnaryExpFuncCall(Expr.UnaryExpFuncCall expr) {
        printToken(expr.funcName);
        printToken(TokenType.LPAREN);
        if (expr.funcRParams != null) {
            expr.funcRParams.accept(this);
        }
        printToken(TokenType.RPAREN);
        printGrammer("UnaryExp");
        return null;
    }

    @Override
    public Void visitUnaryExpOp(Expr.UnaryExpOp expr) {
        expr.op.accept(this);
        expr.unaryExp.accept(this);
        printGrammer("UnaryExp");
        return null;
    }

    @Override
    public Void visitUnaryOp(Expr.UnaryOp expr) {
        printToken(expr.operator);
        printGrammer("UnaryOp");
        return null;
    }

    @Override
    public Void visitPrimaryExpParen(Expr.PrimaryExpParen expr) {
        printToken(TokenType.LPAREN);
        expr.exp.accept(this);
        printToken(TokenType.RPAREN);
        printGrammer("PrimaryExp");
        return null;
    }

    @Override
    public Void visitPrimaryExpLVal(Expr.PrimaryExpLVal expr) {
        expr.lVal.accept(this);
        printGrammer("PrimaryExp");
        return null;
    }

    @Override
    public Void visitPrimaryExpNumber(Expr.PrimaryExpNumber expr) {
        expr.number.accept(this);
        printGrammer("PrimaryExp");
        return null;
    }

    @Override
    public Void visitLVal(Expr.LVal expr) {
        printToken(expr.ident);
        if (expr.arrayIndex != null) {
            printToken(TokenType.LBRACKET);
            expr.arrayIndex.accept(this);
            printToken(TokenType.RBRACKET);
        }
        printGrammer("LVal");
        return null;
    }

    @Override
    public Void visitNumber(Expr.Number expr) {
        printToken(expr.value);
        printGrammer("Number");
        return null;
    }

    @Override
    public Void visitFuncRParams(Expr.FuncRParams expr) {
        for (int i = 0; i < expr.params.size(); i++) {
            if (i > 0) {
                printToken(TokenType.COMMA);
            }
            expr.params.get(i).accept(this);
        }
        printGrammer("FuncRParams");
        return null;
    }

    @Override
    public Void visitConstInitVal(Expr.ConstInitVal expr) {
        if (expr.arrayValues != null) {
            printToken(TokenType.LBRACE);
            for (int i = 0; i < expr.arrayValues.size(); i++) {
                if (i > 0) {
                    printToken(TokenType.COMMA);
                }
                expr.arrayValues.get(i).accept(this);
            }
            printToken(TokenType.RBRACE);
        } else {
            expr.singleValue.accept(this);
        }
        printGrammer("ConstInitVal");
        return null;
    }

    @Override
    public Void visitInitVal(Expr.InitVal expr) {
        if (expr.arrayValues != null) {
            printToken(TokenType.LBRACE);
            for (int i = 0; i < expr.arrayValues.size(); i++) {
                if (i > 0) {
                    printToken(TokenType.COMMA);
                }
                expr.arrayValues.get(i).accept(this);
            }
            printToken(TokenType.RBRACE);
        } else {
            expr.singleValue.accept(this);
        }
        printGrammer("InitVal");
        return null;
    }

}
