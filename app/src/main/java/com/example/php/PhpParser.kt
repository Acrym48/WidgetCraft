package com.example.php

sealed interface PhpStmt {
    val line: Int
}

data class BlockStmt(val statements: List<PhpStmt>, override val line: Int) : PhpStmt
data class ExprStmt(val expr: PhpExpr, override val line: Int) : PhpStmt
data class EchoStmt(
    val exprs: List<PhpExpr>,
    override val line: Int,
    val isShortEcho: Boolean = false
) : PhpStmt
data class IfStmt(
    val branches: List<Pair<PhpExpr, PhpStmt>>,
    val elseBranch: PhpStmt?,
    override val line: Int
) : PhpStmt
data class WhileStmt(val cond: PhpExpr, val body: PhpStmt, override val line: Int) : PhpStmt
data class DoWhileStmt(val body: PhpStmt, val cond: PhpExpr, override val line: Int) : PhpStmt
data class ForStmt(
    val init: List<PhpExpr>,
    val cond: List<PhpExpr>,
    val step: List<PhpExpr>,
    val body: PhpStmt,
    override val line: Int
) : PhpStmt
data class ForeachStmt(
    val iterable: PhpExpr,
    val keyVar: String?,
    val valueVar: String,
    val body: PhpStmt,
    override val line: Int
) : PhpStmt
data class SwitchCase(val match: PhpExpr?, val body: List<PhpStmt>)
data class SwitchStmt(val target: PhpExpr, val cases: List<SwitchCase>, override val line: Int) : PhpStmt
data class BreakStmt(val levels: Int = 1, override val line: Int) : PhpStmt
data class ContinueStmt(val levels: Int = 1, override val line: Int) : PhpStmt
data class ReturnStmt(val value: PhpExpr?, override val line: Int) : PhpStmt
data class GlobalStmt(val vars: List<String>, override val line: Int) : PhpStmt
data class UnsetStmt(val targets: List<PhpExpr>, override val line: Int) : PhpStmt
data class ConstDeclStmt(val name: String, val value: PhpExpr, override val line: Int) : PhpStmt
data class FunctionDeclStmt(
    val name: String,
    val params: List<PhpParam>,
    val body: BlockStmt,
    override val line: Int
) : PhpStmt
data class ThrowStmt(val expr: PhpExpr, override val line: Int) : PhpStmt
data class CatchClause(
    val exceptionTypes: List<String>,
    val varName: String?,
    val body: BlockStmt
)
data class TryCatchStmt(
    val tryBlock: BlockStmt,
    val catches: List<CatchClause>,
    val finallyBlock: BlockStmt?,
    override val line: Int
) : PhpStmt

data class PhpParam(val name: String, val defaultExpr: PhpExpr? = null)

sealed interface PhpExpr {
    val line: Int
}

data class LitExpr(val value: PhpVal, override val line: Int) : PhpExpr
data class InterpolatedStringExpr(val parts: List<PhpExpr>, override val line: Int) : PhpExpr
data class VarExpr(val name: String, override val line: Int) : PhpExpr
data class ConstExpr(val name: String, override val line: Int) : PhpExpr
data class ArrayLitExpr(val items: List<Pair<PhpExpr?, PhpExpr>>, override val line: Int) : PhpExpr
data class IndexExpr(val target: PhpExpr, val index: PhpExpr?, override val line: Int) : PhpExpr
data class AssignExpr(val target: PhpExpr, val op: PhpTokenType, val value: PhpExpr, override val line: Int) : PhpExpr
data class UnaryExpr(val op: PhpTokenType, val expr: PhpExpr, override val line: Int) : PhpExpr
data class IncDecExpr(val target: PhpExpr, val increment: Boolean, val prefix: Boolean, override val line: Int) : PhpExpr
data class CastExpr(val targetType: String, val expr: PhpExpr, override val line: Int) : PhpExpr
data class BinaryExpr(val left: PhpExpr, val op: PhpTokenType, val right: PhpExpr, override val line: Int) : PhpExpr
data class TernaryExpr(val cond: PhpExpr, val whenTrue: PhpExpr?, val whenFalse: PhpExpr, override val line: Int) : PhpExpr
data class CallExpr(val callee: PhpExpr, val args: List<PhpExpr>, override val line: Int) : PhpExpr
data class IssetExpr(val args: List<PhpExpr>, override val line: Int) : PhpExpr
data class EmptyExpr(val target: PhpExpr, override val line: Int) : PhpExpr
data class ClosureExpr(
    val params: List<PhpParam>,
    val useVars: List<String>,
    val body: BlockStmt,
    override val line: Int,
    val autoCaptureParentScope: Boolean = false
) : PhpExpr
data class MatchArm(val conditions: List<PhpExpr>?, val body: PhpExpr)
data class MatchExpr(val target: PhpExpr, val arms: List<MatchArm>, override val line: Int) : PhpExpr
data class IncludeExpr(val kind: String, val pathExpr: PhpExpr, override val line: Int) : PhpExpr
data class NewExpr(val className: String, val args: List<PhpExpr>, override val line: Int) : PhpExpr
data class PropertyAccessExpr(val target: PhpExpr, val propertyName: String, override val line: Int) : PhpExpr
data class MethodCallExpr(
    val target: PhpExpr,
    val methodName: String,
    val args: List<PhpExpr>,
    override val line: Int
) : PhpExpr

class PhpParser(private val tokens: List<PhpToken>) {
    private var pos = 0

    fun parseProgram(): List<PhpStmt> {
        val list = mutableListOf<PhpStmt>()
        while (!check(PhpTokenType.EOF)) {
            if (match(PhpTokenType.SEMICOLON) != null) continue
            list += parseStatement()
        }
        return list
    }

    private fun peek(offset: Int = 0): PhpToken =
        tokens.getOrElse(pos + offset) { tokens.last() }

    private fun check(type: PhpTokenType): Boolean = peek().type == type

    private fun checkKw(keyword: String): Boolean {
        val t = peek()
        return t.type == PhpTokenType.IDENT && t.text.equals(keyword, ignoreCase = true)
    }

    private fun match(type: PhpTokenType): PhpToken? {
        if (!check(type)) return null
        return tokens[pos++]
    }

    private fun matchKw(keyword: String): PhpToken? {
        if (!checkKw(keyword)) return null
        return tokens[pos++]
    }

    private fun consume(type: PhpTokenType, message: String): PhpToken {
        val t = peek()
        if (t.type != type) throw PhpRuntimeException(message, t.line)
        pos++
        return t
    }

    private fun parseStatement(): PhpStmt {
        val tok = peek()
        if (match(PhpTokenType.INLINE_HTML) != null) {
            return EchoStmt(listOf(LitExpr(PhpString(tok.text), tok.line)), tok.line)
        }
        if (match(PhpTokenType.OPEN_ECHO) != null) {
            val exprs = parseCommaExprList()
            match(PhpTokenType.SEMICOLON)
            return EchoStmt(exprs, tok.line, isShortEcho = true)
        }
        if (match(PhpTokenType.LBRACE) != null) {
            return parseBraceBlock(tok.line)
        }
        if (matchKw("echo") != null) {
            val exprs = parseCommaExprList()
            match(PhpTokenType.SEMICOLON)
            return EchoStmt(exprs, tok.line)
        }
        if (matchKw("print") != null) {
            val expr = parseExpr()
            match(PhpTokenType.SEMICOLON)
            return EchoStmt(listOf(expr), tok.line)
        }
        if (matchKw("if") != null) return parseIf(tok.line)
        if (matchKw("while") != null) return parseWhile(tok.line)
        if (matchKw("do") != null) return parseDoWhile(tok.line)
        if (matchKw("for") != null) return parseFor(tok.line)
        if (matchKw("foreach") != null) return parseForeach(tok.line)
        if (matchKw("switch") != null) return parseSwitch(tok.line)
        if (matchKw("try") != null) return parseTryCatch(tok.line)
        if (matchKw("throw") != null) {
            val expr = parseExpr()
            match(PhpTokenType.SEMICOLON)
            return ThrowStmt(expr, tok.line)
        }
        if (matchKw("function") != null && peek().type == PhpTokenType.IDENT) {
            return parseFunctionDecl(tok.line)
        }
        if (matchKw("return") != null) {
            val valExpr = if (!check(PhpTokenType.SEMICOLON) && !check(PhpTokenType.RBRACE) && !check(PhpTokenType.EOF)) {
                parseExpr()
            } else {
                null
            }
            match(PhpTokenType.SEMICOLON)
            return ReturnStmt(valExpr, tok.line)
        }
        if (matchKw("break") != null) {
            val levels = if (check(PhpTokenType.INT_LIT)) tokens[pos++].text.toIntOrNull() ?: 1 else 1
            match(PhpTokenType.SEMICOLON)
            return BreakStmt(levels, tok.line)
        }
        if (matchKw("continue") != null) {
            val levels = if (check(PhpTokenType.INT_LIT)) tokens[pos++].text.toIntOrNull() ?: 1 else 1
            match(PhpTokenType.SEMICOLON)
            return ContinueStmt(levels, tok.line)
        }
        if (matchKw("global") != null) {
            val vars = mutableListOf<String>()
            do {
                val v = consume(PhpTokenType.VAR, "Expected variable after global")
                vars += v.text
            } while (match(PhpTokenType.COMMA) != null)
            match(PhpTokenType.SEMICOLON)
            return GlobalStmt(vars, tok.line)
        }
        if (matchKw("unset") != null) {
            consume(PhpTokenType.LPAREN, "Expected '(' after unset")
            val targets = parseCommaExprList()
            consume(PhpTokenType.RPAREN, "Expected ')' after unset arguments")
            match(PhpTokenType.SEMICOLON)
            return UnsetStmt(targets, tok.line)
        }
        if (matchKw("const") != null) {
            val name = consume(PhpTokenType.IDENT, "Expected constant name").text
            consume(PhpTokenType.ASSIGN, "Expected '=' in const declaration")
            val value = parseExpr()
            match(PhpTokenType.SEMICOLON)
            return ConstDeclStmt(name, value, tok.line)
        }

        val expr = parseExpr()
        match(PhpTokenType.SEMICOLON)
        return ExprStmt(expr, tok.line)
    }

    private fun parseBraceBlock(startLine: Int): BlockStmt {
        val stmts = mutableListOf<PhpStmt>()
        while (!check(PhpTokenType.RBRACE) && !check(PhpTokenType.EOF)) {
            if (match(PhpTokenType.SEMICOLON) != null) continue
            stmts += parseStatement()
        }
        consume(PhpTokenType.RBRACE, "Expected '}'")
        return BlockStmt(stmts, startLine)
    }

    private fun parseAltBlockUntil(vararg endKeywords: String): BlockStmt {
        val startLine = peek().line
        val stmts = mutableListOf<PhpStmt>()
        while (!check(PhpTokenType.EOF) && endKeywords.none { checkKw(it) }) {
            if (match(PhpTokenType.SEMICOLON) != null) continue
            stmts += parseStatement()
        }
        return BlockStmt(stmts, startLine)
    }

    private fun parseIf(startLine: Int): IfStmt {
        consume(PhpTokenType.LPAREN, "Expected '(' after if")
        val firstCond = parseExpr()
        consume(PhpTokenType.RPAREN, "Expected ')' after if condition")

        if (match(PhpTokenType.COLON) != null) {
            val branches = mutableListOf<Pair<PhpExpr, PhpStmt>>()
            branches += firstCond to parseAltBlockUntil("elseif", "else", "endif")
            while (matchKw("elseif") != null) {
                consume(PhpTokenType.LPAREN, "Expected '(' after elseif")
                val c = parseExpr()
                consume(PhpTokenType.RPAREN, "Expected ')' after elseif")
                consume(PhpTokenType.COLON, "Expected ':' after elseif")
                branches += c to parseAltBlockUntil("elseif", "else", "endif")
            }
            var elseBranch: PhpStmt? = null
            if (matchKw("else") != null) {
                consume(PhpTokenType.COLON, "Expected ':' after else")
                elseBranch = parseAltBlockUntil("endif")
            }
            if (matchKw("endif") == null) throw PhpRuntimeException("Expected 'endif'", peek().line)
            match(PhpTokenType.SEMICOLON)
            return IfStmt(branches, elseBranch, startLine)
        }

        val branches = mutableListOf<Pair<PhpExpr, PhpStmt>>()
        branches += firstCond to parseStatement()
        while (true) {
            if (matchKw("elseif") != null) {
                consume(PhpTokenType.LPAREN, "Expected '(' after elseif")
                val c = parseExpr()
                consume(PhpTokenType.RPAREN, "Expected ')' after elseif")
                branches += c to parseStatement()
            } else if (checkKw("else") && peek(1).let { it.type == PhpTokenType.IDENT && it.text.equals("if", ignoreCase = true) }) {
                pos += 2
                consume(PhpTokenType.LPAREN, "Expected '(' after else if")
                val c = parseExpr()
                consume(PhpTokenType.RPAREN, "Expected ')' after else if")
                branches += c to parseStatement()
            } else {
                break
            }
        }
        val elseBranch = if (matchKw("else") != null) parseStatement() else null
        return IfStmt(branches, elseBranch, startLine)
    }

    private fun parseWhile(startLine: Int): WhileStmt {
        consume(PhpTokenType.LPAREN, "Expected '(' after while")
        val cond = parseExpr()
        consume(PhpTokenType.RPAREN, "Expected ')' after while")
        val body = if (match(PhpTokenType.COLON) != null) {
            val blk = parseAltBlockUntil("endwhile")
            if (matchKw("endwhile") == null) throw PhpRuntimeException("Expected 'endwhile'", peek().line)
            match(PhpTokenType.SEMICOLON)
            blk
        } else {
            parseStatement()
        }
        return WhileStmt(cond, body, startLine)
    }

    private fun parseDoWhile(startLine: Int): DoWhileStmt {
        val body = parseStatement()
        if (matchKw("while") == null) throw PhpRuntimeException("Expected 'while' after do body", peek().line)
        consume(PhpTokenType.LPAREN, "Expected '(' after while")
        val cond = parseExpr()
        consume(PhpTokenType.RPAREN, "Expected ')' after while condition")
        match(PhpTokenType.SEMICOLON)
        return DoWhileStmt(body, cond, startLine)
    }

    private fun parseFor(startLine: Int): ForStmt {
        consume(PhpTokenType.LPAREN, "Expected '(' after for")
        val init = if (!check(PhpTokenType.SEMICOLON)) parseCommaExprList() else emptyList()
        consume(PhpTokenType.SEMICOLON, "Expected ';' in for loop")
        val cond = if (!check(PhpTokenType.SEMICOLON)) parseCommaExprList() else emptyList()
        consume(PhpTokenType.SEMICOLON, "Expected second ';' in for loop")
        val step = if (!check(PhpTokenType.RPAREN)) parseCommaExprList() else emptyList()
        consume(PhpTokenType.RPAREN, "Expected ')' after for clauses")
        val body = if (match(PhpTokenType.COLON) != null) {
            val blk = parseAltBlockUntil("endfor")
            if (matchKw("endfor") == null) throw PhpRuntimeException("Expected 'endfor'", peek().line)
            match(PhpTokenType.SEMICOLON)
            blk
        } else {
            parseStatement()
        }
        return ForStmt(init, cond, step, body, startLine)
    }

    private fun parseForeach(startLine: Int): ForeachStmt {
        consume(PhpTokenType.LPAREN, "Expected '(' after foreach")
        val iterable = parseExpr()
        if (matchKw("as") == null) throw PhpRuntimeException("Expected 'as' in foreach", peek().line)
        val firstVar = consume(PhpTokenType.VAR, "Expected variable after 'as'").text
        var keyVar: String? = null
        val valueVar: String
        if (match(PhpTokenType.DOUBLE_ARROW) != null) {
            keyVar = firstVar
            valueVar = consume(PhpTokenType.VAR, "Expected value variable after '=>'").text
        } else {
            valueVar = firstVar
        }
        consume(PhpTokenType.RPAREN, "Expected ')' after foreach")
        val body = if (match(PhpTokenType.COLON) != null) {
            val blk = parseAltBlockUntil("endforeach")
            if (matchKw("endforeach") == null) throw PhpRuntimeException("Expected 'endforeach'", peek().line)
            match(PhpTokenType.SEMICOLON)
            blk
        } else {
            parseStatement()
        }
        return ForeachStmt(iterable, keyVar, valueVar, body, startLine)
    }

    private fun parseSwitch(startLine: Int): SwitchStmt {
        consume(PhpTokenType.LPAREN, "Expected '(' after switch")
        val target = parseExpr()
        consume(PhpTokenType.RPAREN, "Expected ')' after switch")
        val altSyntax = match(PhpTokenType.COLON) != null
        if (!altSyntax) consume(PhpTokenType.LBRACE, "Expected '{' in switch")
        val cases = mutableListOf<SwitchCase>()
        while (!check(PhpTokenType.EOF)) {
            if (altSyntax && matchKw("endswitch") != null) {
                match(PhpTokenType.SEMICOLON)
                break
            }
            if (!altSyntax && match(PhpTokenType.RBRACE) != null) break
            if (match(PhpTokenType.SEMICOLON) != null) continue
            val isCase = matchKw("case") != null
            val isDefault = !isCase && matchKw("default") != null
            if (!isCase && !isDefault) {
                throw PhpRuntimeException("Expected 'case' or 'default' in switch", peek().line)
            }
            val matchExpr = if (isCase) parseExpr() else null
            if (match(PhpTokenType.COLON) == null && match(PhpTokenType.SEMICOLON) == null) {
                throw PhpRuntimeException("Expected ':' after switch case", peek().line)
            }
            val body = mutableListOf<PhpStmt>()
            while (!check(PhpTokenType.EOF) &&
                !checkKw("case") &&
                !checkKw("default") &&
                !(altSyntax && checkKw("endswitch")) &&
                !(!altSyntax && check(PhpTokenType.RBRACE))
            ) {
                if (match(PhpTokenType.SEMICOLON) != null) continue
                body += parseStatement()
            }
            cases += SwitchCase(matchExpr, body)
        }
        return SwitchStmt(target, cases, startLine)
    }

    private fun parseTryCatch(startLine: Int): TryCatchStmt {
        val tryBrace = consume(PhpTokenType.LBRACE, "Expected '{' after try")
        val tryBlock = parseBraceBlock(tryBrace.line)
        val catches = mutableListOf<CatchClause>()
        while (matchKw("catch") != null) {
            consume(PhpTokenType.LPAREN, "Expected '(' after catch")
            val types = mutableListOf<String>()
            types += parseQualifiedName()
            while (match(PhpTokenType.PIPE) != null) {
                types += parseQualifiedName()
            }
            val varName = if (check(PhpTokenType.VAR)) tokens[pos++].text else null
            consume(PhpTokenType.RPAREN, "Expected ')' after catch")
            val catchBrace = consume(PhpTokenType.LBRACE, "Expected '{' in catch block")
            val catchBody = parseBraceBlock(catchBrace.line)
            catches += CatchClause(types, varName, catchBody)
        }
        val finallyBlock = if (matchKw("finally") != null) {
            val finBrace = consume(PhpTokenType.LBRACE, "Expected '{' after finally")
            parseBraceBlock(finBrace.line)
        } else {
            null
        }
        if (catches.isEmpty() && finallyBlock == null) {
            throw PhpRuntimeException("try without catch or finally", startLine)
        }
        return TryCatchStmt(tryBlock, catches, finallyBlock, startLine)
    }

    private fun parseQualifiedName(): String {
        val parts = mutableListOf<String>()
        match(PhpTokenType.BACKSLASH)
        parts += consume(PhpTokenType.IDENT, "Expected class or type name").text
        while (match(PhpTokenType.BACKSLASH) != null) {
            parts += consume(PhpTokenType.IDENT, "Expected identifier after '\\'").text
        }
        return parts.last()
    }

    private fun parseFunctionDecl(startLine: Int): FunctionDeclStmt {
        val name = consume(PhpTokenType.IDENT, "Expected function name").text
        val params = parseParamList()
        val brace = consume(PhpTokenType.LBRACE, "Expected '{' before function body")
        val body = parseBraceBlock(brace.line)
        return FunctionDeclStmt(name, params, body, startLine)
    }

    private fun parseParamList(): List<PhpParam> {
        consume(PhpTokenType.LPAREN, "Expected '('")
        val params = mutableListOf<PhpParam>()
        if (!check(PhpTokenType.RPAREN)) {
            do {
                if (check(PhpTokenType.RPAREN)) break
                // Skip optional type hint like int / string / ?array
                if (check(PhpTokenType.QUESTION)) pos++
                if (check(PhpTokenType.IDENT)) pos++
                val v = consume(PhpTokenType.VAR, "Expected parameter variable")
                val defaultExpr = if (match(PhpTokenType.ASSIGN) != null) parseExpr() else null
                params += PhpParam(v.text, defaultExpr)
            } while (match(PhpTokenType.COMMA) != null)
        }
        consume(PhpTokenType.RPAREN, "Expected ')'")
        return params
    }

    private fun parseCommaExprList(): List<PhpExpr> {
        val list = mutableListOf<PhpExpr>()
        list += parseExpr()
        while (match(PhpTokenType.COMMA) != null) {
            if (check(PhpTokenType.RPAREN) || check(PhpTokenType.SEMICOLON)) break
            list += parseExpr()
        }
        return list
    }

    private fun parseExpr(): PhpExpr = parseLogicalWordOr()

    private fun parseLogicalWordOr(): PhpExpr {
        var left = parseLogicalWordXor()
        while (matchKw("or") != null) {
            val right = parseLogicalWordXor()
            left = BinaryExpr(left, PhpTokenType.OR, right, left.line)
        }
        return left
    }

    private fun parseLogicalWordXor(): PhpExpr {
        var left = parseLogicalWordAnd()
        while (checkKw("xor")) {
            val tok = tokens[pos++]
            val right = parseLogicalWordAnd()
            left = BinaryExpr(
                left = BinaryExpr(left, PhpTokenType.BANG, right, tok.line), // handled below via NEQ on bools
                op = PhpTokenType.NOT_IDENTICAL,
                right = LitExpr(PhpBool(false), tok.line),
                line = tok.line
            ).let {
                // Cleanly represent xor using (bool)left != (bool)right
                BinaryExpr(
                    CastExpr("bool", left, tok.line),
                    PhpTokenType.NEQ,
                    CastExpr("bool", right, tok.line),
                    tok.line
                )
            }
        }
        return left
    }

    private fun parseLogicalWordAnd(): PhpExpr {
        var left = parseAssignment()
        while (matchKw("and") != null) {
            val right = parseAssignment()
            left = BinaryExpr(left, PhpTokenType.AND, right, left.line)
        }
        return left
    }

    private fun parseAssignment(): PhpExpr {
        val left = parseTernary()
        val t = peek()
        val isAssignOp = t.type in setOf(
            PhpTokenType.ASSIGN,
            PhpTokenType.PLUS_ASSIGN,
            PhpTokenType.MINUS_ASSIGN,
            PhpTokenType.STAR_ASSIGN,
            PhpTokenType.SLASH_ASSIGN,
            PhpTokenType.PERCENT_ASSIGN,
            PhpTokenType.DOT_ASSIGN,
            PhpTokenType.COALESCE_ASSIGN
        )
        if (isAssignOp) {
            pos++
            val right = parseAssignment()
            return AssignExpr(left, t.type, right, t.line)
        }
        return left
    }

    private fun parseTernary(): PhpExpr {
        var expr = parseCoalesce()
        while (match(PhpTokenType.QUESTION) != null) {
            val whenTrue = if (check(PhpTokenType.COLON)) null else parseExpr()
            consume(PhpTokenType.COLON, "Expected ':' in ternary expression")
            val whenFalse = parseCoalesce()
            expr = TernaryExpr(expr, whenTrue, whenFalse, expr.line)
        }
        return expr
    }

    private fun parseCoalesce(): PhpExpr {
        var left = parseOr()
        if (match(PhpTokenType.COALESCE) != null) {
            val right = parseCoalesce()
            left = BinaryExpr(left, PhpTokenType.COALESCE, right, left.line)
        }
        return left
    }

    private fun parseOr(): PhpExpr {
        var left = parseAnd()
        while (match(PhpTokenType.OR) != null) {
            val right = parseAnd()
            left = BinaryExpr(left, PhpTokenType.OR, right, left.line)
        }
        return left
    }

    private fun parseAnd(): PhpExpr {
        var left = parseEquality()
        while (match(PhpTokenType.AND) != null) {
            val right = parseEquality()
            left = BinaryExpr(left, PhpTokenType.AND, right, left.line)
        }
        return left
    }

    private fun parseEquality(): PhpExpr {
        var left = parseRelational()
        while (peek().type in setOf(
                PhpTokenType.EQ,
                PhpTokenType.NEQ,
                PhpTokenType.IDENTICAL,
                PhpTokenType.NOT_IDENTICAL,
                PhpTokenType.SPACESHIP
            )
        ) {
            val op = tokens[pos++].type
            val right = parseRelational()
            left = BinaryExpr(left, op, right, left.line)
        }
        return left
    }

    private fun parseRelational(): PhpExpr {
        var left = parseAdditive()
        while (peek().type in setOf(PhpTokenType.LT, PhpTokenType.LTE, PhpTokenType.GT, PhpTokenType.GTE)) {
            val op = tokens[pos++].type
            val right = parseAdditive()
            left = BinaryExpr(left, op, right, left.line)
        }
        return left
    }

    private fun parseAdditive(): PhpExpr {
        var left = parseMultiplicative()
        while (peek().type in setOf(PhpTokenType.PLUS, PhpTokenType.MINUS, PhpTokenType.DOT)) {
            val op = tokens[pos++].type
            val right = parseMultiplicative()
            left = BinaryExpr(left, op, right, left.line)
        }
        return left
    }

    private fun parseMultiplicative(): PhpExpr {
        var left = parseUnary()
        while (peek().type in setOf(PhpTokenType.STAR, PhpTokenType.SLASH, PhpTokenType.PERCENT)) {
            val op = tokens[pos++].type
            val right = parseUnary()
            left = BinaryExpr(left, op, right, left.line)
        }
        return left
    }

    private fun parseUnary(): PhpExpr {
        val tok = peek()
        if (match(PhpTokenType.AT) != null) {
            return UnaryExpr(PhpTokenType.AT, parseUnary(), tok.line)
        }
        if (match(PhpTokenType.BANG) != null) {
            return UnaryExpr(PhpTokenType.BANG, parseUnary(), tok.line)
        }
        if (match(PhpTokenType.PLUS) != null) {
            return UnaryExpr(PhpTokenType.PLUS, parseUnary(), tok.line)
        }
        if (match(PhpTokenType.MINUS) != null) {
            return UnaryExpr(PhpTokenType.MINUS, parseUnary(), tok.line)
        }
        if (match(PhpTokenType.PLUS_PLUS) != null) {
            return IncDecExpr(parseUnary(), increment = true, prefix = true, line = tok.line)
        }
        if (match(PhpTokenType.MINUS_MINUS) != null) {
            return IncDecExpr(parseUnary(), increment = false, prefix = true, line = tok.line)
        }
        // C-style cast: (int), (float), (double), (string), (bool), (boolean), (array)
        if (tok.type == PhpTokenType.LPAREN &&
            peek(1).type == PhpTokenType.IDENT &&
            peek(2).type == PhpTokenType.RPAREN
        ) {
            val castName = peek(1).text.lowercase()
            if (castName in setOf("int", "integer", "float", "double", "real", "string", "bool", "boolean", "array")) {
                pos += 3
                return CastExpr(castName, parseUnary(), tok.line)
            }
        }
        return parsePower()
    }

    private fun parsePower(): PhpExpr {
        val base = parsePostfix()
        if (match(PhpTokenType.POWER) != null) {
            val exp = parseUnary()
            return BinaryExpr(base, PhpTokenType.POWER, exp, base.line)
        }
        return base
    }

    private fun parsePostfix(): PhpExpr {
        var expr = parsePrimary()
        while (true) {
            when {
                match(PhpTokenType.LBRACKET) != null -> {
                    val idx = if (check(PhpTokenType.RBRACKET)) null else parseExpr()
                    consume(PhpTokenType.RBRACKET, "Expected ']'")
                    expr = IndexExpr(expr, idx, expr.line)
                }
                match(PhpTokenType.LPAREN) != null -> {
                    val args = if (check(PhpTokenType.RPAREN)) emptyList() else parseCommaExprList()
                    consume(PhpTokenType.RPAREN, "Expected ')' after call arguments")
                    expr = CallExpr(expr, args, expr.line)
                }
                match(PhpTokenType.ARROW) != null -> {
                    val member = consume(PhpTokenType.IDENT, "Expected member name after '->'")
                    expr = if (match(PhpTokenType.LPAREN) != null) {
                        val args = if (check(PhpTokenType.RPAREN)) emptyList() else parseCommaExprList()
                        consume(PhpTokenType.RPAREN, "Expected ')' after method arguments")
                        MethodCallExpr(expr, member.text, args, expr.line)
                    } else {
                        PropertyAccessExpr(expr, member.text, expr.line)
                    }
                }
                match(PhpTokenType.PLUS_PLUS) != null -> {
                    expr = IncDecExpr(expr, increment = true, prefix = false, line = expr.line)
                }
                match(PhpTokenType.MINUS_MINUS) != null -> {
                    expr = IncDecExpr(expr, increment = false, prefix = false, line = expr.line)
                }
                else -> break
            }
        }
        return expr
    }

    private fun parsePrimary(): PhpExpr {
        val tok = peek()
        when (tok.type) {
            PhpTokenType.INT_LIT -> {
                pos++
                return LitExpr(PhpInt(tok.text.toLongOrNull() ?: 0L), tok.line)
            }
            PhpTokenType.FLOAT_LIT -> {
                pos++
                return LitExpr(PhpFloat(tok.text.toDoubleOrNull() ?: 0.0), tok.line)
            }
            PhpTokenType.STRING_LIT -> {
                pos++
                return LitExpr(PhpString(tok.text), tok.line)
            }
            PhpTokenType.DSTRING_LIT -> {
                pos++
                return parseDoubleQuotedString(tok.text, tok.line)
            }
            PhpTokenType.VAR -> {
                pos++
                return VarExpr(tok.text, tok.line)
            }
            PhpTokenType.LBRACKET -> {
                return parseBracketArray(tok.line)
            }
            PhpTokenType.LPAREN -> {
                pos++
                val inner = parseExpr()
                consume(PhpTokenType.RPAREN, "Expected ')'")
                return inner
            }
            PhpTokenType.IDENT -> {
                if (tok.text.equals("true", ignoreCase = true)) {
                    pos++
                    return LitExpr(PhpBool(true), tok.line)
                }
                if (tok.text.equals("false", ignoreCase = true)) {
                    pos++
                    return LitExpr(PhpBool(false), tok.line)
                }
                if (tok.text.equals("null", ignoreCase = true)) {
                    pos++
                    return LitExpr(PhpNull, tok.line)
                }
                if (tok.text.equals("array", ignoreCase = true) && peek(1).type == PhpTokenType.LPAREN) {
                    pos++
                    return parseParenArray(tok.line)
                }
                if (tok.text.equals("isset", ignoreCase = true) && peek(1).type == PhpTokenType.LPAREN) {
                    pos += 2
                    val args = parseCommaExprList()
                    consume(PhpTokenType.RPAREN, "Expected ')' after isset")
                    return IssetExpr(args, tok.line)
                }
                if (tok.text.equals("empty", ignoreCase = true) && peek(1).type == PhpTokenType.LPAREN) {
                    pos += 2
                    val target = parseExpr()
                    consume(PhpTokenType.RPAREN, "Expected ')' after empty")
                    return EmptyExpr(target, tok.line)
                }
                if (tok.text.equals("function", ignoreCase = true) && peek(1).type == PhpTokenType.LPAREN) {
                    pos++
                    val params = parseParamList()
                    val useVars = mutableListOf<String>()
                    if (matchKw("use") != null) {
                        consume(PhpTokenType.LPAREN, "Expected '(' after use")
                        do {
                            useVars += consume(PhpTokenType.VAR, "Expected variable in use(...)").text
                        } while (match(PhpTokenType.COMMA) != null)
                        consume(PhpTokenType.RPAREN, "Expected ')' after use(...)")
                    }
                    val brace = consume(PhpTokenType.LBRACE, "Expected '{' in closure")
                    val body = parseBraceBlock(brace.line)
                    return ClosureExpr(params, useVars, body, tok.line)
                }
                if (tok.text.equals("fn", ignoreCase = true) && peek(1).type == PhpTokenType.LPAREN) {
                    pos++
                    val params = parseParamList()
                    consume(PhpTokenType.DOUBLE_ARROW, "Expected '=>' in arrow function")
                    val expr = parseExpr()
                    return ClosureExpr(
                        params = params,
                        useVars = emptyList(),
                        body = BlockStmt(listOf(ReturnStmt(expr, tok.line)), tok.line),
                        line = tok.line,
                        autoCaptureParentScope = true
                    )
                }
                if (tok.text.equals("match", ignoreCase = true) && peek(1).type == PhpTokenType.LPAREN) {
                    return parseMatchExpr(tok.line)
                }
                if (tok.text.equals("new", ignoreCase = true)) {
                    pos++
                    val className = parseQualifiedName()
                    val args = if (match(PhpTokenType.LPAREN) != null) {
                        val list = if (check(PhpTokenType.RPAREN)) emptyList() else parseCommaExprList()
                        consume(PhpTokenType.RPAREN, "Expected ')' after constructor arguments")
                        list
                    } else {
                        emptyList()
                    }
                    return NewExpr(className, args, tok.line)
                }
                val lowerTok = tok.text.lowercase()
                if (lowerTok == "include" || lowerTok == "include_once" || lowerTok == "require" || lowerTok == "require_once") {
                    pos++
                    val pathExpr = parseExpr()
                    return IncludeExpr(lowerTok, pathExpr, tok.line)
                }
                pos++
                return ConstExpr(tok.text, tok.line)
            }
            else -> throw PhpRuntimeException("Unexpected token '${tok.text.ifEmpty { tok.type.name }}'", tok.line)
        }
    }

    private fun parseMatchExpr(startLine: Int): MatchExpr {
        consume(PhpTokenType.IDENT, "Expected 'match'")
        consume(PhpTokenType.LPAREN, "Expected '(' after match")
        val target = parseExpr()
        consume(PhpTokenType.RPAREN, "Expected ')' after match subject")
        consume(PhpTokenType.LBRACE, "Expected '{' in match expression")
        val arms = mutableListOf<MatchArm>()
        while (!check(PhpTokenType.RBRACE) && !check(PhpTokenType.EOF)) {
            val conditions = if (matchKw("default") != null) {
                match(PhpTokenType.COMMA) // optional trailing comma before =>
                null
            } else {
                val list = mutableListOf<PhpExpr>()
                list += parseExpr()
                while (match(PhpTokenType.COMMA) != null) {
                    if (check(PhpTokenType.DOUBLE_ARROW)) break
                    list += parseExpr()
                }
                list
            }
            consume(PhpTokenType.DOUBLE_ARROW, "Expected '=>' in match arm")
            val bodyExpr = parseExpr()
            arms += MatchArm(conditions, bodyExpr)
            if (match(PhpTokenType.COMMA) == null) break
        }
        consume(PhpTokenType.RBRACE, "Expected '}' after match expression")
        return MatchExpr(target, arms, startLine)
    }

    private fun parseBracketArray(startLine: Int): ArrayLitExpr {
        consume(PhpTokenType.LBRACKET, "Expected '['")
        val items = mutableListOf<Pair<PhpExpr?, PhpExpr>>()
        while (!check(PhpTokenType.RBRACKET) && !check(PhpTokenType.EOF)) {
            val first = parseExpr()
            if (match(PhpTokenType.DOUBLE_ARROW) != null) {
                val v = parseExpr()
                items += first to v
            } else {
                items += null to first
            }
            if (match(PhpTokenType.COMMA) == null) break
        }
        consume(PhpTokenType.RBRACKET, "Expected ']'")
        return ArrayLitExpr(items, startLine)
    }

    private fun parseParenArray(startLine: Int): ArrayLitExpr {
        consume(PhpTokenType.LPAREN, "Expected '('")
        val items = mutableListOf<Pair<PhpExpr?, PhpExpr>>()
        while (!check(PhpTokenType.RPAREN) && !check(PhpTokenType.EOF)) {
            val first = parseExpr()
            if (match(PhpTokenType.DOUBLE_ARROW) != null) {
                val v = parseExpr()
                items += first to v
            } else {
                items += null to first
            }
            if (match(PhpTokenType.COMMA) == null) break
        }
        consume(PhpTokenType.RPAREN, "Expected ')'")
        return ArrayLitExpr(items, startLine)
    }

    private fun parseDoubleQuotedString(raw: String, line: Int): PhpExpr {
        val parts = mutableListOf<PhpExpr>()
        val lit = StringBuilder()
        var i = 0
        val len = raw.length

        fun flushLit() {
            if (lit.isNotEmpty()) {
                parts += LitExpr(PhpString(lit.toString()), line)
                lit.setLength(0)
            }
        }

        while (i < len) {
            val ch = raw[i]
            if (ch == '\\' && i + 1 < len) {
                val next = raw[i + 1]
                when (next) {
                    'n' -> lit.append('\n')
                    'r' -> lit.append('\r')
                    't' -> lit.append('\t')
                    '\\' -> lit.append('\\')
                    '"' -> lit.append('"')
                    '$' -> lit.append('$')
                    else -> lit.append('\\').append(next)
                }
                i += 2
                continue
            }
            if (ch == '{' && i + 1 < len && raw[i + 1] == '$') {
                val closeIdx = findClosingBrace(raw, i + 1)
                if (closeIdx > i + 1) {
                    flushLit()
                    val exprText = raw.substring(i + 1, closeIdx)
                    val exprTokens = PhpLexer.tokenizeTemplate(exprText, startInPhpMode = true)
                    parts += PhpParser(exprTokens).parseExpr()
                    i = closeIdx + 1
                    continue
                }
            }
            if (ch == '$' && i + 1 < len && (raw[i + 1] == '_' || raw[i + 1].isLetter())) {
                flushLit()
                val nameStart = i + 1
                var end = nameStart
                while (end < len && (raw[end] == '_' || raw[end].isLetterOrDigit())) end++
                var expr: PhpExpr = VarExpr(raw.substring(nameStart, end), line)
                if (end < len && raw[end] == '[') {
                    val closeBracket = raw.indexOf(']', end + 1)
                    if (closeBracket > end + 1) {
                        val keyRaw = raw.substring(end + 1, closeBracket).trim()
                        val idxExpr = when {
                            keyRaw.startsWith("'") && keyRaw.endsWith("'") && keyRaw.length >= 2 ->
                                LitExpr(PhpString(keyRaw.substring(1, keyRaw.length - 1)), line)
                            keyRaw.startsWith("$") ->
                                VarExpr(keyRaw.substring(1), line)
                            keyRaw.toLongOrNull() != null ->
                                LitExpr(PhpInt(keyRaw.toLong()), line)
                            else ->
                                LitExpr(PhpString(keyRaw), line)
                        }
                        expr = IndexExpr(expr, idxExpr, line)
                        end = closeBracket + 1
                    }
                }
                parts += expr
                i = end
                continue
            }
            lit.append(ch)
            i++
        }
        flushLit()
        return when (parts.size) {
            0 -> LitExpr(PhpString(""), line)
            1 -> parts[0] as? LitExpr ?: InterpolatedStringExpr(parts, line)
            else -> InterpolatedStringExpr(parts, line)
        }
    }

    private fun findClosingBrace(raw: String, startFromDollar: Int): Int {
        var depth = 1
        var i = startFromDollar
        var quote: Char? = null
        while (i < raw.length) {
            val c = raw[i]
            if (quote != null) {
                if (c == '\\') {
                    i += 2
                    continue
                }
                if (c == quote) quote = null
            } else {
                when (c) {
                    '\'', '"' -> quote = c
                    '{' -> depth++
                    '}' -> {
                        depth--
                        if (depth == 0) return i
                    }
                }
            }
            i++
        }
        return -1
    }
}
