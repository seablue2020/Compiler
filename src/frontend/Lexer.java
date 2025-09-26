package frontend;

import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.io.InputStreamReader;

public class Lexer {
    //===----------------------------------------------------------------------===//
    // Tokens
    //===----------------------------------------------------------------------===//

    private static String identifierStr; // Filled in if tok_identifier
    private static int numVal;        // Filled in if tok_number

    private static BufferedReader reader =
            new BufferedReader(new InputStreamReader(System.in));

    private static int lastChar = ' ';
    private static int lineNumber = 0;

    // Initialize the lexer with a file
    public static void initWithFile(String filePath) throws IOException {
        reader = new BufferedReader(new FileReader(filePath));
        lastChar = ' ';
        lineNumber = 1;
    }

    /// gettok - Return the next token from standard input.
    public static Token gettok() throws IOException {
        // Skip any whitespace
        while (Character.isWhitespace(lastChar)) {
            if (lastChar == '\n') {
                lineNumber++;
            }
            lastChar = reader.read();
        }

        if (Character.isLetter(lastChar) || lastChar == '_') { // identifier: [_a-zA-Z][_a-zA-Z0-9]*
            StringBuilder sb = new StringBuilder();
            sb.append((char) lastChar);

            while (true) {
                int c = reader.read();
                if (c == -1) { // 读到了eof
                    lastChar = -1;
                    break;
                }
                if (c == '\n') {
                    lineNumber++;
                }
                if (Character.isLetterOrDigit(c) || c == '_') {
                    sb.append((char) c);
                    lastChar = c;
                } else {
                    lastChar = c;
                    break;
                }
            }
            identifierStr = sb.toString();
            return new Token(TokenType.lookup(identifierStr), identifierStr, 0, lineNumber);
        }

        if (Character.isDigit(lastChar)) { // Number: [0-9]+
            StringBuilder sb = new StringBuilder();
            do {
                sb.append((char) lastChar);
                lastChar = reader.read();
                if (lastChar == '\n') {
                    lineNumber++;
                }
            } while (lastChar != -1 && Character.isDigit(lastChar));

            numVal = Integer.parseInt(sb.toString());
            return new Token(TokenType.INTCONST, null, numVal, lineNumber);
        }

        if (lastChar == '/') {
            // Check for comments
            lastChar = reader.read();
            if (lastChar == '/') {
                // Single-line comment
                do {
                    lastChar = reader.read();
                } while (lastChar != -1 && lastChar != '\n' && lastChar != '\r');

                if (lastChar == '\n') {
                    lineNumber++;
                }

                if (lastChar != -1)
                    return gettok();
            } else if (lastChar == '*') {
                // Multi-line comment
                int prevChar = 0;
                while (true) {
                    lastChar = reader.read();
                    if (lastChar == -1) {
                        break; // EOF in comment
                    }
                    if (lastChar == '\n') {
                        lineNumber++;
                    }
                    if (prevChar == '*' && lastChar == '/') {
                        lastChar = reader.read(); // Read the next character after */
                        if (lastChar == '\n') {
                            lineNumber++;
                        }
                        break;
                    }
                    prevChar = lastChar;
                }

                if (lastChar != -1)
                    return gettok();
            } else {
                // Not a comment, just a division operator
                return new Token(TokenType.DIVIDE, "/", lineNumber);
            }
        }

        if (lastChar == '<') {
            lastChar = reader.read();
            if (lastChar == '=') {
                lastChar = reader.read();
                return new Token(TokenType.LESSEQ, "<=", lineNumber);
            } else {
                return new Token(TokenType.LESS, "<", lineNumber);
            }
        }

        if (lastChar == '>') {
            lastChar = reader.read();
            if (lastChar == '=') {
                lastChar = reader.read();
                return new Token(TokenType.GREATEREQ, ">=", lineNumber);
            } else {
                return new Token(TokenType.GREATER, ">", lineNumber);
            }
        }

        if (lastChar == '!') {
            lastChar = reader.read();
            if (lastChar == '=') {
                lastChar = reader.read();
                return new Token(TokenType.NEQ, "!=", lineNumber);
            } else {
                return new Token(TokenType.NOT, "!", lineNumber);
            }
        }

        if (lastChar == '=') {
            lastChar = reader.read();
            if (lastChar == '=') {
                lastChar = reader.read();
                return new Token(TokenType.EQ, "==", lineNumber);
            } else {
                return new Token(TokenType.ASSIGN, "=", lineNumber);
            }
        }

        if (lastChar == '&') {
            lastChar = reader.read();
            if (lastChar == '&') {
                lastChar = reader.read();
                return new Token(TokenType.AND, "&&", lineNumber);
            } else {
                error(lineNumber);
                return new Token(TokenType.AND, "&&", lineNumber);
            }
        }

        if (lastChar == '|') {
            lastChar = reader.read();
            if (lastChar == '|') {
                lastChar = reader.read();
                return new Token(TokenType.OR, "||", lineNumber);
            } else {
                error(lineNumber);
                return new Token(TokenType.OR, "||", lineNumber);
            }
        }

        if (lastChar == '"') {
            StringBuilder sb = new StringBuilder();
            sb.append((char) lastChar);
            do {
                lastChar = reader.read();
                if (lastChar == '\n') {
                    lineNumber++;
                }
                sb.append((char)lastChar);
            } while (lastChar != '"');
            lastChar = reader.read();
            return new Token(TokenType.STRCONST, sb.toString(), lineNumber);
        }

        // Check for end of file. Don't eat the EOF.
        if (lastChar == -1) {
            return new Token(TokenType.EOF, null, lineNumber);
        }

        // Otherwise, just return the character as its ASCII value.
        int thisChar = lastChar;
        lastChar = reader.read();
        return new Token(TokenType.lookup(String.valueOf((char) thisChar)), String.valueOf((char)thisChar), thisChar, lineNumber);
    }

    // Getters for identifier and number
    public static String getIdentifierStr() {
        return identifierStr;
    }

    public static double getNumVal() {
        return numVal;
    }

    private static boolean hasError = false;
    private static java.io.FileWriter errorWriter = null;

    public static void setErrorWriter(java.io.FileWriter writer) {
        errorWriter = writer;
    }

    public static boolean hasError() {
        return hasError;
    }

    public static void error(int lineNumber) {
        hasError = true;
        try {
            if (errorWriter != null) {
                errorWriter.write(lineNumber + " a\n");
            } else {
                System.out.println(lineNumber + " a");
            }
        } catch (java.io.IOException e) {
            System.err.println("Error writing to error file: " + e.getMessage());
        }
    }

}
