package frontend.ast;

import frontend.Token;

import java.util.List;

public abstract class Expr {

    interface Visitor<R> {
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

    abstract <R> R accept(Visitor<R> visitor);

    public static class Exp extends Expr {
        final AddExp addExp;
        public Exp(AddExp addExp) {
            this.addExp = addExp;
        }

        @Override
        <R> R accept(Visitor<R> visitor) {
            return visitor.visitExp(this);
        }
    }

    public static class ConstExp extends Expr {
        final AddExp addExp;
        public ConstExp(AddExp addExp) {
            this.addExp = addExp;
        }

        @Override
        <R> R accept(Visitor<R> visitor) {
            return visitor.visitConstExp(this);
        }
    }

    public static class AddExp extends Expr {
        final List<MulExp> mulExps;
        final List<Token> operators; // + or -

        public AddExp(List<MulExp> mulExps, List<Token> operators) {
            this.mulExps = mulExps;
            this.operators = operators;
        }

        @Override
        <R> R accept(Visitor<R> visitor) {
            return visitor.visitAddExp(this);
        }
    }

    public static class MulExp extends Expr {
        final List<UnaryExp> unaryExps;
        final List<Token> operators; // * or / or %

        public MulExp(List<UnaryExp> unaryExps, List<Token> operators) {
            this.unaryExps = unaryExps;
            this.operators = operators;
        }

        @Override
        <R> R accept(Visitor<R> visitor) {
            return visitor.visitMulExp(this);
        }
    }

    public static abstract class UnaryExp extends Expr {
        // 子类实现accept
    }

    // UnaryExp -> PrimaryExp
    public static class UnaryExpPrimary extends UnaryExp {
        final PrimaryExp primaryExp;
        public UnaryExpPrimary(PrimaryExp primaryExp) {
            this.primaryExp = primaryExp;
        }

        @Override
        <R> R accept(Visitor<R> visitor) {
            return visitor.visitUnaryExpPrimary(this);
        }
    }

    // UnaryExp -> Ident '(' [FuncRParams] ')'
    public static class UnaryExpFuncCall extends UnaryExp {
        final Token funcName;
        final FuncRParams funcRParams; // 可能为null
        public UnaryExpFuncCall(Token funcName, FuncRParams funcRParams) {
            this.funcName = funcName;
            this.funcRParams = funcRParams;
        }
        @Override
        <R> R accept(Visitor<R> visitor) {
            return visitor.visitUnaryExpFuncCall(this);
        }
    }

    // UnaryExp -> UnaryOp UnaryExp
    public static class UnaryExpOp extends UnaryExp {
        final UnaryOp op; // +, -, !
        final UnaryExp unaryExp;

        public UnaryExpOp(UnaryOp op, UnaryExp unaryExp) {
            this.op = op;
            this.unaryExp = unaryExp;
        }
        @Override
        <R> R accept(Visitor<R> visitor) {
            return visitor.visitUnaryExpOp(this);
        }
    }

    public static class UnaryOp extends Expr {
        final Token operator; // +, -, !
        public UnaryOp(Token operator) {
            this.operator = operator;
        }

        @Override
        <R> R accept(Visitor<R> visitor) {
            return visitor.visitUnaryOp(this);
        }
    }

    public static abstract class PrimaryExp extends Expr {
        // 子类实现accept
    }

    // PrimaryExp -> '(' Exp ')'
    public static class PrimaryExpParen extends PrimaryExp {
        final Exp exp;
        public PrimaryExpParen(Exp exp) {
            this.exp = exp;
        }

        @Override
        <R> R accept(Visitor<R> visitor) {
            return visitor.visitPrimaryExpParen(this);
        }
    }

    // PrimaryExp -> LVal
    public static class PrimaryExpLVal extends PrimaryExp {
        final LVal lVal;
        public PrimaryExpLVal(LVal lVal) {
            this.lVal = lVal;
        }

        @Override
        <R> R accept(Visitor<R> visitor) {
            return visitor.visitPrimaryExpLVal(this);
        }
    }

    // PrimaryExp -> Number
    public static class PrimaryExpNumber extends PrimaryExp {
        final Number number; // INTCONST

        public PrimaryExpNumber(Number number) {
            this.number = number;
        }

        @Override
        <R> R accept(Visitor<R> visitor) {
            return visitor.visitPrimaryExpNumber(this);
        }
    }

    public static class LVal extends Expr {
        final Token ident;
        final Exp arrayIndex; // 可能为null, null表示不为数组

        public LVal(Token ident, Exp arrayIndex) {
            this.ident = ident;
            this.arrayIndex = arrayIndex;
        }

        @Override
        <R> R accept(Visitor<R> visitor) {
            return visitor.visitLVal(this);
        }
    }

    public static class Number extends Expr {
        final Token value;
        public Number(Token value) {
            this.value = value;
        }
        @Override
        <R> R accept(Visitor<R> visitor) {
            return visitor.visitNumber(this);
        }
    }

    public static class FuncRParams extends Expr {
        final List<Exp> params;
        public FuncRParams(List<Exp> params) {
            this.params = params;
        }
        @Override
        <R> R accept(Visitor<R> visitor) {
            return visitor.visitFuncRParams(this);
        }
    }

    public static class Cond extends Expr {
        final LOrExp lorExp;

        public Cond(LOrExp lorExp) {
            this.lorExp = lorExp;
        }
        @Override
        <R> R accept(Visitor<R> visitor) {
            return visitor.visitCond(this);
        }
    }

    public static class LOrExp extends Expr {
        final List<LAndExp> landExps;

        public LOrExp(List<LAndExp> landExps) {
            this.landExps = landExps;
        }

        @Override
        <R> R accept(Visitor<R> visitor) {
            return visitor.visitLOrExp(this);
        }
    }

    public static class LAndExp extends Expr {
        final List<EqExp> eqExps;

        public LAndExp(List<EqExp> eqExps) {
            this.eqExps = eqExps;
        }

        @Override
        <R> R accept(Visitor<R> visitor) {
            return visitor.visitLAndExp(this);
        }
    }

    public static class EqExp extends Expr {
        final List<RelExp> relExps;
        final List<Token> operators; // == or !=

        public EqExp(List<RelExp> relExps, List<Token> operators) {
            this.relExps = relExps;
            this.operators = operators;
        }

        @Override
        <R> R accept(Visitor<R> visitor) {
            return visitor.visitEqExp(this);
        }
    }

    public static class RelExp extends Expr {
        final List<AddExp> addExps;
        final List<Token> operators; // <, >, <=, >=

        public RelExp(List<AddExp> addExps, List<Token> operators) {
            this.addExps = addExps;
            this.operators = operators;
        }

        @Override
        <R> R accept(Visitor<R> visitor) {
            return visitor.visitRelExp(this);
        }
    }

    // ConstInitVal → ConstExp | '{' [ ConstExp { ',' ConstExp } ] '}'
    public static class ConstInitVal extends Expr {
        final ConstExp singleValue;      // 单个常量表达式
        final List<ConstExp> arrayValues; // 数组初值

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
        <R> R accept(Visitor<R> visitor) {
            return visitor.visitConstInitVal(this);
        }
    }

    // InitVal → Exp | '{' [ Exp { ',' Exp } ] '}'
    public static class InitVal extends Expr {
        final Exp singleValue;      // 单个表达式
        final List<Exp> arrayValues; // 数组初值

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
        <R> R accept(Visitor<R> visitor) {
            return visitor.visitInitVal(this);
        }
    }

}
