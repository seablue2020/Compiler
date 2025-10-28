package frontend.symbol;

import error.Error;
import error.ErrorRecorder;
import error.ErrorType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class SymbolTable {
    private final Map<String, Symbol> symbolTable = new HashMap<>();
    private final List<Symbol> symbolList = new ArrayList<>(); // Maintain insertion order
    private final SymbolTable parent;
    private final int scopeId; // The ID of this scope

    public SymbolTable(SymbolTable parent, int scopeId) {
        this.parent = parent;
        this.scopeId = scopeId;
    }

    public void define(Symbol symbol, int line) {
        if (symbolTable.containsKey(symbol.getName())) {
            // 名字重定义
            ErrorRecorder.addError(new Error(ErrorType.NAME_REDEFINE, line));
        } else {
            symbolTable.put(symbol.getName(), symbol);
            symbolList.add(symbol);
        }
    }
    
    // Define without adding to output list (for built-in functions)
    public void defineBuiltin(Symbol symbol) {
        symbolTable.put(symbol.getName(), symbol);
        // Don't add to symbolList
    }

    // 向上查找符号
    public Symbol resolve(String name) {
        Symbol symbol = symbolTable.get(name);
        if (symbol != null) {
            return symbol;
        } else if (parent != null) {
            return parent.resolve(name);
        } else {
            return null;
        }
    }
    
    public List<Symbol> getSymbolList() {
        return symbolList;
    }
    
    public int getScopeId() {
        return scopeId;
    }
}
