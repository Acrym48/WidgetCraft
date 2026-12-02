package com.example

import com.example.ui.components.MarkdownInlineToken
import com.example.ui.components.ReleaseMarkdownBlock
import com.example.ui.components.parseInlineMarkdownTokens
import com.example.ui.components.parseMarkdownBlocks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseNotesMarkdownTest {

    @Test
    fun parseMarkdownBlocks_parsesHeadingsListsCodeQuotesAndDividersWithoutRawSyntax() {
        val sample = """
            <!-- hidden comment -->
            ## Что нового в v1.2.0
            - **Новое**: встроенный загрузчик APK и поддержка `${'$'}_WIDGET_STATE`
            * [x] Исправлен рендер [документации](https://github.com/user/WidgetCraft/pull/18)
            1. Первый шаг
            > Важное замечание по обновлению
            ---
            ```kotlin
            println("WidgetCraft")
            ```
        """.trimIndent()

        val blocks = parseMarkdownBlocks(sample)
        assertEquals(7, blocks.size)

        val heading = blocks[0] as ReleaseMarkdownBlock.Heading
        assertEquals(2, heading.level)
        assertEquals("Что нового в v1.2.0", heading.text)

        val bullet1 = blocks[1] as ReleaseMarkdownBlock.BulletItem
        assertEquals(null, bullet1.checked)
        assertTrue(bullet1.text.contains("**Новое**"))

        val bullet2 = blocks[2] as ReleaseMarkdownBlock.BulletItem
        assertEquals(true, bullet2.checked)
        assertTrue(bullet2.text.startsWith("Исправлен рендер"))

        val numbered = blocks[3] as ReleaseMarkdownBlock.NumberedItem
        assertEquals("1", numbered.number)
        assertEquals("Первый шаг", numbered.text)

        val quote = blocks[4] as ReleaseMarkdownBlock.Blockquote
        assertEquals("Важное замечание по обновлению", quote.text)

        assertEquals(ReleaseMarkdownBlock.Divider, blocks[5])

        val code = blocks[6] as ReleaseMarkdownBlock.CodeBlock
        assertEquals("kotlin", code.language)
        assertEquals("println(\"WidgetCraft\")", code.code)
    }

    @Test
    fun parseInlineMarkdownTokens_formatsBoldItalicCodeLinksAndPreservesSnakeCase() {
        val line =
            "Обновление **WidgetCraft**: файл `app_debug_v2.apk`, _курсив_, ~~устарело~~ и [список изменений](https://github.com/u/r/releases)."
        val tokens = parseInlineMarkdownTokens(line)

        assertTrue(tokens.any { it is MarkdownInlineToken.Bold && (it.children.firstOrNull() as? MarkdownInlineToken.Text)?.value == "WidgetCraft" })
        assertTrue(tokens.any { it is MarkdownInlineToken.Code && it.value == "app_debug_v2.apk" })
        assertTrue(tokens.any { it is MarkdownInlineToken.Italic && (it.children.firstOrNull() as? MarkdownInlineToken.Text)?.value == "курсив" })
        assertTrue(tokens.any { it is MarkdownInlineToken.Strikethrough && (it.children.firstOrNull() as? MarkdownInlineToken.Text)?.value == "устарело" })
        assertTrue(tokens.any { it is MarkdownInlineToken.Link && it.label == "список изменений" && it.url == "https://github.com/u/r/releases" })
    }

    @Test
    fun parseInlineMarkdownTokens_preservesUnderscoresInsideIdentifiers() {
        val line = "Имя файла widget_craft_release_1.apk и _выделенный текст_"
        val tokens = parseInlineMarkdownTokens(line)

        val firstText = tokens.first() as MarkdownInlineToken.Text
        assertTrue(firstText.value.contains("widget_craft_release_1.apk"))
        assertTrue(tokens.any { it is MarkdownInlineToken.Italic && (it.children.firstOrNull() as? MarkdownInlineToken.Text)?.value == "выделенный текст" })
    }

    @Test
    fun parseInlineMarkdownTokens_formatsGithubCompareAutoLinkCleanly() {
        val line = "**Full Changelog**: https://github.com/user/WidgetCraft/compare/v1.0.1...v1.0.2"
        val tokens = parseInlineMarkdownTokens(line)

        val link = tokens.filterIsInstance<MarkdownInlineToken.Link>().single()
        assertEquals("v1.0.1...v1.0.2", link.label)
        assertEquals("https://github.com/user/WidgetCraft/compare/v1.0.1...v1.0.2", link.url)
    }
}
