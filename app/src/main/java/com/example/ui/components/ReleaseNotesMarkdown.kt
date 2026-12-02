package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

sealed interface ReleaseMarkdownBlock {
    data class Heading(val level: Int, val text: String) : ReleaseMarkdownBlock
    data class Paragraph(val text: String) : ReleaseMarkdownBlock
    data class BulletItem(
        val text: String,
        val indentLevel: Int = 0,
        val checked: Boolean? = null
    ) : ReleaseMarkdownBlock

    data class NumberedItem(
        val number: String,
        val text: String,
        val indentLevel: Int = 0
    ) : ReleaseMarkdownBlock

    data class Blockquote(val text: String) : ReleaseMarkdownBlock
    data class CodeBlock(val code: String, val language: String = "") : ReleaseMarkdownBlock
    data object Divider : ReleaseMarkdownBlock
}

sealed interface MarkdownInlineToken {
    data class Text(val value: String) : MarkdownInlineToken
    data class Bold(val children: List<MarkdownInlineToken>) : MarkdownInlineToken
    data class Italic(val children: List<MarkdownInlineToken>) : MarkdownInlineToken
    data class BoldItalic(val children: List<MarkdownInlineToken>) : MarkdownInlineToken
    data class Strikethrough(val children: List<MarkdownInlineToken>) : MarkdownInlineToken
    data class Code(val value: String) : MarkdownInlineToken
    data class Link(val label: String, val url: String) : MarkdownInlineToken
}

private val HTML_COMMENT_REGEX = Regex("<!--.*?-->", setOf(RegexOption.DOT_MATCHES_ALL))
private val HEADING_REGEX = Regex("^(#{1,6})\\s+(.+?)\\s*#*$")
private val BULLET_REGEX = Regex("^(\\s*)[-*+]\\s+(.*)$")
private val TASK_PREFIX_REGEX = Regex("^\\[([xX ])]\\s+(.*)$")
private val ORDERED_REGEX = Regex("^(\\s*)(\\d+)\\.\\s+(.*)$")
private val HORIZONTAL_RULE_REGEX = Regex("^\\s*([-*_])(?:\\s*\\1){2,}\\s*$")
private val CODE_FENCE_REGEX = Regex("^\\s*(```|~~~)\\s*([A-Za-z0-9_+-]*)\\s*$")

internal fun parseMarkdownBlocks(rawMarkdown: String): List<ReleaseMarkdownBlock> {
    val normalized = rawMarkdown
        .replace("\r\n", "\n")
        .replace("\r", "\n")
        .replace(HTML_COMMENT_REGEX, "")
        .trim()
    if (normalized.isEmpty()) return emptyList()

    val lines = normalized.split('\n')
    val blocks = mutableListOf<ReleaseMarkdownBlock>()
    val paragraphLines = mutableListOf<String>()
    val quoteLines = mutableListOf<String>()

    var index = 0

    fun flushParagraph() {
        if (paragraphLines.isNotEmpty()) {
            val joined = paragraphLines.joinToString("\n") { it.trimEnd() }.trim()
            if (joined.isNotEmpty()) {
                blocks += ReleaseMarkdownBlock.Paragraph(joined)
            }
            paragraphLines.clear()
        }
    }

    fun flushQuote() {
        if (quoteLines.isNotEmpty()) {
            val joined = quoteLines.joinToString(" ") { it.trim() }.trim()
            if (joined.isNotEmpty()) {
                blocks += ReleaseMarkdownBlock.Blockquote(joined)
            }
            quoteLines.clear()
        }
    }

    while (index < lines.size) {
        val line = lines[index]
        val trimmed = line.trim()

        val fenceMatch = CODE_FENCE_REGEX.matchEntire(line)
        if (fenceMatch != null) {
            flushParagraph()
            flushQuote()
            val fence = fenceMatch.groupValues[1]
            val lang = fenceMatch.groupValues[2].trim()
            index += 1
            val codeLines = mutableListOf<String>()
            while (index < lines.size && !lines[index].trim().startsWith(fence)) {
                codeLines += lines[index]
                index += 1
            }
            if (index < lines.size) index += 1
            blocks += ReleaseMarkdownBlock.CodeBlock(
                code = codeLines.joinToString("\n"),
                language = lang
            )
            continue
        }

        if (trimmed.isEmpty()) {
            flushParagraph()
            flushQuote()
            index += 1
            continue
        }

        val headingMatch = HEADING_REGEX.matchEntire(trimmed)
        if (headingMatch != null) {
            flushParagraph()
            flushQuote()
            val level = headingMatch.groupValues[1].length
            val text = headingMatch.groupValues[2].trim()
            if (text.isNotEmpty()) {
                blocks += ReleaseMarkdownBlock.Heading(level = level, text = text)
            }
            index += 1
            continue
        }

        if (HORIZONTAL_RULE_REGEX.matches(line)) {
            flushParagraph()
            flushQuote()
            blocks += ReleaseMarkdownBlock.Divider
            index += 1
            continue
        }

        if (trimmed.startsWith(">")) {
            flushParagraph()
            quoteLines += trimmed.removePrefix(">").trimStart()
            index += 1
            continue
        } else {
            flushQuote()
        }

        val bulletMatch = BULLET_REGEX.matchEntire(line)
        if (bulletMatch != null) {
            flushParagraph()
            val indentSpaces = bulletMatch.groupValues[1].replace("\t", "  ").length
            val indentLevel = (indentSpaces / 2).coerceIn(0, 3)
            var itemText = bulletMatch.groupValues[2].trim()
            var checked: Boolean? = null
            val taskMatch = TASK_PREFIX_REGEX.matchEntire(itemText)
            if (taskMatch != null) {
                checked = taskMatch.groupValues[1].equals("x", ignoreCase = true)
                itemText = taskMatch.groupValues[2].trim()
            }
            blocks += ReleaseMarkdownBlock.BulletItem(
                text = itemText,
                indentLevel = indentLevel,
                checked = checked
            )
            index += 1
            continue
        }

        val orderedMatch = ORDERED_REGEX.matchEntire(line)
        if (orderedMatch != null) {
            flushParagraph()
            val indentSpaces = orderedMatch.groupValues[1].replace("\t", "  ").length
            val indentLevel = (indentSpaces / 2).coerceIn(0, 3)
            blocks += ReleaseMarkdownBlock.NumberedItem(
                number = orderedMatch.groupValues[2],
                text = orderedMatch.groupValues[3].trim(),
                indentLevel = indentLevel
            )
            index += 1
            continue
        }

        paragraphLines += trimmed
        index += 1
    }

    flushParagraph()
    flushQuote()
    return blocks
}

internal fun parseInlineMarkdownTokens(input: String): List<MarkdownInlineToken> {
    if (input.isEmpty()) return emptyList()
    val tokens = mutableListOf<MarkdownInlineToken>()
    val plainBuffer = StringBuilder()
    var i = 0

    fun flushPlain() {
        if (plainBuffer.isNotEmpty()) {
            tokens += MarkdownInlineToken.Text(plainBuffer.toString())
            plainBuffer.clear()
        }
    }

    while (i < input.length) {
        val ch = input[i]

        // Escaped markdown characters: \* \_ \` \[ \] \# \\
        if (ch == '\\' && i + 1 < input.length && input[i + 1] in "\\`*_{}[]()#+-.!~") {
            plainBuffer.append(input[i + 1])
            i += 2
            continue
        }

        // Inline code: `code`
        if (ch == '`') {
            val closeIdx = input.indexOf('`', startIndex = i + 1)
            if (closeIdx > i + 1) {
                flushPlain()
                tokens += MarkdownInlineToken.Code(input.substring(i + 1, closeIdx))
                i = closeIdx + 1
                continue
            }
        }

        // Markdown link: [label](url)
        if (ch == '[') {
            val closeBracket = input.indexOf(']', startIndex = i + 1)
            if (closeBracket > i + 1 &&
                closeBracket + 1 < input.length &&
                input[closeBracket + 1] == '('
            ) {
                val closeParen = input.indexOf(')', startIndex = closeBracket + 2)
                if (closeParen > closeBracket + 2) {
                    val label = input.substring(i + 1, closeBracket).trim()
                    val url = input.substring(closeBracket + 2, closeParen).trim()
                    if (label.isNotEmpty() && (url.startsWith("https://", true) || url.startsWith("http://", true))) {
                        flushPlain()
                        tokens += MarkdownInlineToken.Link(label = label, url = url)
                        i = closeParen + 1
                        continue
                    }
                }
            }
        }

        // Autolink https://... or http://...
        if ((input.startsWith("https://", startIndex = i, ignoreCase = true) ||
                input.startsWith("http://", startIndex = i, ignoreCase = true)) &&
            (i == 0 || input[i - 1].isWhitespace() || input[i - 1] in "(:")
        ) {
            var end = i
            while (end < input.length && !input[end].isWhitespace()) {
                end += 1
            }
            var url = input.substring(i, end)
            while (url.isNotEmpty() && url.last() in ".,;!?)]") {
                url = url.dropLast(1)
            }
            if (url.length > 8) {
                flushPlain()
                tokens += MarkdownInlineToken.Link(
                    label = formatAutoLinkLabel(url),
                    url = url
                )
                i += url.length
                continue
            }
        }

        // Bold+Italic: ***...*** or ___...___
        if ((input.startsWith("***", i) || input.startsWith("___", i))) {
            val marker = input.substring(i, i + 3)
            val closeIdx = findClosingDelimiter(input, marker, startIndex = i + 3, checkWordBoundary = marker == "___")
            if (closeIdx > i + 3) {
                flushPlain()
                val inner = parseInlineMarkdownTokens(input.substring(i + 3, closeIdx))
                tokens += MarkdownInlineToken.BoldItalic(inner)
                i = closeIdx + 3
                continue
            }
        }

        // Bold: **...** or __...__
        if ((input.startsWith("**", i) || input.startsWith("__", i))) {
            val marker = input.substring(i, i + 2)
            val validOpen = marker == "**" || isOpeningUnderscoreBoundary(input, i)
            if (validOpen) {
                val closeIdx = findClosingDelimiter(input, marker, startIndex = i + 2, checkWordBoundary = marker == "__")
                if (closeIdx > i + 2) {
                    flushPlain()
                    val inner = parseInlineMarkdownTokens(input.substring(i + 2, closeIdx))
                    tokens += MarkdownInlineToken.Bold(inner)
                    i = closeIdx + 2
                    continue
                }
            }
        }

        // Strikethrough: ~~...~~
        if (input.startsWith("~~", i)) {
            val closeIdx = findClosingDelimiter(input, "~~", startIndex = i + 2, checkWordBoundary = false)
            if (closeIdx > i + 2) {
                flushPlain()
                val inner = parseInlineMarkdownTokens(input.substring(i + 2, closeIdx))
                tokens += MarkdownInlineToken.Strikethrough(inner)
                i = closeIdx + 2
                continue
            }
        }

        // Italic: *...* or _..._
        if (ch == '*' || ch == '_') {
            val marker = ch.toString()
            val validOpen = if (ch == '_') {
                isOpeningUnderscoreBoundary(input, i)
            } else {
                i + 1 < input.length && !input[i + 1].isWhitespace()
            }
            if (validOpen) {
                val closeIdx = findClosingDelimiter(input, marker, startIndex = i + 1, checkWordBoundary = ch == '_')
                if (closeIdx > i + 1) {
                    flushPlain()
                    val inner = parseInlineMarkdownTokens(input.substring(i + 1, closeIdx))
                    tokens += MarkdownInlineToken.Italic(inner)
                    i = closeIdx + 1
                    continue
                }
            }
        }

        plainBuffer.append(ch)
        i += 1
    }

    flushPlain()
    return tokens
}

private fun isOpeningUnderscoreBoundary(text: String, index: Int): Boolean {
    if (index > 0 && text[index - 1].isLetterOrDigit()) return false
    val afterDelimiter = index + 1
    return afterDelimiter < text.length && !text[afterDelimiter].isWhitespace()
}

private fun isClosingUnderscoreBoundary(text: String, closeIndex: Int, delimiterLength: Int): Boolean {
    if (closeIndex > 0 && text[closeIndex - 1].isWhitespace()) return false
    val after = closeIndex + delimiterLength
    return after >= text.length || !text[after].isLetterOrDigit()
}

private fun findClosingDelimiter(
    text: String,
    delimiter: String,
    startIndex: Int,
    checkWordBoundary: Boolean
): Int {
    var searchFrom = startIndex
    while (searchFrom <= text.length - delimiter.length) {
        val idx = text.indexOf(delimiter, startIndex = searchFrom)
        if (idx < 0) return -1
        val contentNonEmpty = idx > startIndex
        val validBoundary = !checkWordBoundary || isClosingUnderscoreBoundary(text, idx, delimiter.length)
        if (contentNonEmpty && validBoundary && !text[idx - 1].isWhitespace()) {
            return idx
        }
        searchFrom = idx + 1
    }
    return -1
}

private fun formatAutoLinkLabel(url: String): String {
    val clean = url.removePrefix("https://").removePrefix("http://")
    val prMatch = Regex("^github\\.com/[^/]+/[^/]+/pull/(\\d+).*").matchEntire(clean)
    if (prMatch != null) return "#${prMatch.groupValues[1]}"
    val compareMatch = Regex("^github\\.com/[^/]+/[^/]+/compare/(.+)$").matchEntire(clean)
    if (compareMatch != null) return compareMatch.groupValues[1]
    return clean.removePrefix("www.")
}

@Composable
fun ReleaseNotesMarkdown(
    markdown: String,
    modifier: Modifier = Modifier,
    onOpenUrl: ((String) -> Unit)? = null
) {
    val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }
    val colorScheme = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        blocks.forEach { block ->
            when (block) {
                is ReleaseMarkdownBlock.Heading -> {
                    val style = when (block.level) {
                        1 -> typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        2 -> typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        else -> typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                    }
                    val color = if (block.level <= 2) {
                        colorScheme.primary
                    } else {
                        colorScheme.onSurface
                    }
                    Text(
                        text = buildMarkdownAnnotatedString(
                            text = block.text,
                            codeBackground = colorScheme.surfaceContainerHighest,
                            codeColor = colorScheme.primary,
                            linkColor = colorScheme.primary,
                            onOpenUrl = onOpenUrl
                        ),
                        style = style,
                        color = color,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }

                is ReleaseMarkdownBlock.Paragraph -> {
                    Text(
                        text = buildMarkdownAnnotatedString(
                            text = block.text,
                            codeBackground = colorScheme.surfaceContainerHighest,
                            codeColor = colorScheme.primary,
                            linkColor = colorScheme.primary,
                            onOpenUrl = onOpenUrl
                        ),
                        style = typography.bodyMedium,
                        color = colorScheme.onSurface
                    )
                }

                is ReleaseMarkdownBlock.BulletItem -> {
                    val marker = when (block.checked) {
                        true -> "☑"
                        false -> "☐"
                        null -> if (block.indentLevel == 0) "•" else "◦"
                    }
                    val markerColor = when (block.checked) {
                        true -> colorScheme.primary
                        false -> colorScheme.onSurfaceVariant
                        null -> colorScheme.primary
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = (block.indentLevel * 14).dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = marker,
                            style = typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = markerColor
                        )
                        Text(
                            text = buildMarkdownAnnotatedString(
                                text = block.text,
                                codeBackground = colorScheme.surfaceContainerHighest,
                                codeColor = colorScheme.primary,
                                linkColor = colorScheme.primary,
                                onOpenUrl = onOpenUrl
                            ),
                            style = typography.bodyMedium,
                            color = colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is ReleaseMarkdownBlock.NumberedItem -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = (block.indentLevel * 14).dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "${block.number}.",
                            style = typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.primary
                        )
                        Text(
                            text = buildMarkdownAnnotatedString(
                                text = block.text,
                                codeBackground = colorScheme.surfaceContainerHighest,
                                codeColor = colorScheme.primary,
                                linkColor = colorScheme.primary,
                                onOpenUrl = onOpenUrl
                            ),
                            style = typography.bodyMedium,
                            color = colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is ReleaseMarkdownBlock.Blockquote -> {
                    val accent = colorScheme.primary
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(colorScheme.surfaceContainerHigh.copy(alpha = 0.6f))
                            .drawBehind {
                                drawLine(
                                    color = accent,
                                    start = Offset(4.dp.toPx(), 6.dp.toPx()),
                                    end = Offset(4.dp.toPx(), size.height - 6.dp.toPx()),
                                    strokeWidth = 3.dp.toPx()
                                )
                            }
                            .padding(start = 14.dp, top = 8.dp, end = 10.dp, bottom = 8.dp)
                    ) {
                        Text(
                            text = buildMarkdownAnnotatedString(
                                text = block.text,
                                codeBackground = colorScheme.surfaceContainerHighest,
                                codeColor = colorScheme.primary,
                                linkColor = colorScheme.primary,
                                onOpenUrl = onOpenUrl
                            ),
                            style = typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                            color = colorScheme.onSurfaceVariant
                        )
                    }
                }

                is ReleaseMarkdownBlock.CodeBlock -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colorScheme.surfaceContainerHighest)
                            .border(
                                width = 1.dp,
                                color = colorScheme.outlineVariant,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (block.language.isNotBlank()) {
                            Text(
                                text = block.language.uppercase(),
                                style = typography.labelSmall,
                                color = colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = block.code,
                            style = TextStyle(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            ),
                            color = colorScheme.onSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                        )
                    }
                }

                ReleaseMarkdownBlock.Divider -> {
                    HorizontalDivider(
                        color = colorScheme.outlineVariant,
                        modifier = Modifier.padding(vertical = 2.dp)
                    )
                }
            }
        }
    }
}

private fun buildMarkdownAnnotatedString(
    text: String,
    codeBackground: Color,
    codeColor: Color,
    linkColor: Color,
    onOpenUrl: ((String) -> Unit)?
): AnnotatedString {
    val tokens = parseInlineMarkdownTokens(text)
    return buildAnnotatedString {
        appendInlineTokens(
            tokens = tokens,
            codeBackground = codeBackground,
            codeColor = codeColor,
            linkColor = linkColor,
            onOpenUrl = onOpenUrl
        )
    }
}

private fun AnnotatedString.Builder.appendInlineTokens(
    tokens: List<MarkdownInlineToken>,
    codeBackground: Color,
    codeColor: Color,
    linkColor: Color,
    onOpenUrl: ((String) -> Unit)?
) {
    tokens.forEach { token ->
        when (token) {
            is MarkdownInlineToken.Text -> append(token.value)

            is MarkdownInlineToken.Bold -> {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    appendInlineTokens(token.children, codeBackground, codeColor, linkColor, onOpenUrl)
                }
            }

            is MarkdownInlineToken.Italic -> {
                withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                    appendInlineTokens(token.children, codeBackground, codeColor, linkColor, onOpenUrl)
                }
            }

            is MarkdownInlineToken.BoldItalic -> {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic)) {
                    appendInlineTokens(token.children, codeBackground, codeColor, linkColor, onOpenUrl)
                }
            }

            is MarkdownInlineToken.Strikethrough -> {
                withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                    appendInlineTokens(token.children, codeBackground, codeColor, linkColor, onOpenUrl)
                }
            }

            is MarkdownInlineToken.Code -> {
                withStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.5.sp,
                        background = codeBackground,
                        color = codeColor
                    )
                ) {
                    append(" ${token.value} ")
                }
            }

            is MarkdownInlineToken.Link -> {
                val linkStyle = TextLinkStyles(
                    style = SpanStyle(
                        color = linkColor,
                        fontWeight = FontWeight.Medium,
                        textDecoration = TextDecoration.Underline
                    )
                )
                if (onOpenUrl != null) {
                    withLink(
                        LinkAnnotation.Clickable(
                            tag = "md_link",
                            styles = linkStyle,
                            linkInteractionListener = { onOpenUrl(token.url) }
                        )
                    ) {
                        append(token.label)
                    }
                } else {
                    withLink(LinkAnnotation.Url(url = token.url, styles = linkStyle)) {
                        append(token.label)
                    }
                }
            }
        }
    }
}
