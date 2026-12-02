package com.example

import com.example.model.WidgetProject
import com.example.model.WidgetSizePreset
import com.example.ui.editor.CodeAutocomplete
import com.example.ui.editor.CodeHighlighter
import com.example.ui.editor.CodeLinter
import com.example.ui.editor.CssResizeAdapter
import com.example.ui.editor.LintSeverity
import com.example.ui.editor.matchesWidgetSearch
import com.example.ui.viewmodel.StudioCodeTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CodeEditorSupportTest {

    @Test
    fun `syntax highlighter preserves exact text across all editor tabs`() {
        val samples = listOf(
            StudioCodeTab.HTML to "<div class=\"card\"><?= \$name ?></div>",
            StudioCodeTab.CSS to ".card { color: var(--md-primary); padding: 12px; }",
            StudioCodeTab.JS to "const x = WidgetCraft.getTheme(); // comment",
            StudioCodeTab.PHP to "<?php \$msg = count([1, 2]); ?>"
        )
        for ((tab, code) in samples) {
            val highlighted = CodeHighlighter.highlight(code, tab, isDark = false)
            assertEquals(code, highlighted.text)
            assertTrue(highlighted.spanStyles.isNotEmpty())
        }
    }

    @Test
    fun `code linter detects unknown php functions, broken md tokens, and syntax errors`() {
        val diagnostics = CodeLinter.lint(
            htmlCode = "<div><span>unclosed</div>",
            cssCode = ".box { color: var(--md-nonexistent-token); }",
            jsCode = "function test() { const arr = [1, 2; }",
            phpCode = "totally_unknown_func(123);"
        )

        assertTrue(diagnostics.any { it.message.contains("Неизвестная PHP-функция: totally_unknown_func()") })
        assertTrue(diagnostics.any { it.message.contains("--md-nonexistent-token") })
        assertTrue(diagnostics.any { it.tab == StudioCodeTab.JS && it.severity == LintSeverity.ERROR })
        assertTrue(diagnostics.any { it.tab == StudioCodeTab.HTML && it.message.contains("span") })
    }

    @Test
    fun `autocomplete suggests md tokens and php builtins and applies cleanly`() {
        val cssInput = ".a { color: var(--md-pri"
        val cssSuggestions = CodeAutocomplete.suggest(cssInput, cssInput.length, StudioCodeTab.CSS)
        assertTrue(cssSuggestions.any { it.label == "--md-primary" })

        val primary = cssSuggestions.first { it.label == "--md-primary" }
        val (appliedCss, cursor) = CodeAutocomplete.applySuggestion(cssInput, cssInput.length, primary)
        assertEquals(".a { color: var(--md-primary)", appliedCss)
        assertEquals(appliedCss.length, cursor)

        val phpInput = "echo array_un"
        val phpSuggestions = CodeAutocomplete.suggest(phpInput, phpInput.length, StudioCodeTab.PHP)
        assertTrue(phpSuggestions.any { it.label == "array_unique()" })
    }

    @Test
    fun `css resize adapter scales px values and adapts grid layout when changing presets`() {
        val css = """
            .grid {
              display: grid;
              grid-template-columns: 1fr 1fr;
              padding: 16px;
              border: 1px solid var(--md-outline);
              border-radius: 999px;
            }
        """.trimIndent()

        val resized = CssResizeAdapter.adaptCssForSizeChange(
            cssCode = css,
            fromPreset = WidgetSizePreset.FOUR_BY_TWO,
            toPreset = WidgetSizePreset.ONE_BY_ONE
        )

        assertTrue(resized.contains("grid-template-columns: 1fr;"))
        assertTrue(resized.contains("border: 1px solid"))
        assertTrue(resized.contains("border-radius: 999px"))
        assertTrue(!resized.contains("padding: 16px"))
    }

    @Test
    fun `matchesWidgetSearch searches both metadata and widget source code tabs`() {
        val widget = WidgetProject(
            id = 1L,
            title = "Часы",
            description = "Минималистичный дизайн",
            htmlCode = "<div class='clock'>00:00</div>",
            cssCode = ".clock { font-variant-numeric: tabular-nums; }",
            jsCode = "WidgetCraft.refresh();",
            phpCode = "\$tz = date_default_timezone_get();"
        )

        val titleHit = matchesWidgetSearch(widget, "Часы")
        assertNotNull(titleHit)
        assertNull(titleHit!!.matchedInCodeTab)

        val phpHit = matchesWidgetSearch(widget, "timezone")
        assertEquals("PHP", phpHit?.matchedInCodeTab)

        val cssHit = matchesWidgetSearch(widget, "tabular-nums")
        assertEquals("CSS", cssHit?.matchedInCodeTab)

        val jsHit = matchesWidgetSearch(widget, "WidgetCraft.refresh")
        assertEquals("JS", jsHit?.matchedInCodeTab)

        assertNull(matchesWidgetSearch(widget, "definitely_missing_token_xyz"))
    }
}
