package error;

import java.util.ArrayList;
import java.util.List;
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

    public static List<Error> getErrors() {
        return new ArrayList<>(errorList.values());
    }

    public static boolean hasErrors() {
        return !errorList.isEmpty();
    }

    public static void clear() {
        errorList.clear();
    }
}
