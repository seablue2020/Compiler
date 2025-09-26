package frontend;

public class Token {
    private final TokenType type;
    private final String content;
    private final int value;
    private final int lineNumber;

    public Token(TokenType type, String content, int value, int lineNumber) {
        this.type = type;
        this.content = content;
        this.value = value;
        this.lineNumber = lineNumber;
    }

    // 对于非数字常量的 Token，传入 value = 0
    public Token(TokenType type, String content, int lineNumber) {
        this(type, content, 0, lineNumber);
    }

    public TokenType getType() {
        return type;
    }

    public String getContent() {
        return content;
    }

    public int getValue() {
        return value;
    }

    public int getLineNumber() {
        return lineNumber;
    }

    @Override
    public String toString() {
        if (type == TokenType.INTCONST) {
            return String.format("%s %d", type.getTokenType(), value);
        } else {
            return String.format("%s %s", type.getTokenType(), content);
        }
    }
}
