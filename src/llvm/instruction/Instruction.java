package llvm.instruction;

import llvm.User;
import llvm.type.ValueType;

public abstract class Instruction extends User {
    
    public Instruction() {
        super();
    }
    
    public Instruction(ValueType type, String name) {
        super(type, name);
    }
    
    public abstract String toString();
}
