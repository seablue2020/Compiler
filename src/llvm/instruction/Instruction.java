package llvm.instruction;

import llvm.User;
import llvm.type.ValueType;
import llvm.value.BasicBlock;

public abstract class Instruction extends User {
    
    /** 指令所属的基本块 */
    protected BasicBlock parent;
    
    public Instruction() {
        super();
    }
    
    public Instruction(ValueType type, String name) {
        super(type, name);
    }
    
    public BasicBlock getParent() {
        return parent;
    }
    
    public void setParent(BasicBlock parent) {
        this.parent = parent;
    }
    
    public abstract String toString();
}
