package frontend.symbol;

import java.util.ArrayList;

public class Symbol {
    private final String name; // 标识符名称
    private final SymbolType type;
    private final int scopeLevel; // 标识符所在作用域层次
    private final ArrayList<Symbol> symbols; // 如果是函数，则存储其参数列表，不是函数为null

    public Symbol(String name, SymbolType type, int scopeLevel, ArrayList<Symbol> symbols) {
        this.name = name;
        this.type = type;
        this.scopeLevel = scopeLevel;
        this.symbols = symbols;
    }

    public String getName() {
        return name;
    }
    
    public SymbolType getType() {
        return type;
    }
    
    public int getScopeLevel() {
        return scopeLevel;
    }
    
    public ArrayList<Symbol> getParams() {
        return symbols;
    }
    
    @Override
    public String toString() {
        return scopeLevel + " " + name + " " + type;
    }
}
