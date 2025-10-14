package error;

import java.util.TreeMap;

public class ErrorRecorder {
    private static final TreeMap<Integer, Error> errorList = new TreeMap<>();
    private static boolean recordError = true;

    public static void addError(Error error) {
        if (recordError) {
            if (!errorList.containsKey(error.getLineNumber())) {
                errorList.put(error.getLineNumber(), error);
            }
        }
    }
}
