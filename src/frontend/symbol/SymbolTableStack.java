package frontend.symbol;

import java.util.ArrayList;
import java.util.List;
import java.util.Stack;

public class SymbolTableStack {
    private final Stack<SymbolTable> scopeStack = new Stack<>();
    private final List<SymbolTable> allScopes = new ArrayList<>();
    private int nextScopeId = 1; // 全局作用域序号为1

    public void enterScope() {
        SymbolTable parent = scopeStack.isEmpty() ? null : scopeStack.peek();
        SymbolTable newScope = new SymbolTable(parent, nextScopeId);
        nextScopeId++;
        scopeStack.push(newScope);
        allScopes.add(newScope);
    }

    public void exitScope() {
        if (scopeStack.isEmpty()) {
            throw new RuntimeException("No scope to exit.");
        }
        scopeStack.pop();
    }

    public void define(String name, SymbolType type, ArrayList<SymbolType> symbols, int line) {
        if (scopeStack.isEmpty()) {
            throw new RuntimeException("No scope to define symbol.");
        }
        int scopeId = scopeStack.peek().getScopeId();
        Symbol current = new Symbol(name, type, scopeId, symbols);
        scopeStack.peek().define(current, line);
    }

    public void defineBuiltIn(String name, SymbolType type, ArrayList<SymbolType> symbols) {
        if (scopeStack.isEmpty()) {
            throw new RuntimeException("No scope to define built-in symbol.");
        }
        int scopeId = scopeStack.peek().getScopeId();
        Symbol builtIn = new Symbol(name, type, scopeId, symbols);
        scopeStack.peek().defineBuiltIn(builtIn);
    }

    public Symbol resolve(String name) {
        if (scopeStack.isEmpty()) {
            return null;
        }
        return scopeStack.peek().resolve(name);
    }

    public List<Symbol> getAllSymbols() {
        List<Symbol> allSymbols = new ArrayList<>();
        for (SymbolTable scope : allScopes) {
            allSymbols.addAll(scope.getSymbolList());
        }
        return allSymbols;
    }


}
