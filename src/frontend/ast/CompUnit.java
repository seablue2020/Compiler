package frontend.ast;
import java.util.List;

// 编译单元（根节点）
// CompUnit -> {Decl} {FuncDef} MainFuncDef

public class CompUnit {
    public final List<Decl> decls;           // 全局常量和变量声明
    public final List<Decl.FuncDef> funcDefs; // 普通函数定义
    public final Decl.MainFuncDef mainFuncDef; // 主函数

    public CompUnit(List<Decl> decls, List<Decl.FuncDef> funcDefs, Decl.MainFuncDef mainFuncDef) {
        this.decls = decls;
        this.funcDefs = funcDefs;
        this.mainFuncDef = mainFuncDef;
    }

}