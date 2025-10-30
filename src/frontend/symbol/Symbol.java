package frontend.symbol;

import java.util.ArrayList;

public class Symbol {
    private final String name; // 标识符名称
    private final SymbolType type;
    private final int scopeLevel; // 标识符所在作用域层次
    private final ArrayList<SymbolType> paramTypes; // 如果是函数，则存储其参数列表，不是函数为null

    public Symbol(String name, SymbolType type, int scopeLevel, ArrayList<SymbolType> paramTypes) {
        this.name = name;
        this.type = type;
        this.scopeLevel = scopeLevel;
        this.paramTypes = paramTypes;
    }

    public String getName() {
        return name;
    }

    public SymbolType getType() {
        return type;
    }

    public ArrayList<SymbolType> getParams() {
        return paramTypes;
    }

    @Override
    public String toString() {
        return scopeLevel + " " + name + " " + type.getSymbolName();
    }
}
