package frontend;


import error.Error;
import error.ErrorRecorder;
import error.ErrorType;
import frontend.ast.BlockItem;
import frontend.ast.CompUnit;
import frontend.ast.Decl;
import frontend.ast.Decl.ConstDecl;
import frontend.ast.Decl.MainFuncDef;
import frontend.ast.Decl.VarDecl;
import frontend.ast.Expr;
import frontend.ast.Expr.InitVal;
import frontend.ast.Expr.LAndExp;
import frontend.ast.Expr.LOrExp;
import frontend.ast.Expr.LVal;
import frontend.ast.Stmt;

import java.util.ArrayList;
import java.util.List;

public class Parser {
    private final List<Token> tokens;
    private int current = 0;

    public Parser(List<Token> tokens) {
        this.tokens = tokens;
    }

    /**
     * 工具函数
     * @return
     */
    private Token peek() {
        return tokens.get(current);
    }

    private Token peekNext() {
        if (current < tokens.size() - 1) {
            return tokens.get(current + 1);
        }
        return tokens.get(current);
    }

    private boolean isAtEnd() {
        return peek().getType() == TokenType.EOF;
    }

    // 消耗当前的token, 并且返回它
    private Token advance() {
        if (!isAtEnd()) {
            current++;
        }
        return previous();
    }

    private Token previous() {
        return tokens.get(current - 1);
    }

    // checks to see if the current token has any of the given types.
    private boolean match(TokenType... types) {
        for (TokenType type : types) {
            if (check(type)) {
                advance(); // match会消耗当前token,如果匹配成功的话
                return true;
            }
        }
        return false;
    }

    private boolean check(TokenType type) {
        return type == peek().getType();
    }

    private boolean checkNext(TokenType type) {
        return type == peekNext().getType();
    }

    // 处理i, j, k类错误
    private void consume(TokenType type) {
        if (check(type)) {
            advance();
        } else {
            switch (type) {
                case SEMI -> ErrorRecorder.addError(new Error(ErrorType.MISS_SEIMICON, previous().getLineNumber()));
                case RPAREN -> ErrorRecorder.addError(new Error(ErrorType.MISS_RPARENT, previous().getLineNumber()));
                case RBRACKET -> ErrorRecorder.addError(new Error(ErrorType.MISS_RBRACK, previous().getLineNumber()));
                default -> ErrorRecorder.addError(new Error(ErrorType.UNKNOWN, previous().getLineNumber()));
            }
        }
    }


    /**
     * 正式parser的部分
     */

    // 编译单元
    // CompUnit -> {Decl} {FuncDef} MainFuncDef
    public CompUnit parseCompUnit() {
        List <Decl> decls = new ArrayList<>();
        List <Decl.FuncDef> funcDefs = new ArrayList<>();

        // 解析全局声明(const/var)
        while (check(TokenType.CONST) ||
                (check(TokenType.INT) && !checkMainFunc()) ||
                (check(TokenType.STATIC))
        ) {
            if (check(TokenType.CONST) ||
                    (check(TokenType.STATIC)) && checkNext(TokenType.INT)) {
                decls.add(parseDecl());
            } else if (check(TokenType.INT) && !checkMainFunc()) {
                if (isFuncDef()) {
                    break;
                } else {
                    decls.add(parseDecl());
                }
            }
        }

        // 解析函数定义
        while((check(TokenType.INT) || check(TokenType.VOID)) && !checkMainFunc()) {
            funcDefs.add(parseFuncDef());
        }

        // 解析主函数
        MainFuncDef mainFuncDef = parseMainFuncDef();

        return new CompUnit(decls, funcDefs, mainFuncDef);
    }

    private boolean checkMainFunc() {
        return check(TokenType.INT) && checkNext(TokenType.MAIN);
    }

    private boolean isFuncDef() {
        // (int/void identifier '(')
        int saved = current;
        if (match(TokenType.INT, TokenType.VOID)) {
            if (check(TokenType.IDENTIFIER) && checkNext(TokenType.LPAREN)) {
                current = saved;
                return true;
            }
        }
        current = saved;
        return false;
    }

    // ==================== 声明 ====================
    // Decl → ConstDecl | VarDecl
    private Decl parseDecl() {
        if (match(TokenType.CONST)) {
            return parseConstDecl();
        } else {
            return parseVarDecl();
        }
    }

    private ConstDecl parseConstDecl() {
        // ConstDecl → 'const' BType ConstDef { ',' ConstDef } ';'
        Token btype = advance(); // 'int'
        List<Decl.ConstDef> constDefs = new ArrayList<>();
        constDefs.add(parseConstDef());
        while (match(TokenType.COMMA)) {
            constDefs.add(parseConstDef());
        }
        consume(TokenType.SEMI);
        return new Decl.ConstDecl(btype, constDefs);
    }

    // ConstDef → Ident [ '[' ConstExp ']' ] '=' ConstInitVal
    private Decl.ConstDef parseConstDef() {
        Token identifier = advance(); // 标识符
        Expr.ConstExp arraySize = null;
        if (match(TokenType.LBRACKET)) {
            arraySize = parseConstExp();
            consume(TokenType.RBRACKET);
        }
        match(TokenType.ASSIGN);
        Expr.ConstInitVal constInitVal = parseConstInitVal();
        return new Decl.ConstDef(identifier, arraySize, constInitVal);
    }

    // ConstInitVal → ConstExp | '{' [ ConstExp { ',' ConstExp } ] '}'
    private Expr.ConstInitVal parseConstInitVal() {
        if (match(TokenType.LBRACE)) {
            List<Expr.ConstExp> constExps = new ArrayList<>();
            if (!check(TokenType.RBRACE)) {
                constExps.add(parseConstExp());
                while (match(TokenType.COMMA)) {
                    constExps.add(parseConstExp());
                }
            }
            match(TokenType.RBRACE);
            return new Expr.ConstInitVal(constExps);
        } else {
            Expr.ConstExp constExp = parseConstExp();
            return new Expr.ConstInitVal(constExp);
        }
    }

    // VarDecl → [ 'static' ] BType VarDef { ',' VarDef } ';'
    private VarDecl parseVarDecl() {
        boolean isStatic = match(TokenType.STATIC);
        Token btype = advance(); // 'int'
        List<Decl.VarDef> varDefs = new ArrayList<>();
        varDefs.add(parseVarDef());
        while (match(TokenType.COMMA)) {
            varDefs.add(parseVarDef());
        }
        consume(TokenType.SEMI);
        return new Decl.VarDecl(isStatic, btype, varDefs);
    }

    // VarDef → Ident [ '[' ConstExp ']' ] | Ident [ '[' ConstExp ']' ] '=' InitVal
    private Decl.VarDef parseVarDef() {
        Token identifier = advance(); // 标识符
        Expr.ConstExp arraySize = null;
        if (match(TokenType.LBRACKET)) {
            arraySize = parseConstExp();
            consume(TokenType.RBRACKET);
        }

        Expr.InitVal initVal = null;
        if (match(TokenType.ASSIGN)) {
            initVal = parseInitVal();
        }

        return new Decl.VarDef(identifier, arraySize, initVal);
    }

    // InitVal → Exp | '{' [ Exp { ',' Exp } ] '}'
    private Expr.InitVal parseInitVal() {
        if (match(TokenType.LBRACE)) {
            List<Expr.Exp> exps = new ArrayList<>();
            if (!check(TokenType.RBRACE)) {
                exps.add(parseExp());
                while (match(TokenType.COMMA)) {
                    exps.add(parseExp());
                }
            }

            match(TokenType.RBRACE);
            return new Expr.InitVal(exps);
        } else {
            return new InitVal(parseExp());
        }
    }

    // ==================== 函数定义 ====================
    // FuncDef → FuncType Ident '(' [FuncFParams] ')' Block
    private Decl.FuncDef parseFuncDef() {
        Token funcType = advance(); // void 或 int
        Token identifier = advance(); // 标识符
        match(TokenType.LPAREN); // '('

        Decl.FuncFParams params = null;
        if (!check(TokenType.RPAREN) && check(TokenType.INT)) {
            params = parseFuncFParams();
        }

        consume(TokenType.RPAREN); // ')'
        Stmt.Block block = parseBlock();

        return new Decl.FuncDef(funcType, identifier, params, block);
    }

    // MainFuncDef → 'int' 'main' '(' ')' Block
    private Decl.MainFuncDef parseMainFuncDef() {
        match(TokenType.INT);
        match(TokenType.MAIN);
        match(TokenType.LPAREN);
        consume(TokenType.RPAREN);
        Stmt.Block block = parseBlock();
        return new Decl.MainFuncDef(block);
    }

    // FuncFParams → FuncFParam { ',' FuncFParam }
    private Decl.FuncFParams parseFuncFParams() {
        List<Decl.FuncFParam> funcFParams = new ArrayList<>();
        funcFParams.add(parseFuncFParam());
        while (match(TokenType.COMMA)) {
            funcFParams.add(parseFuncFParam());
        }
        return new Decl.FuncFParams(funcFParams);
    }

    // FuncFParam → BType Ident [ '[' ']' ]
    private Decl.FuncFParam parseFuncFParam() {
        Token btype = advance(); // 'int'
        Token identifier = advance(); // 标识符
        boolean isArray = false;
        if (match(TokenType.LBRACKET)) {
            consume(TokenType.RBRACKET);
            isArray = true;
        }
        return new Decl.FuncFParam(btype, identifier, isArray);
    }

    // ==================== 语句 ====================
    // Block → '{' { BlockItem } '}'
    private Stmt.Block parseBlock() {
        match(TokenType.LBRACE);
        List<BlockItem> items = new ArrayList<>();
        while (!check(TokenType.RBRACE) && !isAtEnd()) {
            items.add(parseBlockItem());
        }
        match(TokenType.RBRACE);
        Token rightBrace = previous();
        return new Stmt.Block(items, rightBrace);
    }

    // BlockItem → Decl | Stmt
    private BlockItem parseBlockItem() {
        if (check(TokenType.CONST) ||
                (check(TokenType.INT) && !isFuncCall()) ||
                (check(TokenType.STATIC))) {
            return BlockItem.fromDecl(parseDecl());
        } else {
            return BlockItem.fromStmt(parseStmt());
        }
    }

    private boolean isFuncCall() {
        int saved = current;
        if (check(TokenType.IDENTIFIER) && checkNext(TokenType.LPAREN)) {
            current = saved;
            return true;
        }
        current = saved;
        return false;
    }

    // 语句
    // Stmt →
    // LVal '=' Exp ';' |
    // [Exp] ';' |
    // Block |
    // 'if' '(' Cond ')' Stmt [ 'else' Stmt ] |
    // 'for' '(' [ForStmt] ';' [Cond] ';' [ForStmt] ')' Stmt |
    // 'break' ';' |
    // 'continue' ';' |
    // 'return' [Exp] ';' |
    // 'printf' '(' FormatString { ',' Exp } ')' ';'
    private Stmt parseStmt() {
        // Block
        if (check(TokenType.LBRACE)) {
            return parseBlock();
        }
        // if
        if (match(TokenType.IF)) {
            return parseIf();
        }
        // for
        if (match(TokenType.FOR)) {
            return parseFor();
        }
        // break
        if (match(TokenType.BREAK)) {
            Token breakToken = previous();
            consume(TokenType.SEMI);
            return new Stmt.Break(breakToken);
        }
        // continue
        if (match(TokenType.CONTINUE)) {
            Token continueToken = previous();
            consume(TokenType.SEMI);
            return new Stmt.Continue(continueToken);
        }
        // return [Exp] ';'
        if (match(TokenType.RETURN)) {
            Expr.Exp exp = null;
            if (!check(TokenType.SEMI)) {
                exp = parseExp();
            }
            Token returnToken = previous();
            consume(TokenType.SEMI);
            return new Stmt.Return(exp, returnToken);
        }
        // printf '(' FormatString { ',' Exp } ')' ';'
        if (match(TokenType.PRINTF)) {
            return parsePrintfStmt();
        }

        // 尝试区分赋值语句和表达式语句
        // LVal '=' Exp ';' | [Exp] ';'
        if (check(TokenType.IDENTIFIER)) {
            // 向前看，判断是否是赋值语句的模式
            if (isAssignmentStmt()) {
                LVal lval = parseLVal();
                match(TokenType.ASSIGN);
                Expr.Exp exp = parseExp();
                consume(TokenType.SEMI);
                return new Stmt.Assignment(lval, exp);
            }
        }

        // [Exp] ';'
        Expr.Exp exp = null;
        if (!check(TokenType.SEMI)) {
            exp = parseExp();
        }
        consume(TokenType.SEMI);
        return new Stmt.ExprStmt(exp);
    }

    // 辅助方法：判断是否是赋值语句
    private boolean isAssignmentStmt() {
        int lookahead = current;

        // 跳过 Ident
        if (lookahead < tokens.size()
                && tokens.get(lookahead).getType() == TokenType.IDENTIFIER) {
            lookahead++;

            // 检查是否有数组下标 '[' Exp ']'
            if (lookahead < tokens.size()
                    && tokens.get(lookahead).getType() == TokenType.LBRACKET) {
                lookahead++;
                // 需要跳过整个表达式，找到匹配的 ']'
                int bracketDepth = 1;
                while (lookahead < tokens.size() && bracketDepth > 0) {
                    if (tokens.get(lookahead).getType() == TokenType.LBRACKET) {
                        bracketDepth++;
                    } else if (tokens.get(lookahead).getType() == TokenType.RBRACKET) {
                        bracketDepth--;
                    }
                    lookahead++;
                }
            }

            // 检查下一个 token 是否是 '='
            if (lookahead < tokens.size()
                    && tokens.get(lookahead).getType() == TokenType.ASSIGN) {
                return true;
            }
        }

        return false;
    }

    // 'if' '(' Cond ')' Stmt [ 'else' Stmt ]
    private Stmt.If parseIf() {
        match(TokenType.LPAREN);
        Expr.Cond condition = parseCond();
        consume(TokenType.RPAREN);
        Stmt thenStmt = parseStmt();
        Stmt elseStmt = null;
        if (match(TokenType.ELSE)) {
            elseStmt = parseStmt();
        }
        return new Stmt.If(condition, thenStmt, elseStmt);
    }

    // 'for' '(' [ForStmt] ';' [Cond] ';' [ForStmt] ')' Stmt
    private Stmt.For parseFor() {
        match(TokenType.LPAREN);
        Stmt.Forstmt init = null;
        if (!check(TokenType.SEMI)) {
            init = parseForStmt();
        }
        consume(TokenType.SEMI);
        Expr.Cond condition = null;
        if (!check(TokenType.SEMI)) {
            condition = parseCond();
        }
        consume(TokenType.SEMI);
        Stmt.Forstmt updateStmt = null;
        if (!check(TokenType.RPAREN)) {
            updateStmt = parseForStmt();
        }
        consume(TokenType.RPAREN);
        Stmt body = parseStmt();
        return new Stmt.For(init, condition, updateStmt, body);
    }

    // ForStmt → LVal '=' Exp { ',' LVal '=' Exp }
    private Stmt.Forstmt parseForStmt() {
        List<Expr.LVal> lvals = new ArrayList<>();
        List<Expr.Exp> exps = new ArrayList<>();
        lvals.add(parseLVal());
        match(TokenType.ASSIGN);
        exps.add(parseExp());
        while (match(TokenType.COMMA)) {
            lvals.add(parseLVal());
            match(TokenType.ASSIGN);
            exps.add(parseExp());
        }
        return new Stmt.Forstmt(lvals, exps);
    }

    // 'printf' '(' FormatString { ',' Exp } ')' ';'
    private Stmt.Printf parsePrintfStmt() {
        match(TokenType.LPAREN);
        Token formatString = advance(); // FormatString
        List<Expr.Exp> exps = new ArrayList<>();
        while (match(TokenType.COMMA)) {
            exps.add(parseExp());
        }
        consume(TokenType.RPAREN);
        consume(TokenType.SEMI);
        return new Stmt.Printf(formatString, exps);
    }

    // ==================== 表达式 ====================
    // Exp → AddExp
    private Expr.Exp parseExp() {
        Expr.AddExp addExp = parseAddExp();
        return new Expr.Exp(addExp);
    }

    // ConstExp → AddExp
    private Expr.ConstExp parseConstExp() {
        Expr.AddExp addExp = parseAddExp();
        return new Expr.ConstExp(addExp);
    }

    // Cond → LOrExp
    private Expr.Cond parseCond() {
        Expr.LOrExp lorExp = parseLOrExp();
        return new Expr.Cond(lorExp);
    }

    // LOrExp → LAndExp { '||' LAndExp }
    private Expr.LOrExp parseLOrExp() {
        List<Expr.LAndExp> landExps = new ArrayList<>();
        landExps.add(parseLAndExp());

        while (match(TokenType.OR)) {
            landExps.add(parseLAndExp());
        }

        return new LOrExp(landExps);
    }

    // LAndExp → EqExp { '&&' EqExp }
    private Expr.LAndExp parseLAndExp() {
        List<Expr.EqExp> eqExps = new ArrayList<>();
        eqExps.add(parseEqExp());

        while (match(TokenType.AND)) {
            eqExps.add(parseEqExp());
        }
        return new LAndExp(eqExps);
    }

    // EqExp → RelExp { ('==' | '!=') RelExp }
    private Expr.EqExp parseEqExp() {
        List<Expr.RelExp> relExps = new ArrayList<>();
        List<Token> operators = new ArrayList<>();
        relExps.add(parseRelExp());
        while (match(TokenType.EQ, TokenType.NEQ)) {
            operators.add(previous());
            relExps.add(parseRelExp());
        }
        return new Expr.EqExp(relExps, operators);
    }

    // RelExp → AddExp { ('<' | '>' | '<=' | '>=') AddExp }
    private Expr.RelExp parseRelExp() {
        List<Expr.AddExp> addExps = new ArrayList<>();
        List<Token> operators = new ArrayList<>();
        addExps.add(parseAddExp());
        while (match(TokenType.LESS, TokenType.GREATER,
                    TokenType.LESSEQ, TokenType.GREATEREQ)) {
            operators.add(previous());
            addExps.add(parseAddExp());
        }
        return new Expr.RelExp(addExps, operators);
    }

    // AddExp → MulExp { ('+' | '-') MulExp
    private Expr.AddExp parseAddExp() {
        List<Expr.MulExp> mulExps = new ArrayList<>();
        List<Token> operators = new ArrayList<>();
        mulExps.add(parseMulExp());
        while (match(TokenType.PLUS, TokenType.MINUS)) {
            operators.add(previous());
            mulExps.add(parseMulExp());
        }
        return new Expr.AddExp(mulExps, operators);
    }

    // MulExp → UnaryExp { ('*' | '/' | '%') UnaryExp }
    private Expr.MulExp parseMulExp() {
        List<Expr.UnaryExp> unaryExps = new ArrayList<>();
        List<Token> operators = new ArrayList<>();
        unaryExps.add(parseUnaryExp());
        while (match(TokenType.MULTIPLY, TokenType.DIVIDE, TokenType.MOD)) {
            operators.add(previous());
            unaryExps.add(parseUnaryExp());
        }
        return new Expr.MulExp(unaryExps, operators);
    }

    // UnaryExp → PrimaryExp | Ident '(' [FuncRParams] ')' | UnaryOp UnaryExp
    private Expr.UnaryExp parseUnaryExp() {
        // UnaryOp UnaryExp
        if (check(TokenType.PLUS) || check(TokenType.MINUS) || check(TokenType.NOT)) {
            Expr.UnaryOp unaryOp = parseUnaryOp();
            Expr.UnaryExp unaryExp = parseUnaryExp();
            return new Expr.UnaryExpOp(unaryOp, unaryExp);
        }

        // Ident '(' [FuncRParams] ')'
        if (check(TokenType.IDENTIFIER) && checkNext(TokenType.LPAREN)) {
            Token funcName = advance(); // 标识符
            match(TokenType.LPAREN);
            Expr.FuncRParams funcRParams = null;
            if (!check(TokenType.RPAREN) && isExpStart()) {
                funcRParams = parseFuncRParams();
            }
            consume(TokenType.RPAREN);
            return new Expr.UnaryExpFuncCall(funcName, funcRParams);
        }

        // PrimaryExp
        Expr.PrimaryExp primaryExp = parsePrimaryExp();
        return new Expr.UnaryExpPrimary(primaryExp);
    }

    // UnaryOp → '+' | '-' | '!'
    private Expr.UnaryOp parseUnaryOp() {
        Token operator = advance(); // '+', '-', '!'
        return new Expr.UnaryOp(operator);
    }

    // FuncRParams → Exp { ',' Exp }
    private Expr.FuncRParams parseFuncRParams() {
        List<Expr.Exp> exps = new ArrayList<>();
        exps.add(parseExp());
        while (match(TokenType.COMMA)) {
            exps.add(parseExp());
        }
        return new Expr.FuncRParams(exps);
    }

    // PrimaryExp → '(' Exp ')' | LVal | Number | FuncCall
    private Expr.PrimaryExp parsePrimaryExp() {
        // '(' Exp ')'
        if (match(TokenType.LPAREN)) {
            Expr.Exp exp = parseExp();
            consume(TokenType.RPAREN);
            return new Expr.PrimaryExpParen(exp);
        }

        // Number
        if (check(TokenType.INTCONST)) {
            Expr.Number number = parseNumber();
            return new Expr.PrimaryExpNumber(number);
        }

        // LVal
        if (check(TokenType.IDENTIFIER)) {
            Expr.LVal lval = parseLVal();
            return new Expr.PrimaryExpLVal(lval);
        }

        // Error case: unexpected token, create a dummy identifier token for error recovery
        Token dummyToken = new Token(TokenType.IDENTIFIER, "", previous().getLineNumber());
        Expr.LVal errorLval = new Expr.LVal(dummyToken, null);
        return new Expr.PrimaryExpLVal(errorLval);
    }

    // LVal → Ident { '[' Exp ']' }
    private Expr.LVal parseLVal() {
        Token identifier = advance(); // 标识符
        Expr.Exp arrayIndex = null;
        if (match(TokenType.LBRACKET)) {
            arrayIndex = parseExp();
            consume(TokenType.RBRACKET);
        }
        return new Expr.LVal(identifier, arrayIndex);
    }

    // Number → IntConst
    private Expr.Number parseNumber() {
        Token value = advance();
        return new Expr.Number(value);
    }

    private boolean isExpStart() {
        TokenType type = peek().getType();
        return type == TokenType.IDENTIFIER ||   // Ident
                type == TokenType.INTCONST ||    // Number
                type == TokenType.LPAREN ||       // '(' Exp ')'
                type == TokenType.PLUS ||         // UnaryOp
                type == TokenType.MINUS ||        // UnaryOp
                type == TokenType.NOT;            // UnaryOp
    }


}
