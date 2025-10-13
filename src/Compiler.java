import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import frontend.Lexer;
import frontend.Parser;
import frontend.Token;
import frontend.TokenType;
import frontend.ast.AstPrinter;
import frontend.ast.CompUnit;

public class Compiler {

    public static void main(String[] args) {
        try {
            // Initialize the lexer with the test file
            String inputFile = "testfile.txt";
            Lexer.initWithFile(inputFile);

            // Create output files
            FileWriter parserWriter = new FileWriter("parser.txt");
            FileWriter errorWriter = new FileWriter("error.txt");

            // Step 1: Collect all tokens from lexer
            List<Token> tokens = new ArrayList<>();
            Token token;
            boolean hasLexerError = false;

            while ((token = Lexer.gettok()).getType() != TokenType.EOF) {
                if (token.getType() == null) {
                    // Lexer error
                    hasLexerError = true;
                    errorWriter.write(token.getLineNumber() + " " + "a\n");
                } else {
                    tokens.add(token);
                }
            }
            // Add EOF token
            tokens.add(token);

            // Check if there were any lexer errors
            if (Lexer.hasError()) {
                hasLexerError = true;
            }

            // Step 2: If no lexer errors, parse and print AST
            if (!hasLexerError) {
                try {
                    // Parse the tokens
                    Parser parser = new Parser(tokens);
                    CompUnit compUnit = parser.parseCompUnit();

                    // Print the AST with tokens to parser.txt
                    parserWriter.close(); // Close first so AstPrinter can open it
                    AstPrinter printer = new AstPrinter("parser.txt");
                    printer.print(compUnit);
                    printer.close();

                } catch (Exception e) {
                    // Parser error
                    System.err.println("Parse error: " + e.getMessage());
                    e.printStackTrace();
                }
            } else {
                parserWriter.close();
            }

            errorWriter.close();

        } catch (IOException e) {
            System.err.println("Error: " + e.getMessage());
            e.printStackTrace();
        }
    }
}
