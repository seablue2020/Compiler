package error;

public enum ErrorType {
    ILLEGAL_CHAR("a"), // 出现了'&'和'|'，应该将其当作'&&'和'||'处理

    MISS_SEIMICON("i"), // 语句末尾缺少;
    MISS_RPARENT("j"), // 语句末尾缺少)
    MISS_RBRACK("k"), // 语句末尾缺少]
    UNKNOWN("x"), // 未定义
    ;

    private final String errorType;

    ErrorType(String errorType) {
        this.errorType = errorType;
    }

    @Override
    public String toString() {
        return this.errorType;
    }
}
