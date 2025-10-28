package frontend.ast;

import frontend.Token;
import java.util.List;

public abstract class Decl {
    public interface Visitor<R> {
        R visitConstDecl(ConstDecl constDecl);
        R visitConstDef(ConstDef constDef);
        R visitVarDecl(VarDecl varDecl);
        R visitVarDef(VarDef varDef);
        R visitFuncDef(FuncDef funcDef);
        R visitFuncFParams(FuncFParams funcFParams);
        R visitFuncFParam(FuncFParam funcFParam);
        R visitMainFuncDef(MainFuncDef mainFuncDef);
    }

    public abstract <R> R accept(Visitor<R> visitor);

    // ========== 常量声明 ==========
    // ConstDecl → 'const' BType ConstDef { ',' ConstDef } ';'
    public static class ConstDecl extends Decl {
        public final Token btype;  // 'int'
        public final List<ConstDef> constDefs;

        public ConstDecl(Token btype, List<ConstDef> constDefs) {
            this.btype = btype;
            this.constDefs = constDefs;
        }

        @Override
        public <R> R accept(Visitor<R> visitor) {
            return visitor.visitConstDecl(this);
        }

    }

    // ConstDef → Ident [ '[' ConstExp ']' ] '=' ConstInitVal
    public static class ConstDef extends Decl {
        public final Token identifier;  // 标识符
        public final Expr.ConstExp arraySize;  // 数组大小，可以为 null
        public final Expr.ConstInitVal constInitVal;  // 常量初始化值

        public ConstDef(Token identifier, Expr.ConstExp arraySize, Expr.ConstInitVal constInitVal) {
            this.identifier = identifier;
            this.arraySize = arraySize;
            this.constInitVal = constInitVal;
        }

        @Override
        public <R> R accept(Visitor<R> visitor) {
            return visitor.visitConstDef(this);
        }
    }

    // ========== 变量声明 ==========
    // VarDecl → [ 'static' ] BType VarDef { ',' VarDef } ';'
    public static class VarDecl extends Decl {
        public final boolean isStatic; // 是否为 static
        public final Token btype;  // 'int'
        public final List<VarDef> varDefs;

        public VarDecl(boolean isStatic, Token btype, List<VarDef> varDefs) {
            this.isStatic = isStatic;
            this.btype = btype;
            this.varDefs = varDefs;
        }

        @Override
        public <R> R accept(Visitor<R> visitor) {
            return visitor.visitVarDecl(this);
        }
    }

    // VarDef → Ident [ '[' ConstExp ']' ] | Ident [ '[' ConstExp ']' ] '=' InitVal
    public static class VarDef extends Decl {
        public final Token identifier;  // 标识符
        public final Expr.ConstExp arraySize;  // 数组大小，可以为 null
        public final Expr.InitVal initVal;  // 变量初始化值，可以为 null

        public VarDef(Token identifier, Expr.ConstExp arraySize, Expr.InitVal initVal) {
            this.identifier = identifier;
            this.arraySize = arraySize;
            this.initVal = initVal;
        }

        @Override
        public <R> R accept(Visitor<R> visitor) {
            return visitor.visitVarDef(this);
        }
    }

    // ========== 函数定义 ==========
    // FuncDef → FuncType Ident '(' [FuncFParams] ')' Block
    public static class FuncDef extends Decl {
        public final Token funcType; // 函数类型, 'void' 或 'int'
        public final Token identifier; // 函数名
        public final FuncFParams funcFParams; // 函数形参列表，可以为 null
        public final Stmt.Block funcBody; // 函数体

        public FuncDef(Token funcType, Token identifier, FuncFParams funcFParams, Stmt.Block block) {
            this.funcType = funcType;
            this.identifier = identifier;
            this.funcFParams = funcFParams;
            this.funcBody = block;
        }

        @Override
        public <R> R accept(Visitor<R> visitor) {
            return visitor.visitFuncDef(this);
        }
    }

    public static class FuncFParams extends Decl {
        public final List<FuncFParam> funcFParams;

        public FuncFParams(List<FuncFParam> funcFParams) {
            this.funcFParams = funcFParams;
        }

        @Override
        public <R> R accept(Visitor<R> visitor) {
            return visitor.visitFuncFParams(this);
        }
    }

    public static class FuncFParam extends Decl {
        public final Token btype; // 'int'
        public final Token identifier; // 标识符
        public final boolean isArray; // 是否为数组参数

        public FuncFParam(Token btype, Token identifier, boolean isArray) {
            this.btype = btype;
            this.identifier = identifier;
            this.isArray = isArray;
        }

        @Override
        public <R> R accept(Visitor<R> visitor) {
            return visitor.visitFuncFParam(this);
        }
    }

    // ========== 主函数定义 ==========
    // MainFuncDef → 'int' 'main' '(' ')' Block
    public static class MainFuncDef extends Decl {
        public final Stmt.Block funcBody; // 函数体

        public MainFuncDef(Stmt.Block block) {
            this.funcBody = block;
        }

        @Override
        public <R> R accept(Visitor<R> visitor) {
            return visitor.visitMainFuncDef(this);
        }
    }
}
