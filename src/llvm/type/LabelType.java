package llvm.type;

/**
 * 基本块标签类型
 * LabelType represents the type of a label in LLVM IR.
 * Labels are used as targets for branching instructions.
 */
public class LabelType extends ValueType {

    @Override
    public String toString() {
        return "label";
    }
    
    public static final LabelType LABEL = new LabelType();
}
