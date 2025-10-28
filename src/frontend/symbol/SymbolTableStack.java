package frontend.symbol;

import java.util.ArrayList;
import java.util.Stack;

public class SymbolTableStack {
    private final Stack<SymbolTable> scopeStack = new Stack<>();

    public void enterScope() {
        SymbolTable parent = scopeStack.isEmpty() ? null : scopeStack.peek();
        scopeStack.push(new SymbolTable(parent));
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
        Symbol current = new Symbol(name, type, scopeStack.size(), symbols);
        scopeStack.peek().define(current, line);
    }

    public Symbol resolve(String name) {
        if (scopeStack.isEmpty()) {
            return null;
        }
        return scopeStack.peek().resolve(name);
    }
}
