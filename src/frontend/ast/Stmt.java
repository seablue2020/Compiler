package frontend.ast;

import frontend.Token;
import frontend.ast.Expr.LVal;

import java.util.List;

public abstract class Stmt {
    public interface Visitor<R> {
        R visitBlock(Block block);
        R visitAssignment(Assignment assignment);
        R visitExprStmt(ExprStmt exprStmt);
        R visitIfStmt(If ifStmt);
        R visitFor(For forStmt);
        R visitForstmt(Forstmt forstmt);
        R visitBreakStmt(Break breakStmt);
        R visitContinueStmt(Continue continueStmt);
        R visitReturnStmt(Return returnStmt);
        R visitPrintfStmt(Printf printfStmt);
    }

    public abstract <R> R accept(Visitor<R> visitor);

    // Block → '{' { BlockItem } '}'
    public static class Block extends Stmt {
        public final List<BlockItem> items;
        public final Token rightBrace; // The closing '}' token
        
        public Block(List<BlockItem> items, Token rightBrace) {
            this.items = items;
            this.rightBrace = rightBrace;
        }
        
        @Override
        public <R> R accept(Visitor<R> visitor) {
            return visitor.visitBlock(this);
        }
    }

    // 赋值语句
    // Stmt → LVal '=' Exp ';'
    public static class Assignment extends Stmt {
        public final Expr.LVal lVal;
        public final Expr.Exp exp;

        public Assignment(Expr.LVal lVal, Expr.Exp exp) {
            this.lVal = lVal;
            this.exp = exp;
        }

        @Override
        public <R> R accept(Visitor<R> visitor) {
            return visitor.visitAssignment(this);
        }
    }

    // 表达式语句
    // Stmt -> [Exp] ';'
    public static class ExprStmt extends Stmt {
        public final Expr.Exp exp; // 可以为 null
        public ExprStmt(Expr.Exp exp) {
            this.exp = exp;
        }
        @Override
        public <R> R accept(Visitor<R> visitor) {
            return visitor.visitExprStmt(this);
        }
    }

    // 条件语句
    // Stmt → 'if' '(' Cond ')' Stmt [ 'else' Stmt ]
    public static class If extends Stmt {
        public final Expr.Cond condition;
        public final Stmt thenStmt;
        public final Stmt elseStmt; // 可以为 null

        public If(Expr.Cond condition, Stmt thenStmt, Stmt elseStmt) {
            this.condition = condition;
            this.thenStmt = thenStmt;
            this.elseStmt = elseStmt;
        }

        @Override
        public <R> R accept(Visitor<R> visitor) {
            return visitor.visitIfStmt(this);
        }
    }

    // For循环
    // Stmt → 'for' '(' [ForStmt] ';' [Cond] ';' [ForStmt] ')' Stmt
    public static class For extends Stmt {
        public final Forstmt initStmt; // 可以为 null
        public final Expr.Cond condition; // 可以为 null
        public final Forstmt updateStmt; // 可以为 null
        public final Stmt body;

        public For(Forstmt initStmt, Expr.Cond condition, Forstmt updateStmt, Stmt body) {
            this.initStmt = initStmt;
            this.condition = condition;
            this.updateStmt = updateStmt;
            this.body = body;
        }

        @Override
        public <R> R accept(Visitor<R> visitor) {
            return visitor.visitFor(this);
        }
    }

    // ForStmt → LVal '=' Exp { ',' LVal '=' Exp }
    public static class Forstmt extends Stmt {
        public final List<LVal> lVals;
        public final List<Expr.Exp> exps;

        public Forstmt(List<LVal> lVals, List<Expr.Exp> exps) {
            this.lVals = lVals;
            this.exps = exps;
        }

        @Override
        public <R> R accept(Visitor<R> visitor) {
            return visitor.visitForstmt(this);
        }
    }

    public static class Break extends Stmt {
        public final Token breakToken; // The 'break' keyword token
        
        public Break(Token breakToken) {
            this.breakToken = breakToken;
        }
        
        @Override
        public <R> R accept(Visitor<R> visitor) {
            return visitor.visitBreakStmt(this);
        }
    }

    public static class Continue extends Stmt {
        public final Token continueToken; // The 'continue' keyword token
        
        public Continue(Token continueToken) {
            this.continueToken = continueToken;
        }
        
        @Override
        public <R> R accept(Visitor<R> visitor) {
            return visitor.visitContinueStmt(this);
        }
    }

    public static class Return extends Stmt {
        public final Expr.Exp returnExp; // 可以为 null
        public final Token returnToken; // The 'return' keyword token
        
        public Return(Expr.Exp returnExp, Token returnToken) {
            this.returnExp = returnExp;
            this.returnToken = returnToken;
        }
        
        @Override
        public <R> R accept(Visitor<R> visitor) {
            return visitor.visitReturnStmt(this);
        }
    }

    public static class Printf extends Stmt {
        public final Token formatString;
        public final List<Expr.Exp> args;

        public Printf(Token formatString, List<Expr.Exp> args) {
            this.formatString = formatString;
            this.args = args;
        }
        @Override
        public <R> R accept(Visitor<R> visitor) {
            return visitor.visitPrintfStmt(this);
        }
    }
}
