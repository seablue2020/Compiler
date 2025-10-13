package frontend.ast;

import frontend.Token;
import frontend.ast.Expr.LVal;

import java.util.List;

public abstract class Stmt {
    interface Vistor<R> {
        <R> R visitBlock(Block block);
        <R> R visitAssignment(Assignment assignment);
        <R> R visitExprStmt(ExprStmt exprStmt);
        <R> R visitIfStmt(If ifStmt);
        <R> R visitForStmt(For forStmt);
        <R> R visitForstmt(Forstmt forstmt);
        <R> R visitBreakStmt(Break breakStmt);
        <R> R visitContinueStmt(Continue continueStmt);
        <R> R visitReturnStmt(Return returnStmt);
        <R> R visitPrintfStmt(Printf printfStmt);
    }

    abstract <R> R accept(Vistor<R> vistor);

    // Block → '{' { BlockItem } '}'
    public static class Block extends Stmt {
        final List<BlockItem> items;
        public Block(List<BlockItem> items) {
            this.items = items;
        }
        @Override
        <R> R accept(Vistor<R> vistor) {
            return vistor.visitBlock(this);
        }
    }

    // 赋值语句
    // Stmt → LVal '=' Exp ';'
    public static class Assignment extends Stmt {
        final Expr.LVal lVal;
        final Expr.Exp exp;

        public Assignment(Expr.LVal lVal, Expr.Exp exp) {
            this.lVal = lVal;
            this.exp = exp;
        }

        @Override
        <R> R accept(Vistor<R> vistor) {
            return vistor.visitAssignment(this);
        }
    }

    // 表达式语句
    // Stmt -> [Exp] ';'
    public static class ExprStmt extends Stmt {
        final Expr.Exp exp; // 可以为 null
        public ExprStmt(Expr.Exp exp) {
            this.exp = exp;
        }
        @Override
        <R> R accept(Vistor<R> vistor) {
            return vistor.visitExprStmt(this);
        }
    }

    // 条件语句
    // Stmt → 'if' '(' Cond ')' Stmt [ 'else' Stmt ]
    public static class If extends Stmt {
        final Expr.Cond condition;
        final Stmt thenStmt;
        final Stmt elseStmt; // 可以为 null

        public If(Expr.Cond condition, Stmt thenStmt, Stmt elseStmt) {
            this.condition = condition;
            this.thenStmt = thenStmt;
            this.elseStmt = elseStmt;
        }

        @Override
        <R> R accept(Vistor<R> vistor) {
            return vistor.visitIfStmt(this);
        }
    }

    // For循环
    // Stmt → 'for' '(' [ForStmt] ';' [Cond] ';' [ForStmt] ')' Stmt
    public static class For extends Stmt {
        final Forstmt initStmt; // 可以为 null
        final Expr.Cond condition; // 可以为 null
        final Forstmt updateStmt; // 可以为 null
        final Stmt body;

        public For(Forstmt initStmt, Expr.Cond condition, Forstmt updateStmt, Stmt body) {
            this.initStmt = initStmt;
            this.condition = condition;
            this.updateStmt = updateStmt;
            this.body = body;
        }

        @Override
        <R> R accept(Vistor<R> vistor) {
            return vistor.visitForStmt(this);
        }
    }

    // ForStmt → LVal '=' Exp { ',' LVal '=' Exp }
    public static class Forstmt extends Stmt {
        final List<LVal> lVals;
        final List<Expr.Exp> exps;

        public Forstmt(List<LVal> lVals, List<Expr.Exp> exps) {
            this.lVals = lVals;
            this.exps = exps;
        }

        @Override
        <R> R accept(Vistor<R> vistor) {
            return vistor.visitForstmt(this);
        }
    }

    public static class Break extends Stmt {
        @Override
        <R> R accept(Vistor<R> vistor) {
            return vistor.visitBreakStmt(this);
        }
    }

    public static class Continue extends Stmt {
        @Override
        <R> R accept(Vistor<R> vistor) {
            return vistor.visitContinueStmt(this);
        }
    }

    public static class Return extends Stmt {
        final Expr.Exp returnExp; // 可以为 null
        public Return(Expr.Exp returnExp) {
            this.returnExp = returnExp;
        }
        @Override
        <R> R accept(Vistor<R> vistor) {
            return vistor.visitReturnStmt(this);
        }
    }

    public static class Printf extends Stmt {
        final Token formatString;
        final List<Expr.Exp> args;

        public Printf(Token formatString, List<Expr.Exp> args) {
            this.formatString = formatString;
            this.args = args;
        }
        @Override
        <R> R accept(Vistor<R> vistor) {
            return vistor.visitPrintfStmt(this);
        }
    }
}
