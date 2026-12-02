package com.example

import com.example.php.PhpWidgetEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhpWidgetEngineTest {

    @Test
    fun `fast path returns html untouched when no php is present`() {
        val result = PhpWidgetEngine.execute(
            phpCode = "",
            htmlCode = "<div class='card'>Hello</div>"
        )
        assertNull(result.error)
        assertEquals("<div class='card'>Hello</div>", result.renderedHtml)
        assertTrue(result.logs.isEmpty())
    }

    @Test
    fun `executes standalone phpCode and shares variables and functions with htmlCode`() {
        val php = """
            ${'$'}user = "Alex";
            ${'$'}items = ["Кофе", "Код", "Сон"];
            function formatCount(${'$'}list) {
                return "Всего: " . count(${'$'}list);
            }
        """.trimIndent()
        val html = """
            <div class="box">
              <h1><?= htmlspecialchars(${'$'}user) ?></h1>
              <span><?= formatCount(${'$'}items) ?></span>
              <ul><?php foreach (${'$'}items as ${'$'}idx => ${'$'}item): ?><li><?= ${'$'}idx + 1 ?>: <?= ${'$'}item ?></li><?php endforeach; ?></ul>
            </div>
        """.trimIndent()

        val result = PhpWidgetEngine.execute(
            phpCode = php,
            htmlCode = html,
            widgetTitle = "Тест",
            widgetSize = "2x2"
        )

        assertNull(result.error)
        assertTrue(result.renderedHtml.contains("<h1>Alex</h1>"))
        assertTrue(result.renderedHtml.contains("<span>Всего: 3</span>"))
        assertTrue(result.renderedHtml.contains("<li>1: Кофе</li><li>2: Код</li><li>3: Сон</li>"))
    }

    @Test
    fun `supports widget superglobal, placeholders, and error_log capture`() {
        val php = """
            <?php
            error_log("Widget boot: " . ${'$'}_WIDGET['title']);
            echo "<p>" . ${'$'}_WIDGET['title'] . " (" . ${'$'}_WIDGET['size'] . ")</p>";
            ?>
        """.trimIndent()
        val html = "<main>{{php_output}}</main>"

        val result = PhpWidgetEngine.execute(
            phpCode = php,
            htmlCode = html,
            widgetTitle = "Сводка",
            widgetSize = "4x2"
        )

        assertNull(result.error)
        assertEquals("<main><p>Сводка (4x2)</p></main>", result.renderedHtml)
        assertEquals(listOf("Widget boot: Сводка"), result.logs)
    }

    @Test
    fun `supports closures, arrow functions, array sorting, json, and builtins`() {
        val php = """
            ${'$'}nums = [5, 1, 4, 2, 3];
            sort(${'$'}nums);
            ${'$'}factor = 10;
            ${'$'}mapped = array_map(fn(${'$'}x) => ${'$'}x * ${'$'}factor, ${'$'}nums);
            ${'$'}filtered = array_values(array_filter(${'$'}mapped, function(${'$'}v) use (${'$'}factor) {
                return ${'$'}v >= 3 * ${'$'}factor;
            }));
            ${'$'}payload = json_encode(["sum" => array_sum(${'$'}filtered), "safe" => htmlspecialchars("<tag>")]);
            echo ${'$'}payload;
        """.trimIndent()

        val result = PhpWidgetEngine.execute(phpCode = php, htmlCode = "")

        assertNull(result.error)
        assertEquals("""{"sum":120,"safe":"&lt;tag&gt;"}""", result.renderedHtml)
    }

    @Test
    fun `reports runtime errors cleanly for division by zero and infinite loop step limit`() {
        val divZero = PhpWidgetEngine.execute(
            phpCode = "echo 10 / 0;",
            htmlCode = ""
        )
        assertNotNull(divZero.error)
        assertTrue(divZero.error!!.contains("Division by zero"))

        val infLoop = PhpWidgetEngine.execute(
            phpCode = "while (true) { ${'$'}i = 1; }",
            htmlCode = ""
        )
        assertNotNull(infLoop.error)
        assertTrue(infLoop.error!!.contains("limit"))
    }
}
