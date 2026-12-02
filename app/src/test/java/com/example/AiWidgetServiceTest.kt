package com.example

import com.example.data.AiWidgetService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AiWidgetServiceTest {

    private val service = AiWidgetService()

    @Test
    fun `parseWidgetJson parses plain json payload`() {
        val raw = """
            {
              "title": "Пульс дня",
              "description": "Компактный счётчик задач",
              "html": "<div class='box'>0</div>",
              "css": ".box { color: var(--md-primary); }",
              "js": "console.log('ready');"
            }
        """.trimIndent()

        val result = service.parseWidgetJson(raw)
        assertEquals("Пульс дня", result.title)
        assertEquals("Компактный счётчик задач", result.description)
        assertEquals("<div class='box'>0</div>", result.htmlCode)
        assertEquals(".box { color: var(--md-primary); }", result.cssCode)
        assertEquals("console.log('ready');", result.jsCode)
    }

    @Test
    fun `parseWidgetJson strips markdown fences and surrounding prose`() {
        val raw = """
            Вот готовый виджет:
            ```json
            {
              "title": "Таймер",
              "description": "Простой таймер",
              "html": "<button id='go'>Старт</button>",
              "css": "button { border-radius: 20px; }",
              "js": "document.getElementById('go').onclick = () => {};"
            }
            ```
            Удачи!
        """.trimIndent()

        val result = service.parseWidgetJson(raw)
        assertEquals("Таймер", result.title)
        assertEquals("<button id='go'>Старт</button>", result.htmlCode)
    }

    @Test
    fun `parseWidgetJson throws descriptive error when json is absent`() {
        val ex = runCatching {
            service.parseWidgetJson("Извините, я не могу выполнить этот запрос.")
        }.exceptionOrNull()

        assertTrue(ex is IllegalArgumentException)
    }

    @Test
    fun `parseWidgetJson extracts optional php field`() {
        val raw = """
            {
              "title": "PHP Дата",
              "description": "Показывает дату на PHP",
              "html": "<div><?= ${'$'}today ?></div>",
              "css": "div { font-weight: 600; }",
              "js": "",
              "php": "${'$'}today = date('Y');"
            }
        """.trimIndent()

        val result = service.parseWidgetJson(raw)
        assertEquals("PHP Дата", result.title)
        assertEquals("\$today = date('Y');", result.phpCode)
    }
}
