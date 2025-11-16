package llvm.type;

/**
 * 空类型，用于填充无类型函数、alloca指令等
 */
public class VoidType {

    @Override
    public String toString() {
        return "void";
    }
}
