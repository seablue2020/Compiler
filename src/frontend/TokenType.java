package frontend;

import java.util.HashMap;
import java.util.Map;

public enum TokenType {
    IDENTIFIER("IDENFR"),
    INTCONST("INTCON"),
    STRCONST("STRCON"),
    CONST("CONSTTK", "const"),
    INT("INTTK", "int"),
    STATIC("STATICTK", "static"),
    BREAK("BREAKTK", "break"),
    CONTINUE("CONTINUETK", "continue"),
    IF("IFTK", "if"),
    MAIN("MAINTK", "main"),
    ELSE("ELSETK", "else"),
    NOT("NOT", "!"),
    AND("AND", "&&"),
    OR("OR", "||"),
    FOR("FORTK", "for"),
    RETURN("RETURNTK", "return"),
    VOID("VOIDTK", "void"),
    PLUS("PLUS", "+"),
    MINUS("MINU", "-"),
    PRINTF("PRINTFTK", "printf"),
    MULTIPLY("MULT", "*"),
    DIVIDE("DIV", "/"),
    MOD("MOD", "%"),
    LESS("LSS", "<"),
    LESSEQ("LEQ", "<="),
    GREATER("GRE", ">"),
    GREATEREQ("GEQ", ">="),
    EQ("EQL", "=="),
    NEQ("NEQ", "!="),
    SEMI("SEMICN", ";"),
    COMMA("COMMA", ","),
    LPAREN("LPARENT", "("),
    RPAREN("RPARENT", ")"),
    LBRACKET("LBRACK", "["),
    RBRACKET("RBRACK", "]"),
    LBRACE("LBRACE", "{"),
    RBRACE("RBRACE", "}"),
    ASSIGN("ASSIGN", "="),
    EOF("EOF");


    private final String tokentype;
    private final String fixedContent;

    TokenType(String tokentype) {
        this(tokentype, null);
    }

    TokenType(String tokentype, String fixedContent) {
        this.tokentype = tokentype;
        this.fixedContent = fixedContent;
    }

    public String getTokenType() {
        return tokentype;
    }

    public String getFixedContent() {
        return fixedContent;
    }

    private static final Map<String, TokenType> keywordMap = new HashMap<>();

    static {
        for (TokenType type : values()) {
            if (type.getTokenType() != null) {
                keywordMap.put(type.fixedContent, type);
            }
        }
    }

    public static TokenType lookup(String content) {
        return keywordMap.getOrDefault(content, IDENTIFIER);
    }
}
