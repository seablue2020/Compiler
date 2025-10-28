package frontend.ast;

import frontend.Token;

import java.util.List;

public abstract class Expr {

    public interface Visitor<R> {
        // 表达式
        R visitExp(Exp expr);
        R visitConstExp(ConstExp expr);

        // 条件表达式
        R visitCond(Cond expr);
        R visitLOrExp(LOrExp expr);
        R visitLAndExp(LAndExp expr);
        R visitEqExp(EqExp expr);
        R visitRelExp(RelExp expr);

        // 算术表达式
        R visitAddExp(AddExp expr);
        R visitMulExp(MulExp expr);

        // 一元表达式
        R visitUnaryExpPrimary(UnaryExpPrimary expr);
        R visitUnaryExpFuncCall(UnaryExpFuncCall expr);
        R visitUnaryExpOp(UnaryExpOp expr);
        R visitUnaryOp(UnaryOp expr);

        // 基本表达式
        R visitPrimaryExpParen(PrimaryExpParen expr);
        R visitPrimaryExpLVal(PrimaryExpLVal expr);
        R visitPrimaryExpNumber(PrimaryExpNumber expr);

        // 终结符
        R visitLVal(LVal expr);
        R visitNumber(Number expr);
        R visitFuncRParams(FuncRParams expr);

        // 初值
        R visitConstInitVal(ConstInitVal expr);
        R visitInitVal(InitVal expr);
    }

    public abstract <R> R accept(Visitor<R> visitor);

    public static class Exp extends Expr {
        public final AddExp addExp;
        public Exp(AddExp addExp) {
            this.addExp = addExp;
        }

        @Override
        public <R> R accept(Visitor<R> visitor) {
            return visitor.visitExp(this);
        }
    }

    public static class ConstExp extends Expr {
        public final AddExp addExp;
        public ConstExp(AddExp addExp) {
            this.addExp = addExp;
        }

        @Override
        public <R> R accept(Visitor<R> visitor) {
            return visitor.visitConstExp(this);
        }
    }

    public static class AddExp extends Expr {
        public final List<MulExp> mulExps;
        public final List<Token> operators; // + or -

        public AddExp(List<MulExp> mulExps, List<Token> operators) {
            this.mulExps = mulExps;
            this.operators = operators;
        }

        @Override
        public <R> R accept(Visitor<R> visitor) {
            return visitor.visitAddExp(this);
        }
    }

    public static class MulExp extends Expr {
        public final List<UnaryExp> unaryExps;
        public final List<Token> operators; // * or / or %

        public MulExp(List<UnaryExp> unaryExps, List<Token> operators) {
            this.unaryExps = unaryExps;
            this.operators = operators;
        }

        @Override
        public <R> R accept(Visitor<R> visitor) {
            return visitor.visitMulExp(this);
        }
    }

    public static abstract class UnaryExp extends Expr {
        // 子类实现accept
    }

    // UnaryExp -> PrimaryExp
    public static class UnaryExpPrimary extends UnaryExp {
        public final PrimaryExp primaryExp;
        public UnaryExpPrimary(PrimaryExp primaryExp) {
            this.primaryExp = primaryExp;
        }

        @Override
        public <R> R accept(Visitor<R> visitor) {
            return visitor.visitUnaryExpPrimary(this);
        }
    }

    // UnaryExp -> Ident '(' [FuncRParams] ')'
    public static class UnaryExpFuncCall extends UnaryExp {
        public final Token funcName;
        public final FuncRParams funcRParams; // 可能为null
        public UnaryExpFuncCall(Token funcName, FuncRParams funcRParams) {
            this.funcName = funcName;
            this.funcRParams = funcRParams;
        }
        @Override
        public <R> R accept(Visitor<R> visitor) {
            return visitor.visitUnaryExpFuncCall(this);
        }
    }

    // UnaryExp -> UnaryOp UnaryExp
    public static class UnaryExpOp extends UnaryExp {
        public final UnaryOp op; // +, -, !
        public final UnaryExp unaryExp;

        public UnaryExpOp(UnaryOp op, UnaryExp unaryExp) {
            this.op = op;
            this.unaryExp = unaryExp;
        }
        @Override
        public <R> R accept(Visitor<R> visitor) {
            return visitor.visitUnaryExpOp(this);
        }
    }

    public static class UnaryOp extends Expr {
        public final Token operator; // +, -, !
        public UnaryOp(Token operator) {
            this.operator = operator;
        }

        @Override
        public <R> R accept(Visitor<R> visitor) {
            return visitor.visitUnaryOp(this);
        }
    }

    public static abstract class PrimaryExp extends Expr {
        // 子类实现accept
    }

    // PrimaryExp -> '(' Exp ')'
    public static class PrimaryExpParen extends PrimaryExp {
        public final Exp exp;
        public PrimaryExpParen(Exp exp) {
            this.exp = exp;
        }

        @Override
        public <R> R accept(Visitor<R> visitor) {
            return visitor.visitPrimaryExpParen(this);
        }
    }

    // PrimaryExp -> LVal
    public static class PrimaryExpLVal extends PrimaryExp {
        public final LVal lVal;
        public PrimaryExpLVal(LVal lVal) {
            this.lVal = lVal;
        }

        @Override
        public <R> R accept(Visitor<R> visitor) {
            return visitor.visitPrimaryExpLVal(this);
        }
    }

    // PrimaryExp -> Number
    public static class PrimaryExpNumber extends PrimaryExp {
        public final Number number; // INTCONST

        public PrimaryExpNumber(Number number) {
            this.number = number;
        }

        @Override
        public <R> R accept(Visitor<R> visitor) {
            return visitor.visitPrimaryExpNumber(this);
        }
    }

    public static class LVal extends Expr {
        public final Token ident;
        public final Exp arrayIndex; // 可能为null, null表示不为数组

        public LVal(Token ident, Exp arrayIndex) {
            this.ident = ident;
            this.arrayIndex = arrayIndex;
        }

        @Override
        public <R> R accept(Visitor<R> visitor) {
            return visitor.visitLVal(this);
        }
    }

    public static class Number extends Expr {
        public final Token value;
        public Number(Token value) {
            this.value = value;
        }
        @Override
        public <R> R accept(Visitor<R> visitor) {
            return visitor.visitNumber(this);
        }
    }

    public static class FuncRParams extends Expr {
        public final List<Exp> params;
        public FuncRParams(List<Exp> params) {
            this.params = params;
        }
        @Override
        public <R> R accept(Visitor<R> visitor) {
            return visitor.visitFuncRParams(this);
        }
    }

    public static class Cond extends Expr {
        public final LOrExp lorExp;

        public Cond(LOrExp lorExp) {
            this.lorExp = lorExp;
        }
        @Override
        public <R> R accept(Visitor<R> visitor) {
            return visitor.visitCond(this);
        }
    }

    public static class LOrExp extends Expr {
        public final List<LAndExp> landExps;

        public LOrExp(List<LAndExp> landExps) {
            this.landExps = landExps;
        }

        @Override
        public <R> R accept(Visitor<R> visitor) {
            return visitor.visitLOrExp(this);
        }
    }

    public static class LAndExp extends Expr {
        public final List<EqExp> eqExps;

        public LAndExp(List<EqExp> eqExps) {
            this.eqExps = eqExps;
        }

        @Override
        public <R> R accept(Visitor<R> visitor) {
            return visitor.visitLAndExp(this);
        }
    }

    public static class EqExp extends Expr {
        public final List<RelExp> relExps;
        public final List<Token> operators; // == or !=

        public EqExp(List<RelExp> relExps, List<Token> operators) {
            this.relExps = relExps;
            this.operators = operators;
        }

        @Override
        public <R> R accept(Visitor<R> visitor) {
            return visitor.visitEqExp(this);
        }
    }

    public static class RelExp extends Expr {
        public final List<AddExp> addExps;
        public final List<Token> operators; // <, >, <=, >=

        public RelExp(List<AddExp> addExps, List<Token> operators) {
            this.addExps = addExps;
            this.operators = operators;
        }

        @Override
        public <R> R accept(Visitor<R> visitor) {
            return visitor.visitRelExp(this);
        }
    }

    // ConstInitVal → ConstExp | '{' [ ConstExp { ',' ConstExp } ] '}'
    public static class ConstInitVal extends Expr {
        public final ConstExp singleValue;      // 单个常量表达式
        public final List<ConstExp> arrayValues; // 数组初值

        // 单值构造
        public ConstInitVal(ConstExp singleValue) {
            this.singleValue = singleValue;
            this.arrayValues = null;
        }

        // 数组构造
        public ConstInitVal(List<ConstExp> arrayValues) {
            this.singleValue = null;
            this.arrayValues = arrayValues;
        }

        @Override
        public <R> R accept(Visitor<R> visitor) {
            return visitor.visitConstInitVal(this);
        }
    }

    // InitVal → Exp | '{' [ Exp { ',' Exp } ] '}'
    public static class InitVal extends Expr {
        public final Exp singleValue;      // 单个表达式
        public final List<Exp> arrayValues; // 数组初值

        // 单值构造
        public InitVal(Exp singleValue) {
            this.singleValue = singleValue;
            this.arrayValues = null;
        }

        // 数组构造
        public InitVal(List<Exp> arrayValues) {
            this.singleValue = null;
            this.arrayValues = arrayValues;
        }

        @Override
        public <R> R accept(Visitor<R> visitor) {
            return visitor.visitInitVal(this);
        }
    }

}
