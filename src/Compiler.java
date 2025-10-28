import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import error.Error;
import error.ErrorRecorder;
import frontend.Lexer;
import frontend.Parser;
import frontend.SemanticAnalyzer;
import frontend.Token;
import frontend.TokenType;
import frontend.ast.AstPrinter;
import frontend.ast.CompUnit;
import frontend.symbol.Symbol;

public class Compiler {
    
    // Control flag for semantic output
    private static final boolean ENABLE_SEMANTIC_OUTPUT = true;

    public static void main(String[] args) {
        try {
            // Initialize the lexer with the test file
            String inputFile = "testfile.txt";
            
            // Clear any previous errors
            ErrorRecorder.clear();
            
            Lexer.initWithFile(inputFile);

            // Step 1: Collect all tokens from lexer
            List<Token> tokens = new ArrayList<>();
            Token token;

            while ((token = Lexer.gettok()).getType() != TokenType.EOF) {
                tokens.add(token);
            }
            // Add EOF token
            tokens.add(token);

            // Step 2: Always run the parser (even if there are lexer errors)
            CompUnit compUnit = null;
            try {
                Parser parser = new Parser(tokens);
                compUnit = parser.parseCompUnit();
            } catch (Exception e) {
                // Parser error - errors should have been recorded by ErrorRecorder
                System.err.println("Parse error: " + e.getMessage());
            }

            // Step 3: Run semantic analysis if parsing succeeded and no errors so far
            if (!ErrorRecorder.hasErrors() && compUnit != null) {
                SemanticAnalyzer analyzer = new SemanticAnalyzer();
                analyzer.analyze(compUnit);
                
                // Step 4: Check if there were any semantic errors
                if (ErrorRecorder.hasErrors()) {
                    // Write errors to error.txt
                    FileWriter errorWriter = new FileWriter("error.txt");
                    List<Error> errors = ErrorRecorder.getErrors();
                    for (Error error : errors) {
                        errorWriter.write(error.toString() + "\n");
                    }
                    errorWriter.close();
                    
                    // Create empty parser.txt and symbol.txt
                    FileWriter parserWriter = new FileWriter("parser.txt");
                    parserWriter.close();
                    
                    if (ENABLE_SEMANTIC_OUTPUT) {
                        FileWriter symbolWriter = new FileWriter("symbol.txt");
                        symbolWriter.close();
                    }
                } else {
                    // No errors - write symbol table and AST
                    if (ENABLE_SEMANTIC_OUTPUT) {
                        FileWriter symbolWriter = new FileWriter("symbol.txt");
                        List<Symbol> symbols = analyzer.getAllSymbols();
                        for (Symbol symbol : symbols) {
                            symbolWriter.write(symbol.toString() + "\n");
                        }
                        symbolWriter.close();
                    }
                    
                    // Write AST to parser.txt
                    AstPrinter printer = new AstPrinter("parser.txt");
                    printer.print(compUnit);
                    printer.close();
                    
                    // Create empty error.txt
                    FileWriter errorWriter = new FileWriter("error.txt");
                    errorWriter.close();
                }
            } else if (ErrorRecorder.hasErrors()) {
                // Write errors to error.txt
                FileWriter errorWriter = new FileWriter("error.txt");
                List<Error> errors = ErrorRecorder.getErrors();
                for (Error error : errors) {
                    errorWriter.write(error.toString() + "\n");
                }
                errorWriter.close();
                
                // Create empty parser.txt
                FileWriter parserWriter = new FileWriter("parser.txt");
                parserWriter.close();
                
                if (ENABLE_SEMANTIC_OUTPUT) {
                    FileWriter symbolWriter = new FileWriter("symbol.txt");
                    symbolWriter.close();
                }
            } else {
                // No compUnit but no errors (shouldn't happen)
                FileWriter errorWriter = new FileWriter("error.txt");
                errorWriter.close();
                
                FileWriter parserWriter = new FileWriter("parser.txt");
                parserWriter.close();
                
                if (ENABLE_SEMANTIC_OUTPUT) {
                    FileWriter symbolWriter = new FileWriter("symbol.txt");
                    symbolWriter.close();
                }
            }

        } catch (IOException e) {
            System.err.println("Error: " + e.getMessage());
            e.printStackTrace();
        }
    }
}
