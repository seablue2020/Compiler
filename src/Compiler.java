import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import backend.MipsBuilder;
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
import llvm.IrBuilder;
import llvm.Module;
import llvm.pass.PassManager;
import llvm.pass.Mem2RegPass;
import llvm.pass.DeadBlockEliminationPass;
import llvm.pass.LICMPass;
import llvm.pass.ConstantFoldingPass;
import llvm.pass.ConstantPropagationPass;
import llvm.pass.DeadCodeEliminationPass;
import optimizer.cse.CSEPass;

public class Compiler {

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

            // Step 3: Run semantic analysis if parsing succeeded
            SemanticAnalyzer analyzer = null;
            if (compUnit != null) {
                analyzer = new SemanticAnalyzer();
                analyzer.analyze(compUnit);
            }

            // Step 4: Check if there were any errors
            if (ErrorRecorder.hasErrors()) {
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

                FileWriter symbolWriter = new FileWriter("symbol.txt");
                symbolWriter.close();
                
                // Create empty llvm_ir.txt
                FileWriter llvmWriter = new FileWriter("llvm_ir.txt");
                llvmWriter.close();
            } else {
                // No errors - write to parser.txt
                AstPrinter printer = new AstPrinter("parser.txt");
                printer.print(compUnit);
                printer.close();

                FileWriter symbolWriter = new FileWriter("symbol.txt");
                List<Symbol> symbols = analyzer.getAllSymbols();
                for (Symbol symbol : symbols) {
                    symbolWriter.write(symbol.toString() + "\n");
                }
                symbolWriter.close();
                
                // Create empty error.txt
                FileWriter errorWriter = new FileWriter("error.txt");
                errorWriter.close();
                
                // Step 5: Generate LLVM IR
                IrBuilder irBuilder = new IrBuilder(compUnit);
                Module module = irBuilder.build();
                
                // Step 5.5: Run optimization passes
                boolean enableOptimization = true;  // 可配置开关
                if (enableOptimization) {
                    PassManager passManager = new PassManager();
                    passManager.setDebugMode(false);  // 调试模式
                    
                    // 添加优化 Pass（顺序很重要：先常数传播，后常量折叠）
                    passManager.addPass(new Mem2RegPass());  // 先做 mem2reg
                    passManager.addPass(new DeadBlockEliminationPass());  // 删除不可达块
                    passManager.addPass(new ConstantPropagationPass());  // 常数传播（需要在常量折叠之前）
                    passManager.addPass(new ConstantFoldingPass());  // 常量折叠
                    passManager.addPass(new DeadCodeEliminationPass());  // 死代码消除
                    passManager.addPass(new LICMPass());      // 循环不变代码外提
                    passManager.addPass(new CSEPass());       // 再做 CSE
                    passManager.addPass(new DeadCodeEliminationPass());  // 再次死代码消除
                    passManager.addPass(new DeadBlockEliminationPass());  // 再次删除不可达块
                    
                    // 运行所有 Pass（最多迭代 10 次直到不动点）
                    int iterations = passManager.runUntilFixpoint(module, 10);
                    System.out.println("[Optimizer] Completed in " + iterations + " iterations");
                }
                
                FileWriter llvmWriter = new FileWriter("llvm_ir.txt");
                llvmWriter.write(module.toString());
                llvmWriter.close();
                
                // 打印 CFG 信息（调试用）
                System.out.println("=== Control Flow Graph ===");
                for (llvm.value.Function func : module.functions) {
                    System.out.println(func.printCFG());
                }
                
                // Step 6: Generate MIPS code
                MipsBuilder mipsBuilder = new MipsBuilder();
                String mipsCode = mipsBuilder.emitModule(module);
                
                FileWriter mipsWriter = new FileWriter("mips.txt");
                mipsWriter.write(mipsCode);
                mipsWriter.close();
            }

        } catch (IOException e) {
            System.err.println("Error: " + e.getMessage());
            e.printStackTrace();
        }
    }
}
