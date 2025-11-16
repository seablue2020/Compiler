package llvm.value;

import llvm.Value;
import llvm.type.ValueType;

public class Argument extends Value {
    private final int index;

    public Argument(ValueType type, String name, int index) {
        super(type, name);
        this.index = index;
    }

    public int getIndex() {
        return index;
    }

    @Override
    public String toString() {
        return type.toString() + " " + name;
    }
}
