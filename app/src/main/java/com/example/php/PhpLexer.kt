package com.example.php

enum class PhpTokenType {
    INLINE_HTML,
    OPEN_ECHO, // <?=
    IDENT,
    VAR,
    INT_LIT,
    FLOAT_LIT,
    STRING_LIT,
    DSTRING_LIT, // double-quoted string with possible $var interpolation
    PLUS,
    MINUS,
    STAR,
    SLASH,
    PERCENT,
    POWER, // **
    DOT,
    ASSIGN,
    PLUS_ASSIGN,
    MINUS_ASSIGN,
    STAR_ASSIGN,
    SLASH_ASSIGN,
    PERCENT_ASSIGN,
    DOT_ASSIGN,
    COALESCE_ASSIGN, // ??=
    PLUS_PLUS,
    MINUS_MINUS,
    EQ,
    NEQ,
    IDENTICAL,
    NOT_IDENTICAL,
    LT,
    LTE,
    GT,
    GTE,
    SPACESHIP, // <=>
    AND, // &&
    OR, // ||
    BANG,
    COALESCE, // ??
    QUESTION,
    COLON,
    SEMICOLON,
    COMMA,
    DOUBLE_ARROW, // =>
    ARROW, // ->
    LPAREN,
    RPAREN,
    LBRACE,
    RBRACE,
    LBRACKET,
    RBRACKET,
    AT,
    PIPE,
    BACKSLASH,
    EOF
}

data class PhpToken(
    val type: PhpTokenType,
    val text: String,
    val line: Int
)

object PhpLexer {

    fun tokenizeTemplate(source: String, startInPhpMode: Boolean = false): List<PhpToken> {
        val tokens = mutableListOf<PhpToken>()
        var i = 0
        var line = 1
        var inPhp = startInPhpMode
        val len = source.length

        while (i < len) {
            if (!inPhp) {
                val openIdx = findOpenTag(source, i)
                if (openIdx < 0) {
                    val tail = source.substring(i)
                    if (tail.isNotEmpty()) {
                        tokens += PhpToken(PhpTokenType.INLINE_HTML, tail, line)
                    }
                    break
                }
                if (openIdx > i) {
                    val chunk = source.substring(i, openIdx)
                    tokens += PhpToken(PhpTokenType.INLINE_HTML, chunk, line)
                    line += countNewlines(chunk)
                }
                i = openIdx
                when {
                    source.startsWith("<?=", i) -> {
                        tokens += PhpToken(PhpTokenType.OPEN_ECHO, "<?=", line)
                        i += 3
                        inPhp = true
                    }
                    source.startsWith("<?php", i, ignoreCase = true) -> {
                        val after = i + 5
                        if (after >= len || source[after].isWhitespace()) {
                            i = after
                            inPhp = true
                        } else {
                            tokens += PhpToken(PhpTokenType.INLINE_HTML, "<?", line)
                            i += 2
                        }
                    }
                    else -> {
                        i += 2
                        inPhp = true
                    }
                }
                continue
            }

            // Inside PHP mode
            val ch = source[i]
            if (ch.isWhitespace()) {
                if (ch == '\n') line++
                i++
                continue
            }

            // Close tag ?>
            if (ch == '?' && i + 1 < len && source[i + 1] == '>') {
                if (tokens.lastOrNull()?.type == PhpTokenType.OPEN_ECHO ||
                    tokens.lastOrNull()?.type != PhpTokenType.SEMICOLON
                ) {
                    tokens += PhpToken(PhpTokenType.SEMICOLON, ";", line)
                }
                i += 2
                if (i < len && source[i] == '\n') {
                    // PHP strips a single trailing newline right after ?>
                    line++
                    i++
                }
                inPhp = false
                continue
            }

            // Line comments // or #
            if (ch == '#' || (ch == '/' && i + 1 < len && source[i + 1] == '/')) {
                while (i < len && source[i] != '\n') {
                    if (source[i] == '?' && i + 1 < len && source[i + 1] == '>') break
                    i++
                }
                continue
            }

            // Block comments /* ... */
            if (ch == '/' && i + 1 < len && source[i + 1] == '*') {
                val endIdx = source.indexOf("*/", i + 2)
                if (endIdx < 0) {
                    line += countNewlines(source.substring(i))
                    i = len
                } else {
                    line += countNewlines(source.substring(i, endIdx + 2))
                    i = endIdx + 2
                }
                continue
            }

            // Single-quoted string
            if (ch == '\'') {
                val startLine = line
                val sb = StringBuilder()
                i++
                while (i < len) {
                    val c = source[i]
                    if (c == '\\' && i + 1 < len) {
                        val next = source[i + 1]
                        if (next == '\'' || next == '\\') {
                            sb.append(next)
                            i += 2
                            continue
                        }
                    }
                    if (c == '\'') {
                        i++
                        break
                    }
                    if (c == '\n') line++
                    sb.append(c)
                    i++
                }
                tokens += PhpToken(PhpTokenType.STRING_LIT, sb.toString(), startLine)
                continue
            }

            // Double-quoted string (keep raw body for escape + variable interpolation)
            if (ch == '"') {
                val startLine = line
                val sb = StringBuilder()
                i++
                while (i < len) {
                    val c = source[i]
                    if (c == '\\' && i + 1 < len) {
                        sb.append(c).append(source[i + 1])
                        if (source[i + 1] == '\n') line++
                        i += 2
                        continue
                    }
                    if (c == '"') {
                        i++
                        break
                    }
                    if (c == '\n') line++
                    sb.append(c)
                    i++
                }
                tokens += PhpToken(PhpTokenType.DSTRING_LIT, sb.toString(), startLine)
                continue
            }

            // Variable $name
            if (ch == '$') {
                val start = i
                i++
                while (i < len && isIdentPart(source[i])) i++
                val name = source.substring(start + 1, i)
                if (name.isEmpty()) {
                    throw PhpRuntimeException("Unexpected '$'", line)
                }
                tokens += PhpToken(PhpTokenType.VAR, name, line)
                continue
            }

            // Number literal
            if (ch.isDigit() || (ch == '.' && i + 1 < len && source[i + 1].isDigit())) {
                val start = i
                var isFloat = false
                if (ch == '0' && i + 1 < len && (source[i + 1] == 'x' || source[i + 1] == 'X')) {
                    i += 2
                    while (i < len && (source[i].isDigit() || source[i] in 'a'..'f' || source[i] in 'A'..'F' || source[i] == '_')) {
                        i++
                    }
                    val hexStr = source.substring(start + 2, i).replace("_", "")
                    val valLong = hexStr.toLongOrNull(16) ?: 0L
                    tokens += PhpToken(PhpTokenType.INT_LIT, valLong.toString(), line)
                    continue
                }
                while (i < len && (source[i].isDigit() || source[i] == '_')) i++
                if (i < len && source[i] == '.' && i + 1 < len && source[i + 1].isDigit()) {
                    isFloat = true
                    i++
                    while (i < len && (source[i].isDigit() || source[i] == '_')) i++
                }
                if (i < len && (source[i] == 'e' || source[i] == 'E')) {
                    isFloat = true
                    i++
                    if (i < len && (source[i] == '+' || source[i] == '-')) i++
                    while (i < len && source[i].isDigit()) i++
                }
                val numText = source.substring(start, i).replace("_", "")
                tokens += PhpToken(
                    if (isFloat) PhpTokenType.FLOAT_LIT else PhpTokenType.INT_LIT,
                    numText,
                    line
                )
                continue
            }

            // Identifier / keyword
            if (isIdentStart(ch)) {
                val start = i
                i++
                while (i < len && isIdentPart(source[i])) i++
                val ident = source.substring(start, i)
                tokens += PhpToken(PhpTokenType.IDENT, ident, line)
                continue
            }

            // Multi-char operators
            val rem = len - i
            fun matches(s: String): Boolean = rem >= s.length && source.regionMatches(i, s, 0, s.length)
            when {
                matches("===") -> { tokens += PhpToken(PhpTokenType.IDENTICAL, "===", line); i += 3 }
                matches("!==") -> { tokens += PhpToken(PhpTokenType.NOT_IDENTICAL, "!==", line); i += 3 }
                matches("<=>") -> { tokens += PhpToken(PhpTokenType.SPACESHIP, "<=>", line); i += 3 }
                matches("??=") -> { tokens += PhpToken(PhpTokenType.COALESCE_ASSIGN, "??=", line); i += 3 }
                matches("**") -> { tokens += PhpToken(PhpTokenType.POWER, "**", line); i += 2 }
                matches("++") -> { tokens += PhpToken(PhpTokenType.PLUS_PLUS, "++", line); i += 2 }
                matches("--") -> { tokens += PhpToken(PhpTokenType.MINUS_MINUS, "--", line); i += 2 }
                matches("+=") -> { tokens += PhpToken(PhpTokenType.PLUS_ASSIGN, "+=", line); i += 2 }
                matches("-=") -> { tokens += PhpToken(PhpTokenType.MINUS_ASSIGN, "-=", line); i += 2 }
                matches("*=") -> { tokens += PhpToken(PhpTokenType.STAR_ASSIGN, "*=", line); i += 2 }
                matches("/=") -> { tokens += PhpToken(PhpTokenType.SLASH_ASSIGN, "/=", line); i += 2 }
                matches("%=") -> { tokens += PhpToken(PhpTokenType.PERCENT_ASSIGN, "%=", line); i += 2 }
                matches(".=") -> { tokens += PhpToken(PhpTokenType.DOT_ASSIGN, ".=", line); i += 2 }
                matches("==") -> { tokens += PhpToken(PhpTokenType.EQ, "==", line); i += 2 }
                matches("!=") -> { tokens += PhpToken(PhpTokenType.NEQ, "!=", line); i += 2 }
                matches("<>") -> { tokens += PhpToken(PhpTokenType.NEQ, "<>", line); i += 2 }
                matches("<=") -> { tokens += PhpToken(PhpTokenType.LTE, "<=", line); i += 2 }
                matches(">=") -> { tokens += PhpToken(PhpTokenType.GTE, ">=", line); i += 2 }
                matches("&&") -> { tokens += PhpToken(PhpTokenType.AND, "&&", line); i += 2 }
                matches("||") -> { tokens += PhpToken(PhpTokenType.OR, "||", line); i += 2 }
                matches("??") -> { tokens += PhpToken(PhpTokenType.COALESCE, "??", line); i += 2 }
                matches("=>") -> { tokens += PhpToken(PhpTokenType.DOUBLE_ARROW, "=>", line); i += 2 }
                matches("->") -> { tokens += PhpToken(PhpTokenType.ARROW, "->", line); i += 2 }
                else -> {
                    val tokType = when (ch) {
                        '+' -> PhpTokenType.PLUS
                        '-' -> PhpTokenType.MINUS
                        '*' -> PhpTokenType.STAR
                        '/' -> PhpTokenType.SLASH
                        '%' -> PhpTokenType.PERCENT
                        '.' -> PhpTokenType.DOT
                        '=' -> PhpTokenType.ASSIGN
                        '<' -> PhpTokenType.LT
                        '>' -> PhpTokenType.GT
                        '!' -> PhpTokenType.BANG
                        '?' -> PhpTokenType.QUESTION
                        ':' -> PhpTokenType.COLON
                        ';' -> PhpTokenType.SEMICOLON
                        ',' -> PhpTokenType.COMMA
                        '(' -> PhpTokenType.LPAREN
                        ')' -> PhpTokenType.RPAREN
                        '{' -> PhpTokenType.LBRACE
                        '}' -> PhpTokenType.RBRACE
                        '[' -> PhpTokenType.LBRACKET
                        ']' -> PhpTokenType.RBRACKET
                        '@' -> PhpTokenType.AT
                        '|' -> PhpTokenType.PIPE
                        '\\' -> PhpTokenType.BACKSLASH
                        else -> throw PhpRuntimeException("Unexpected character '$ch'", line)
                    }
                    tokens += PhpToken(tokType, ch.toString(), line)
                    i++
                }
            }
        }

        tokens += PhpToken(PhpTokenType.EOF, "", line)
        return tokens
    }

    private fun findOpenTag(source: String, fromIndex: Int): Int {
        var idx = fromIndex
        while (idx < source.length) {
            val found = source.indexOf("<?", idx)
            if (found < 0) return -1
            if (source.startsWith("<?xml", found, ignoreCase = true)) {
                idx = found + 2
                continue
            }
            return found
        }
        return -1
    }

    private fun countNewlines(s: String): Int = s.count { it == '\n' }

    private fun isIdentStart(c: Char): Boolean = c == '_' || c.isLetter()
    private fun isIdentPart(c: Char): Boolean = c == '_' || c.isLetterOrDigit()
}
