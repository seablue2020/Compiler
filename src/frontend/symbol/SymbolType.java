package frontend.symbol;

public enum SymbolType {
    INT("Int"),
    INT_ARRAY("IntArray"),

    CONST_INT("ConstInt"),
    CONST_INT_ARRAY("ConstIntArray"),

    STATIC_INT("StaticInt"),
    STATIC_INT_ARRAY("StaticIntArray"),

    VOID_FUNCTION("VoidFunc"),
    INT_FUNCTION("IntFunc"),

    UNDEFINED("Undefined")
    ;

    private final String symbolname;
    SymbolType(String symbolName) {
        this.symbolname = symbolName;
    }
    
    @Override
    public String toString() {
        return symbolname;
    }
}
