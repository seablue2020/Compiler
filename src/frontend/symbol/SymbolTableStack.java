package frontend.symbol;

import java.util.ArrayList;
import java.util.List;
import java.util.Stack;

public class SymbolTableStack {
    private final Stack<SymbolTable> scopeStack = new Stack<>();
    private final List<SymbolTable> allScopes = new ArrayList<>(); // Track all scopes created
    private int nextScopeId = 1; // Start from 1 for global scope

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

    public void define(String name, SymbolType type, ArrayList<Symbol> symbols, int line) {
        if (scopeStack.isEmpty()) {
            throw new RuntimeException("No scope to define symbol.");
        }
        int scopeId = scopeStack.peek().getScopeId();
        Symbol current = new Symbol(name, type, scopeId, symbols);
        scopeStack.peek().define(current, line);
    }
    
    public void defineBuiltin(String name, SymbolType type, ArrayList<Symbol> symbols) {
        if (scopeStack.isEmpty()) {
            throw new RuntimeException("No scope to define symbol.");
        }
        int scopeId = scopeStack.peek().getScopeId();
        Symbol current = new Symbol(name, type, scopeId, symbols);
        scopeStack.peek().defineBuiltin(current);
    }

    public Symbol resolve(String name) {
        if (scopeStack.isEmpty()) {
            return null;
        }
        return scopeStack.peek().resolve(name);
    }
    
    public int getCurrentScopeLevel() {
        return scopeStack.isEmpty() ? 0 : scopeStack.peek().getScopeId();
    }
    
    public List<Symbol> getAllSymbols() {
        List<Symbol> allSymbols = new ArrayList<>();
        for (SymbolTable scope : allScopes) {
            allSymbols.addAll(scope.getSymbolList());
        }
        return allSymbols;
    }
}
