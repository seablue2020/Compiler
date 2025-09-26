import java.io.FileWriter;
import java.io.IOException;
import frontend.Lexer;
import frontend.Token;
import frontend.TokenType;

public class Compiler {

    public static void main(String[] args) {
        try {
            // Initialize the lexer with the test file
            String inputFile = "testfile.txt";
            Lexer.initWithFile(inputFile);

            // Create output files
            FileWriter lexerWriter = new FileWriter("lexer.txt");
            FileWriter errorWriter = new FileWriter("error.txt");

            // Set the error writer for the lexer
            Lexer.setErrorWriter(errorWriter);

            // Process tokens
            Token token;
            StringBuilder lexerOutput = new StringBuilder();

            while ((token = Lexer.gettok()).getType() != TokenType.EOF) {
                // Check for errors in the token itself
                if (token.getType() == null) {
                    // This is an error token (unexpected character)
                    errorWriter.write("Error at line " + token.getLineNumber() + ": Unexpected character '" + token.getContent() + "'\n");
                } else {
                    // Add token to lexer output
                    lexerOutput.append(token.toString()).append("\n");
                }
            }

            // Check if there were any errors
            boolean hasError = Lexer.hasError();

            // Write output to appropriate file
            if (hasError) {
                //System.out.println("Compilation failed. Errors written to error.txt");
            } else {
                // If no errors, write to lexer.txt
                lexerWriter.write(lexerOutput.toString());
                // System.out.println("Compilation successful. Output written to lexer.txt");
            }

            // Close the writers
            lexerWriter.close();
            errorWriter.close();

        } catch (IOException e) {
            System.err.println("Error: " + e.getMessage());
        }
    }
}
