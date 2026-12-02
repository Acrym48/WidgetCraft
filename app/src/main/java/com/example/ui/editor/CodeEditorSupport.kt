package com.example.ui.editor

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import com.example.model.WidgetProject
import com.example.model.WidgetSizePreset
import com.example.php.PhpBuiltins
import com.example.php.PhpLexer
import com.example.php.PhpParser
import com.example.php.PhpRuntimeException
import com.example.php.PhpTokenType
import com.example.ui.viewmodel.StudioCodeTab
import java.util.Locale
import kotlin.math.roundToInt

private data class SyntaxPalette(
    val keyword: Color,
    val string: Color,
    val number: Color,
    val comment: Color,
    val tagOrSelector: Color,
    val attrOrProperty: Color,
    val variableOrToken: Color,
    val functionCall: Color,
    val phpDelimiter: Color
)

private val LightSyntaxPalette = SyntaxPalette(
    keyword = Color(0xFF6750A4),
    string = Color(0xFF0F766E),
    number = Color(0xFFB45309),
    comment = Color(0xFF6B7280),
    tagOrSelector = Color(0xFF005AC1),
    attrOrProperty = Color(0xFF7C2D12),
    variableOrToken = Color(0xFF9A3412),
    functionCall = Color(0xFF0E7490),
    phpDelimiter = Color(0xFFBE123C)
)

private val DarkSyntaxPalette = SyntaxPalette(
    keyword = Color(0xFFD0BCFF),
    string = Color(0xFF5EEAD4),
    number = Color(0xFFFCD34D),
    comment = Color(0xFF9CA3AF),
    tagOrSelector = Color(0xFF93C5FD),
    attrOrProperty = Color(0xFFFDBA74),
    variableOrToken = Color(0xFFFDA4AF),
    functionCall = Color(0xFF67E8F9),
    phpDelimiter = Color(0xFFFB7185)
)

class CodeSyntaxVisualTransformation(
    private val tab: StudioCodeTab,
    private val isDark: Boolean
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val highlighted = CodeHighlighter.highlight(
            code = text.text,
            tab = tab,
            isDark = isDark
        )
        return TransformedText(highlighted, OffsetMapping.Identity)
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CodeSyntaxVisualTransformation) return false
        return tab == other.tab && isDark == other.isDark
    }

    override fun hashCode(): Int = 31 * tab.hashCode() + isDark.hashCode()
}

object CodeHighlighter {

    private val HTML_COMMENT_REGEX = Regex("<!--[\\s\\S]*?-->")
    private val PHP_BLOCK_REGEX = Regex("<\\?(?:php|=)?[\\s\\S]*?(?:\\?>|$)", RegexOption.IGNORE_CASE)
    private val HTML_TAG_REGEX = Regex("</?[a-zA-Z][a-zA-Z0-9:-]*(?:\\s+[^<>]*?)?/?>")
    private val HTML_ATTR_REGEX = Regex("([a-zA-Z_:][a-zA-Z0-9_.:-]*)(\\s*=\\s*)(\"[^\"]*\"|'[^']*')")

    private val BLOCK_COMMENT_REGEX = Regex("/\\*[\\s\\S]*?\\*/")
    private val LINE_COMMENT_REGEX = Regex("//[^\\n]*")
    private val HASH_COMMENT_REGEX = Regex("#[^\\n]*")
    private val STRING_REGEX = Regex("\"(?:\\\\.|[^\"\\\\\\n])*\"|'(?:\\\\.|[^'\\\\\\n])*'|`(?:\\\\.|[^`\\\\])*`")
    private val NUMBER_REGEX = Regex("\\b\\d+(?:\\.\\d+)?(?:px|rem|em|vh|vw|vmin|vmax|%|ms|s|deg)?\\b")

    private val CSS_VAR_REGEX = Regex("--[a-zA-Z0-9_-]+")
    private val CSS_PROP_REGEX = Regex("([a-zA-Z-]+)(?=\\s*:)")
    private val CSS_SELECTOR_REGEX = Regex("(?m)^\\s*([.#@]?[a-zA-Z0-9_.*:#\\-\\[\\]=,\"'\\s>+~()]+)(?=\\s*\\{)")

    private val JS_KEYWORDS = Regex(
        "\\b(?:const|let|var|function|return|if|else|for|while|do|switch|case|default|break|continue|try|catch|finally|throw|new|typeof|instanceof|async|await|class|extends|import|export|true|false|null|undefined|this|window|document|WidgetCraft)\\b"
    )
    private val PHP_KEYWORDS = Regex(
        "\\b(?:abstract|and|array|as|break|callable|case|catch|class|const|continue|declare|default|do|echo|else|elseif|empty|endfor|endforeach|endif|endswitch|endwhile|extends|final|finally|fn|for|foreach|function|global|if|implements|include|include_once|instanceof|isset|list|match|namespace|new|or|print|private|protected|public|require|require_once|return|static|switch|throw|trait|try|unset|use|var|while|xor|true|false|null|TRUE|FALSE|NULL)\\b"
    )
    private val PHP_VAR_REGEX = Regex("\\$[a-zA-Z_][a-zA-Z0-9_]*")
    private val FUNC_CALL_REGEX = Regex("\\b([a-zA-Z_][a-zA-Z0-9_]*)\\s*(?=\\()")

    fun highlight(code: String, tab: StudioCodeTab, isDark: Boolean): AnnotatedString {
        if (code.isEmpty()) return AnnotatedString("")
        val palette = if (isDark) DarkSyntaxPalette else LightSyntaxPalette
        val builder = AnnotatedString.Builder(code)

        when (tab) {
            StudioCodeTab.HTML -> applyHtmlSpans(code, palette, builder)
            StudioCodeTab.CSS -> applyCssSpans(code, palette, builder)
            StudioCodeTab.JS -> applyJsSpans(code, palette, builder)
            StudioCodeTab.PHP -> applyPhpSpans(code, 0, code.length, palette, builder)
            StudioCodeTab.SETTINGS -> Unit
        }
        return builder.toAnnotatedString()
    }

    private fun applyHtmlSpans(
        code: String,
        palette: SyntaxPalette,
        builder: AnnotatedString.Builder
    ) {
        HTML_TAG_REGEX.findAll(code).forEach { tagMatch ->
            val tagText = tagMatch.value
            val start = tagMatch.range.first
            val nameEnd = Regex("</?[a-zA-Z0-9:-]+").find(tagText)?.range?.last?.plus(1) ?: tagText.length
            builder.addStyle(
                SpanStyle(color = palette.tagOrSelector, fontWeight = FontWeight.SemiBold),
                start,
                start + nameEnd
            )
            if (tagText.endsWith("/>")) {
                builder.addStyle(
                    SpanStyle(color = palette.tagOrSelector, fontWeight = FontWeight.SemiBold),
                    start + tagText.length - 2,
                    start + tagText.length
                )
            } else if (tagText.endsWith(">")) {
                builder.addStyle(
                    SpanStyle(color = palette.tagOrSelector, fontWeight = FontWeight.SemiBold),
                    start + tagText.length - 1,
                    start + tagText.length
                )
            }
            HTML_ATTR_REGEX.findAll(tagText).forEach { attrMatch ->
                val attrNameGroup = attrMatch.groups[1]
                val valGroup = attrMatch.groups[3]
                if (attrNameGroup != null) {
                    builder.addStyle(
                        SpanStyle(color = palette.attrOrProperty),
                        start + attrNameGroup.range.first,
                        start + attrNameGroup.range.last + 1
                    )
                }
                if (valGroup != null) {
                    builder.addStyle(
                        SpanStyle(color = palette.string),
                        start + valGroup.range.first,
                        start + valGroup.range.last + 1
                    )
                }
            }
        }

        CSS_VAR_REGEX.findAll(code).forEach { m ->
            builder.addStyle(
                SpanStyle(color = palette.variableOrToken),
                m.range.first,
                m.range.last + 1
            )
        }

        HTML_COMMENT_REGEX.findAll(code).forEach { m ->
            builder.addStyle(
                SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic),
                m.range.first,
                m.range.last + 1
            )
        }

        PHP_BLOCK_REGEX.findAll(code).forEach { m ->
            applyPhpSpans(code, m.range.first, m.range.last + 1, palette, builder)
        }
    }

    private fun applyCssSpans(
        code: String,
        palette: SyntaxPalette,
        builder: AnnotatedString.Builder
    ) {
        CSS_SELECTOR_REGEX.findAll(code).forEach { m ->
            val grp = m.groups[1] ?: return@forEach
            builder.addStyle(
                SpanStyle(color = palette.tagOrSelector, fontWeight = FontWeight.SemiBold),
                grp.range.first,
                grp.range.last + 1
            )
        }
        CSS_PROP_REGEX.findAll(code).forEach { m ->
            val grp = m.groups[1] ?: return@forEach
            builder.addStyle(
                SpanStyle(color = palette.attrOrProperty),
                grp.range.first,
                grp.range.last + 1
            )
        }
        CSS_VAR_REGEX.findAll(code).forEach { m ->
            builder.addStyle(
                SpanStyle(color = palette.variableOrToken, fontWeight = FontWeight.Medium),
                m.range.first,
                m.range.last + 1
            )
        }
        NUMBER_REGEX.findAll(code).forEach { m ->
            builder.addStyle(
                SpanStyle(color = palette.number),
                m.range.first,
                m.range.last + 1
            )
        }
        STRING_REGEX.findAll(code).forEach { m ->
            builder.addStyle(
                SpanStyle(color = palette.string),
                m.range.first,
                m.range.last + 1
            )
        }
        BLOCK_COMMENT_REGEX.findAll(code).forEach { m ->
            builder.addStyle(
                SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic),
                m.range.first,
                m.range.last + 1
            )
        }
    }

    private fun applyJsSpans(
        code: String,
        palette: SyntaxPalette,
        builder: AnnotatedString.Builder
    ) {
        FUNC_CALL_REGEX.findAll(code).forEach { m ->
            val grp = m.groups[1] ?: return@forEach
            builder.addStyle(
                SpanStyle(color = palette.functionCall),
                grp.range.first,
                grp.range.last + 1
            )
        }
        JS_KEYWORDS.findAll(code).forEach { m ->
            builder.addStyle(
                SpanStyle(color = palette.keyword, fontWeight = FontWeight.SemiBold),
                m.range.first,
                m.range.last + 1
            )
        }
        NUMBER_REGEX.findAll(code).forEach { m ->
            builder.addStyle(
                SpanStyle(color = palette.number),
                m.range.first,
                m.range.last + 1
            )
        }
        STRING_REGEX.findAll(code).forEach { m ->
            builder.addStyle(
                SpanStyle(color = palette.string),
                m.range.first,
                m.range.last + 1
            )
        }
        LINE_COMMENT_REGEX.findAll(code).forEach { m ->
            builder.addStyle(
                SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic),
                m.range.first,
                m.range.last + 1
            )
        }
        BLOCK_COMMENT_REGEX.findAll(code).forEach { m ->
            builder.addStyle(
                SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic),
                m.range.first,
                m.range.last + 1
            )
        }
    }

    private fun applyPhpSpans(
        fullText: String,
        start: Int,
        end: Int,
        palette: SyntaxPalette,
        builder: AnnotatedString.Builder
    ) {
        val slice = fullText.substring(start, end)
        Regex("<\\?(?:php|=)?|\\?>", RegexOption.IGNORE_CASE).findAll(slice).forEach { m ->
            builder.addStyle(
                SpanStyle(color = palette.phpDelimiter, fontWeight = FontWeight.Bold),
                start + m.range.first,
                start + m.range.last + 1
            )
        }
        FUNC_CALL_REGEX.findAll(slice).forEach { m ->
            val grp = m.groups[1] ?: return@forEach
            builder.addStyle(
                SpanStyle(color = palette.functionCall),
                start + grp.range.first,
                start + grp.range.last + 1
            )
        }
        PHP_KEYWORDS.findAll(slice).forEach { m ->
            builder.addStyle(
                SpanStyle(color = palette.keyword, fontWeight = FontWeight.SemiBold),
                start + m.range.first,
                start + m.range.last + 1
            )
        }
        PHP_VAR_REGEX.findAll(slice).forEach { m ->
            builder.addStyle(
                SpanStyle(color = palette.variableOrToken, fontWeight = FontWeight.Medium),
                start + m.range.first,
                start + m.range.last + 1
            )
        }
        NUMBER_REGEX.findAll(slice).forEach { m ->
            builder.addStyle(
                SpanStyle(color = palette.number),
                start + m.range.first,
                start + m.range.last + 1
            )
        }
        STRING_REGEX.findAll(slice).forEach { m ->
            builder.addStyle(
                SpanStyle(color = palette.string),
                start + m.range.first,
                start + m.range.last + 1
            )
        }
        LINE_COMMENT_REGEX.findAll(slice).forEach { m ->
            builder.addStyle(
                SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic),
                start + m.range.first,
                start + m.range.last + 1
            )
        }
        HASH_COMMENT_REGEX.findAll(slice).forEach { m ->
            builder.addStyle(
                SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic),
                start + m.range.first,
                start + m.range.last + 1
            )
        }
        BLOCK_COMMENT_REGEX.findAll(slice).forEach { m ->
            builder.addStyle(
                SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic),
                start + m.range.first,
                start + m.range.last + 1
            )
        }
    }
}

enum class LintSeverity {
    ERROR,
    WARNING
}

data class LintDiagnostic(
    val tab: StudioCodeTab,
    val line: Int,
    val message: String,
    val severity: LintSeverity
)

object CodeLinter {

    val KNOWN_MD_TOKENS: Set<String> = setOf(
        "--md-primary",
        "--md-on-primary",
        "--md-primary-container",
        "--md-on-primary-container",
        "--md-secondary",
        "--md-on-secondary",
        "--md-secondary-container",
        "--md-on-secondary-container",
        "--md-tertiary",
        "--md-on-tertiary",
        "--md-tertiary-container",
        "--md-on-tertiary-container",
        "--md-background",
        "--md-on-background",
        "--md-surface",
        "--md-surface-container-lowest",
        "--md-surface-container-low",
        "--md-surface-container",
        "--md-surface-container-high",
        "--md-surface-container-highest",
        "--md-on-surface",
        "--md-on-surface-variant",
        "--md-outline",
        "--md-outline-variant",
        "--md-error",
        "--md-on-error",
        "--md-error-container",
        "--md-text-scale"
    )

    private val PHP_LANGUAGE_CONSTRUCTS = setOf(
        "if", "elseif", "else", "while", "for", "foreach", "switch", "match",
        "catch", "fn", "function", "array", "list", "isset", "empty", "unset",
        "echo", "print", "return", "throw", "include", "include_once",
        "require", "require_once", "eval", "exit", "die", "new"
    )

    private val HTML_VOID_TAGS = setOf(
        "area", "base", "br", "col", "embed", "hr", "img", "input",
        "link", "meta", "param", "source", "track", "wbr", "path",
        "circle", "rect", "line", "polygon", "polyline", "stop", "use"
    )

    private val VAR_MD_USAGE_REGEX = Regex("var\\(\\s*(--md-[a-zA-Z0-9_-]*|\\s*|[a-zA-Z0-9_-]*)\\s*(?:,|\\))")
    private val CUSTOM_MD_DECL_REGEX = Regex("(--md-[a-zA-Z0-9_-]+)\\s*:")
    private val LINE_EXTRACT_REGEX = Regex("строка\\s+(\\d+)")

    fun lint(
        htmlCode: String,
        cssCode: String,
        jsCode: String,
        phpCode: String
    ): List<LintDiagnostic> {
        val out = mutableListOf<LintDiagnostic>()
        val customDeclaredMd = CUSTOM_MD_DECL_REGEX.findAll(cssCode)
            .map { it.groupValues[1] }
            .toSet()
        val validMdTokens = KNOWN_MD_TOKENS + customDeclaredMd

        // 1. CSS checks: broken var(--md-*) & balanced delimiters
        lintMdVars(cssCode, StudioCodeTab.CSS, validMdTokens, out)
        lintBalancedDelimiters(cssCode, StudioCodeTab.CSS, out)

        // 2. HTML checks: syntax (unclosed tags / PHP blocks / var(--md-*))
        lintMdVars(htmlCode, StudioCodeTab.HTML, validMdTokens, out)
        lintHtmlTags(htmlCode, out)
        if (htmlCode.contains("<?")) {
            lintPhpSource(htmlCode, startInPhpMode = false, tab = StudioCodeTab.HTML, out = out)
        }

        // 3. JS checks: balanced delimiters / unclosed strings
        lintBalancedDelimiters(jsCode, StudioCodeTab.JS, out)

        // 4. PHP checks: parser syntax errors, unknown functions, var(--md-*)
        if (phpCode.isNotBlank()) {
            lintMdVars(phpCode, StudioCodeTab.PHP, validMdTokens, out)
            val startInPhp = !phpCode.contains("<?php", ignoreCase = true) && !phpCode.contains("<?=")
            lintPhpSource(phpCode, startInPhpMode = startInPhp, tab = StudioCodeTab.PHP, out = out)
        }

        return out
    }

    private fun lintMdVars(
        code: String,
        tab: StudioCodeTab,
        validTokens: Set<String>,
        out: MutableList<LintDiagnostic>
    ) {
        VAR_MD_USAGE_REGEX.findAll(code).forEach { match ->
            val tokenName = match.groupValues[1].trim()
            val line = lineAtOffset(code, match.range.first)
            when {
                tokenName.isEmpty() -> out += LintDiagnostic(
                    tab = tab,
                    line = line,
                    message = "Пустое имя CSS-переменной внутри var()",
                    severity = LintSeverity.ERROR
                )
                tokenName.startsWith("--md-") && tokenName !in validTokens -> out += LintDiagnostic(
                    tab = tab,
                    line = line,
                    message = "Неизвестный токен Material You: $tokenName",
                    severity = LintSeverity.WARNING
                )
            }
        }
    }

    private fun lintPhpSource(
        source: String,
        startInPhpMode: Boolean,
        tab: StudioCodeTab,
        out: MutableList<LintDiagnostic>
    ) {
        val tokens = runCatching {
            PhpLexer.tokenizeTemplate(source, startInPhpMode = startInPhpMode)
        }.getOrElse { err ->
            out += LintDiagnostic(
                tab = tab,
                line = 1,
                message = "Лексическая ошибка PHP: ${err.message ?: "некорректный код"}",
                severity = LintSeverity.ERROR
            )
            return
        }

        // Check syntax via PhpParser
        try {
            PhpParser(tokens).parseProgram()
        } catch (e: PhpRuntimeException) {
            out += LintDiagnostic(
                tab = tab,
                line = e.line.coerceAtLeast(1),
                message = e.message ?: "Синтаксическая ошибка PHP",
                severity = LintSeverity.ERROR
            )
        } catch (e: Exception) {
            val extractedLine = LINE_EXTRACT_REGEX.find(e.message.orEmpty())
                ?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 1
            out += LintDiagnostic(
                tab = tab,
                line = extractedLine,
                message = e.message ?: "Синтаксическая ошибка PHP",
                severity = LintSeverity.ERROR
            )
        }

        // Collect user-defined function names
        val userFunctions = mutableSetOf<String>()
        for (i in 0 until tokens.size - 1) {
            if (tokens[i].type == PhpTokenType.IDENT &&
                tokens[i].text.equals("function", ignoreCase = true) &&
                tokens[i + 1].type == PhpTokenType.IDENT
            ) {
                userFunctions += tokens[i + 1].text.lowercase(Locale.US)
            }
        }

        // Check unknown PHP function calls
        for (i in 0 until tokens.size - 1) {
            val cur = tokens[i]
            val next = tokens[i + 1]
            if (cur.type != PhpTokenType.IDENT || next.type != PhpTokenType.LPAREN) continue

            val prev = if (i > 0) tokens[i - 1] else null
            if (prev?.type == PhpTokenType.ARROW) continue
            if (prev?.type == PhpTokenType.IDENT &&
                (prev.text.equals("function", ignoreCase = true) || prev.text.equals("new", ignoreCase = true))
            ) {
                continue
            }

            val lower = cur.text.lowercase(Locale.US)
            if (lower in PHP_LANGUAGE_CONSTRUCTS ||
                lower in userFunctions ||
                lower in PhpBuiltins.supportedFunctionNames
            ) {
                continue
            }

            out += LintDiagnostic(
                tab = tab,
                line = cur.line.coerceAtLeast(1),
                message = "Неизвестная PHP-функция: ${cur.text}()",
                severity = LintSeverity.WARNING
            )
        }
    }

    private fun lintBalancedDelimiters(
        code: String,
        tab: StudioCodeTab,
        out: MutableList<LintDiagnostic>
    ) {
        if (code.isBlank()) return
        val stack = ArrayDeque<Pair<Char, Int>>()
        var i = 0
        var line = 1
        var quote: Char? = null
        var quoteStartLine = 1
        var inLineComment = false
        var inBlockComment = false
        var blockCommentStartLine = 1

        while (i < code.length) {
            val ch = code[i]
            val next = if (i + 1 < code.length) code[i + 1] else '\u0000'

            if (ch == '\n') {
                line++
                if (inLineComment) inLineComment = false
                if (quote == '\'' || quote == '"') {
                    out += LintDiagnostic(
                        tab = tab,
                        line = quoteStartLine,
                        message = "Незакрытая строковая кавычка $quote",
                        severity = LintSeverity.ERROR
                    )
                    quote = null
                }
                i++
                continue
            }

            if (inLineComment) {
                i++
                continue
            }
            if (inBlockComment) {
                if (ch == '*' && next == '/') {
                    inBlockComment = false
                    i += 2
                } else {
                    i++
                }
                continue
            }
            if (quote != null) {
                if (ch == '\\') {
                    i += 2
                    continue
                }
                if (ch == quote) {
                    quote = null
                }
                i++
                continue
            }

            if (ch == '/' && next == '*') {
                inBlockComment = true
                blockCommentStartLine = line
                i += 2
                continue
            }
            if (tab == StudioCodeTab.JS && ch == '/' && next == '/') {
                inLineComment = true
                i += 2
                continue
            }

            if (ch == '"' || ch == '\'' || (tab == StudioCodeTab.JS && ch == '`')) {
                quote = ch
                quoteStartLine = line
                i++
                continue
            }

            when (ch) {
                '{', '(', '[' -> stack.addLast(ch to line)
                '}', ')', ']' -> {
                    val expectedOpen = when (ch) {
                        '}' -> '{'
                        ')' -> '('
                        else -> '['
                    }
                    if (stack.isEmpty()) {
                        out += LintDiagnostic(
                            tab = tab,
                            line = line,
                            message = "Лишняя закрывающая скобка '$ch'",
                            severity = LintSeverity.ERROR
                        )
                    } else {
                        val (openCh, openLine) = stack.removeLast()
                        if (openCh != expectedOpen) {
                            out += LintDiagnostic(
                                tab = tab,
                                line = line,
                                message = "Ожидалась пара для '$openCh' (строка $openLine), встречено '$ch'",
                                severity = LintSeverity.ERROR
                            )
                        }
                    }
                }
            }
            i++
        }

        if (quote != null) {
            out += LintDiagnostic(
                tab = tab,
                line = quoteStartLine,
                message = "Незакрытая строка ($quote)",
                severity = LintSeverity.ERROR
            )
        }
        if (inBlockComment) {
            out += LintDiagnostic(
                tab = tab,
                line = blockCommentStartLine,
                message = "Незакрытый комментарий /* ... */",
                severity = LintSeverity.ERROR
            )
        }
        while (stack.isNotEmpty()) {
            val (openCh, openLine) = stack.removeLast()
            out += LintDiagnostic(
                tab = tab,
                line = openLine,
                message = "Незакрытая скобка '$openCh'",
                severity = LintSeverity.ERROR
            )
        }
    }

    private fun lintHtmlTags(html: String, out: MutableList<LintDiagnostic>) {
        if (html.isBlank()) return
        val stripped = stripHtmlOpaqueBlocks(html)
        val tagStack = ArrayDeque<Pair<String, Int>>()
        var i = 0
        while (i < stripped.length) {
            if (stripped[i] != '<') {
                i++
                continue
            }
            val closeIdx = findTagEndOutsideQuotes(stripped, i + 1)
            if (closeIdx < 0) {
                out += LintDiagnostic(
                    tab = StudioCodeTab.HTML,
                    line = lineAtOffset(stripped, i),
                    message = "Незакрытый HTML-тег '<'",
                    severity = LintSeverity.ERROR
                )
                break
            }
            val rawTag = stripped.substring(i + 1, closeIdx).trim()
            val line = lineAtOffset(stripped, i)
            i = closeIdx + 1

            if (rawTag.isEmpty() || rawTag.startsWith("!") || rawTag.startsWith("?")) continue
            if (rawTag.startsWith("/")) {
                val closeName = rawTag.drop(1).trim().takeWhile { it.isLetterOrDigit() || it == '-' || it == ':' }
                    .lowercase(Locale.US)
                if (closeName.isEmpty() || closeName in HTML_VOID_TAGS) continue
                if (tagStack.isEmpty()) {
                    out += LintDiagnostic(
                        tab = StudioCodeTab.HTML,
                        line = line,
                        message = "Лишний закрывающий тег </$closeName>",
                        severity = LintSeverity.WARNING
                    )
                } else {
                    val top = tagStack.last()
                    if (top.first == closeName) {
                        tagStack.removeLast()
                    } else {
                        val matchIdx = tagStack.indexOfLast { it.first == closeName }
                        if (matchIdx >= 0) {
                            while (tagStack.size - 1 > matchIdx) {
                                val unclosed = tagStack.removeLast()
                                out += LintDiagnostic(
                                    tab = StudioCodeTab.HTML,
                                    line = unclosed.second,
                                    message = "Незакрытый тег <${unclosed.first}>",
                                    severity = LintSeverity.WARNING
                                )
                            }
                            tagStack.removeLast()
                        } else {
                            out += LintDiagnostic(
                                tab = StudioCodeTab.HTML,
                                line = line,
                                message = "Закрывающий тег </$closeName> не имеет открывающего",
                                severity = LintSeverity.WARNING
                            )
                        }
                    }
                }
            } else {
                val tagName = rawTag.takeWhile { it.isLetterOrDigit() || it == '-' || it == ':' }
                    .lowercase(Locale.US)
                val selfClosing = rawTag.endsWith("/")
                if (tagName.isNotEmpty() && !selfClosing && tagName !in HTML_VOID_TAGS) {
                    tagStack.addLast(tagName to line)
                }
            }
        }
        while (tagStack.isNotEmpty()) {
            val (tag, line) = tagStack.removeLast()
            out += LintDiagnostic(
                tab = StudioCodeTab.HTML,
                line = line,
                message = "Незакрытый тег <$tag>",
                severity = LintSeverity.WARNING
            )
        }
    }

    private fun stripHtmlOpaqueBlocks(html: String): String {
        val masked = StringBuilder(html)
        fun maskMatches(regex: Regex) {
            regex.findAll(masked).forEach { m ->
                for (pos in m.range) {
                    if (masked[pos] != '\n') masked[pos] = ' '
                }
            }
        }
        maskMatches(Regex("<!--[\\s\\S]*?-->"))
        maskMatches(Regex("<\\?(?:php|=)?[\\s\\S]*?(?:\\?>|$)", RegexOption.IGNORE_CASE))
        maskMatches(Regex("<script\\b[^>]*>[\\s\\S]*?</script>", RegexOption.IGNORE_CASE))
        maskMatches(Regex("<style\\b[^>]*>[\\s\\S]*?</style>", RegexOption.IGNORE_CASE))
        return masked.toString()
    }

    private fun findTagEndOutsideQuotes(text: String, startIndex: Int): Int {
        var i = startIndex
        var quote: Char? = null
        while (i < text.length) {
            val ch = text[i]
            if (quote != null) {
                if (ch == quote) quote = null
            } else {
                if (ch == '"' || ch == '\'') quote = ch
                else if (ch == '>') return i
            }
            i++
        }
        return -1
    }

    private fun lineAtOffset(text: String, offset: Int): Int {
        var line = 1
        val limit = offset.coerceIn(0, text.length)
        for (i in 0 until limit) {
            if (text[i] == '\n') line++
        }
        return line
    }
}

data class AutocompleteSuggestion(
    val label: String,
    val insertText: String,
    val detail: String,
    val replaceLength: Int
)

object CodeAutocomplete {

    private val MD_TOKEN_LIST = CodeLinter.KNOWN_MD_TOKENS.sorted()
    private val PHP_GLOBALS = listOf(
        "\$_WIDGET['title']",
        "\$_WIDGET['size']",
        "\$_WIDGET_STATE['count']"
    )
    private val JS_BRIDGE_SUGGESTIONS = listOf(
        Triple("WidgetCraft.refresh()", "WidgetCraft.refresh()", "Перерисовать виджет"),
        Triple("WidgetCraft.openApp('widgets')", "WidgetCraft.openApp('widgets')", "Открыть приложение"),
        Triple("WidgetCraft.getTheme()", "WidgetCraft.getTheme()", "Палитра и тема"),
        Triple("WidgetCraft.getDevice()", "WidgetCraft.getDevice()", "Параметры экрана"),
        Triple("WidgetCraft.postMessage('k', 'v')", "WidgetCraft.postMessage('key', 'value')", "Сохранить в состояние"),
        Triple("window.onWidgetUpdate", "window.onWidgetUpdate = () => {\n  \n};", "Хук тика")
    )

    fun suggest(
        text: String,
        cursor: Int,
        tab: StudioCodeTab
    ): List<AutocompleteSuggestion> {
        val safeCursor = cursor.coerceIn(0, text.length)
        val beforeCursor = text.substring(0, safeCursor)

        if (tab == StudioCodeTab.SETTINGS) return emptyList()

        // 1. CSS --md-* tokens (CSS / HTML / PHP)
        val tokenPrefixMatch = Regex("(?:var\\()?(--[a-zA-Z0-9_-]*)$").find(beforeCursor)
        if (tokenPrefixMatch != null && (tab == StudioCodeTab.CSS || tab == StudioCodeTab.HTML || tab == StudioCodeTab.PHP)) {
            val rawTyped = tokenPrefixMatch.groupValues[1]
            val insideVar = beforeCursor.endsWith("var($rawTyped")
            return MD_TOKEN_LIST
                .filter { it.startsWith(rawTyped, ignoreCase = true) }
                .take(8)
                .map { token ->
                    val insert = if (insideVar) "$token)" else if (tab == StudioCodeTab.CSS) "var($token)" else token
                    val replaceLen = if (insideVar) rawTyped.length else rawTyped.length
                    AutocompleteSuggestion(
                        label = token,
                        insertText = insert,
                        detail = "Токен MD3",
                        replaceLength = replaceLen
                    )
                }
        }

        // 2. PHP variables ($_) and PHP builtin functions
        val insideHtmlPhp = tab == StudioCodeTab.HTML && isInsidePhpBlock(beforeCursor)
        if (tab == StudioCodeTab.PHP || insideHtmlPhp) {
            val varMatch = Regex("(\\$[a-zA-Z0-9_]*)$").find(beforeCursor)
            if (varMatch != null) {
                val prefix = varMatch.groupValues[1]
                return PHP_GLOBALS
                    .filter { it.startsWith(prefix, ignoreCase = true) }
                    .map { globalExpr ->
                        AutocompleteSuggestion(
                            label = globalExpr,
                            insertText = globalExpr,
                            detail = "Суперглобал",
                            replaceLength = prefix.length
                        )
                    }
            }

            val fnMatch = Regex("([a-zA-Z_][a-zA-Z0-9_]*)$").find(beforeCursor)
            if (fnMatch != null) {
                val prefix = fnMatch.groupValues[1]
                if (prefix.length >= 2) {
                    return PhpBuiltins.supportedFunctionNames
                        .filter { it.startsWith(prefix, ignoreCase = true) }
                        .sorted()
                        .take(8)
                        .map { fnName ->
                            AutocompleteSuggestion(
                                label = "$fnName()",
                                insertText = "$fnName()",
                                detail = "PHP",
                                replaceLength = prefix.length
                            )
                        }
                }
            }
        }

        // 3. JS bridge helpers
        if (tab == StudioCodeTab.JS) {
            val jsPrefixMatch = Regex("([a-zA-Z_.][a-zA-Z0-9_.]*)$").find(beforeCursor)
            if (jsPrefixMatch != null) {
                val prefix = jsPrefixMatch.groupValues[1]
                if (prefix.length >= 2) {
                    return JS_BRIDGE_SUGGESTIONS
                        .filter { (label, _, _) -> label.contains(prefix, ignoreCase = true) }
                        .take(6)
                        .map { (label, insert, detail) ->
                            AutocompleteSuggestion(
                                label = label,
                                insertText = insert,
                                detail = detail,
                                replaceLength = prefix.length
                            )
                        }
                }
            }
        }

        return emptyList()
    }

    fun applySuggestion(
        text: String,
        cursor: Int,
        suggestion: AutocompleteSuggestion
    ): Pair<String, Int> {
        val safeCursor = cursor.coerceIn(0, text.length)
        val replaceStart = (safeCursor - suggestion.replaceLength).coerceIn(0, safeCursor)
        val nextText = text.substring(0, replaceStart) + suggestion.insertText + text.substring(safeCursor)
        val nextCursor = if (suggestion.insertText.endsWith("()")) {
            replaceStart + suggestion.insertText.length - 1
        } else {
            replaceStart + suggestion.insertText.length
        }
        return nextText to nextCursor
    }

    private fun isInsidePhpBlock(beforeCursor: String): Boolean {
        val lastOpen = beforeCursor.lastIndexOf("<?")
        if (lastOpen < 0) return false
        val lastClose = beforeCursor.lastIndexOf("?>")
        return lastOpen > lastClose
    }
}

object CssResizeAdapter {

    private val PX_VALUE_REGEX = Regex("(-?\\d+(?:\\.\\d+)?)px")

    private fun baseWidthDp(preset: WidgetSizePreset): Float = when (preset) {
        WidgetSizePreset.ONE_BY_ONE -> 110f
        WidgetSizePreset.TWO_BY_TWO -> 180f
        WidgetSizePreset.FOUR_BY_TWO -> 330f
        WidgetSizePreset.FOUR_BY_FOUR -> 330f
        WidgetSizePreset.FREE -> 240f
    }

    private fun baseHeightDp(preset: WidgetSizePreset): Float = when (preset) {
        WidgetSizePreset.ONE_BY_ONE -> 110f
        WidgetSizePreset.TWO_BY_TWO -> 180f
        WidgetSizePreset.FOUR_BY_TWO -> 170f
        WidgetSizePreset.FOUR_BY_FOUR -> 330f
        WidgetSizePreset.FREE -> 180f
    }

    fun adaptCssForSizeChange(
        cssCode: String,
        fromPreset: WidgetSizePreset,
        toPreset: WidgetSizePreset
    ): String {
        if (cssCode.isBlank() || fromPreset == toPreset) return cssCode

        val fromMinDim = minOf(baseWidthDp(fromPreset), baseHeightDp(fromPreset))
        val toMinDim = minOf(baseWidthDp(toPreset), baseHeightDp(toPreset))
        val scale = (toMinDim / fromMinDim).coerceIn(0.60f, 1.85f)

        var adapted = PX_VALUE_REGEX.replace(cssCode) { match ->
            val rawNum = match.groupValues[1].toFloatOrNull() ?: return@replace match.value
            val absNum = kotlin.math.abs(rawNum)
            // Keep hairline borders (<= 1.5px) and pill radii (>= 500px) intact
            if (absNum <= 1.5f || absNum >= 500f) {
                match.value
            } else {
                val scaled = (rawNum * scale).roundToInt().let {
                    if (rawNum > 0f) it.coerceAtLeast(2) else it
                }
                "${scaled}px"
            }
        }

        val fromWide = fromPreset == WidgetSizePreset.FOUR_BY_TWO
        val toCompactSquare = toPreset == WidgetSizePreset.ONE_BY_ONE || toPreset == WidgetSizePreset.TWO_BY_TWO
        if (fromWide && toCompactSquare) {
            adapted = adapted.replace("grid-template-columns: 1fr 1fr", "grid-template-columns: 1fr")
        } else if (!fromWide && toPreset == WidgetSizePreset.FOUR_BY_TWO) {
            adapted = adapted.replace("grid-template-columns: 1fr;", "grid-template-columns: 1fr 1fr;")
        }
        return adapted
    }
}

data class WidgetSearchMatch(
    val matchedInCodeTab: String? = null
)

fun matchesWidgetSearch(widget: WidgetProject, query: String): WidgetSearchMatch? {
    val q = query.trim()
    if (q.isEmpty()) return WidgetSearchMatch(matchedInCodeTab = null)
    if (widget.title.contains(q, ignoreCase = true) ||
        widget.description.contains(q, ignoreCase = true)
    ) {
        return WidgetSearchMatch(matchedInCodeTab = null)
    }
    return when {
        widget.phpCode.contains(q, ignoreCase = true) -> WidgetSearchMatch("PHP")
        widget.htmlCode.contains(q, ignoreCase = true) -> WidgetSearchMatch("HTML")
        widget.cssCode.contains(q, ignoreCase = true) -> WidgetSearchMatch("CSS")
        widget.jsCode.contains(q, ignoreCase = true) -> WidgetSearchMatch("JS")
        else -> null
    }
}
