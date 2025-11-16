package llvm;

import frontend.ast.CompUnit;
import frontend.ast.Decl;

public class IrBuilder {

    private final CompUnit compUnit;

    public IrBuilder(CompUnit compUnit) {
        this.compUnit = compUnit;
    }

    // CompUnit -> {Decl} {FuncDef} MainFuncDef
    private void buildCompUnit() {

        for (Decl decl : compUnit.decls) {

        }

        for (Decl.FuncDef funcDef : compUnit.funcDefs) {

        }

        buildMainFuncDef(compUnit.mainFuncDef);
    }

    private void buildMainFuncDef(Decl.MainFuncDef mainFuncDef) {
        String name = "@main";

    }
}
