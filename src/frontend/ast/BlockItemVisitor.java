package frontend.ast;

public interface BlockItemVisitor<R> {
    R visitDecl(Decl decl);
    R visitStmt(Stmt stmt);
}
