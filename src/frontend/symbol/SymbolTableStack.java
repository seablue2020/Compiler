package frontend.symbol;

import java.util.ArrayList;
import java.util.List;
import java.util.Stack;

public class SymbolTableStack {
    private final Stack<SymbolTable> scopeStack = new Stack<>();
    private final List<SymbolTable> allScopes = new ArrayList<>(); // Track all scopes created

    public void enterScope() {
        SymbolTable parent = scopeStack.isEmpty() ? null : scopeStack.peek();
        SymbolTable newScope = new SymbolTable(parent);
        scopeStack.push(newScope);
        allScopes.add(newScope);
    }

    public void exitScope() {
        if (scopeStack.isEmpty()) {
            throw new RuntimeException("No scope to exit.");
        }
        scopeStack.pop();
    }

    public void define(String name, SymbolType type, ArrayList<Symbol> symbols, int line) {
        if (scopeStack.isEmpty()) {
            throw new RuntimeException("No scope to define symbol.");
        }
        Symbol current = new Symbol(name, type, allScopes.size(), symbols);
        scopeStack.peek().define(current, line);
    }

    public Symbol resolve(String name) {
        if (scopeStack.isEmpty()) {
            return null;
        }
        return scopeStack.peek().resolve(name);
    }
    
    public int getCurrentScopeLevel() {
        return allScopes.size();
    }
    
    public List<Symbol> getAllSymbols() {
        List<Symbol> allSymbols = new ArrayList<>();
        for (SymbolTable scope : allScopes) {
            allSymbols.addAll(scope.getSymbolList());
        }
        return allSymbols;
    }
}
