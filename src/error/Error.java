package error;

public class Error {
    private final ErrorType errorType;
    private final int lineNumber;

    public Error(ErrorType errorType, int lineNumber) {
        this.errorType = errorType;
        this.lineNumber = lineNumber;
    }

    public int getLineNumber() {
        return this.lineNumber;
    }

    @Override
    public String toString() {
        return this.lineNumber + " " + this.errorType;
    }
}
