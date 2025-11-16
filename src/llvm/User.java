package llvm;

import llvm.type.ValueType;
import java.util.ArrayList;
import java.util.List;

public class User extends Value {
    protected List<Value> operands = new ArrayList<>();
    
    public User() {
        super();
    }
    
    public User(ValueType type, String name) {
        super(type, name);
    }
    
    public void addOperand(Value value) {
        operands.add(value);
    }
    
    public List<Value> getOperands() {
        return operands;
    }
    
    public Value getOperand(int index) {
        return operands.get(index);
    }
}
