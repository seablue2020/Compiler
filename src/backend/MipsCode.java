package backend;

/**
 * MIPS代码生成辅助类
 * 用于构建和输出MIPS汇编代码
 */
public class MipsCode {
    private final StringBuilder sb = new StringBuilder();

    /**
     * 输出一行代码（带缩进）
     */
    public void emitLine(String line) {
        sb.append("    ").append(line).append("\n");
    }

    /**
     * 输出一行代码（无缩进）
     */
    public void emitRaw(String line) {
        sb.append(line).append("\n");
    }

    /**
     * 输出注释
     */
    public void emitComment(String comment) {
        sb.append("    # ").append(comment).append("\n");
    }

    /**
     * 输出标签
     */
    public void emitLabel(String label) {
        sb.append(label).append(":\n");
    }

    /**
     * 输出伪指令（如.data, .text等）
     */
    public void emitDirective(String directive) {
        sb.append(directive).append("\n");
    }

    /**
     * 输出空行
     */
    public void emitNewLine() {
        sb.append("\n");
    }

    @Override
    public String toString() {
        return sb.toString();
    }
}
