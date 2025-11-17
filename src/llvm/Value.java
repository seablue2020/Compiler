package llvm;

import llvm.type.ValueType;

public class Value {
    protected ValueType type;
    // name是当前value使用的虚拟寄存器名称，如%1、%2等
    protected String name;
    
    public Value() {
    }
    
    public Value(ValueType type, String name) {
        this.type = type;
        this.name = name;
    }

    public ValueType getType() {
        return type;
    }

    public void setType(ValueType type) {
        this.type = type;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }
    
    public String getNameOrValue() {
        return name;
    }
}
