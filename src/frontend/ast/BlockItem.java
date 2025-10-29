package frontend.ast;

// BlockItem → Decl | Stmt
public interface BlockItem {
    <R> R accept(BlockItemVisitor<R> visitor);

    /**
     * Creates a BlockItem from a declaration.
     */
    static BlockItem fromDecl(Decl decl) {
        return new DeclBlockItem(decl);
    }

    /**
     * Creates a BlockItem from a statement.
     */
    static BlockItem fromStmt(Stmt stmt) {
        return new StmtBlockItem(stmt);
    }

    default boolean isDecl() {
        return this instanceof DeclBlockItem;
    }

    default boolean isStmt() {
        return this instanceof StmtBlockItem;
    }

    default Decl getDecl() {
        if (this instanceof DeclBlockItem declItem) {
            return declItem.decl;
        }
        throw new IllegalStateException("Not a DeclBlockItem");
    }

    default Stmt getStmt() {
        if (this instanceof StmtBlockItem stmtItem) {
            return stmtItem.stmt;
        }
        throw new IllegalStateException("Not a StmtBlockItem");
    }
}

interface BlockItemVisitor<R> {
    R visitDecl(Decl decl);
    R visitStmt(Stmt stmt);
}

class DeclBlockItem implements BlockItem {
    final Decl decl;

    public DeclBlockItem(Decl decl) {
        this.decl = decl;
    }

    @Override
    public <R> R accept(BlockItemVisitor<R> visitor) {
        return visitor.visitDecl(decl);
    }
}

class StmtBlockItem implements BlockItem {
    final Stmt stmt;

    public StmtBlockItem(Stmt stmt) {
        this.stmt = stmt;
    }

    @Override
    public <R> R accept(BlockItemVisitor<R> visitor) {
        return visitor.visitStmt(stmt);
    }
}
