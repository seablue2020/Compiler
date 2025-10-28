package error;

public enum ErrorType {
    ILLEGAL_CHAR("a"), // 出现了'&'和'|'，应该将其当作'&&'和'||'处理
    NAME_REDEFINE("b"), // 变量重定义
    NAME_UNDEFINE("c"), // 变量未定义
    FUNC_PARAM_NUM_MISMATCH("d"), // 函数参数个数不匹配
    FUNC_PARAM_TYPE_MISMATCH("e"), // 函数参数类型不匹配
    RETURN_TYPE_MISMATCH("f"), // 返回值类型不匹配
    MISS_RETURN("g"), // 主函数缺少返回语句
    CHANGE_CONST("h"), // 尝试修改常量值
    MISS_SEIMICON("i"), // 语句末尾缺少;
    MISS_RPARENT("j"), // 语句末尾缺少)
    MISS_RBRACK("k"), // 语句末尾缺少]
    PRINTF_ARG_MISMATCH("l"), // printf参数类型不匹配
    BREAK_CONTINUE_OUTSIDE_LOOP("m"), // break或continue语句出现在循环体外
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
