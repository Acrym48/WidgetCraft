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

    @Test
    fun `persists widget state mutations via _WIDGET_STATE superglobal`() {
        PhpWidgetEngine.clearCache()
        val res = PhpWidgetEngine.execute(
            phpCode = """
                ${'$'}prev = intval(${'$'}_WIDGET_STATE['count'] ?? 0);
                ${'$'}_WIDGET_STATE['count'] = strval(${'$'}prev + 1);
                ${'$'}_WIDGET_STATE['note'] = "saved";
            """.trimIndent(),
            htmlCode = "<span><?= ${'$'}_WIDGET_STATE['count'] ?></span>",
            initialState = mapOf("count" to "4")
        )
        assertNull(res.error)
        assertEquals("<span>5</span>", res.renderedHtml)
        assertEquals("5", res.updatedState["count"])
        assertEquals("saved", res.updatedState["note"])
    }

    @Test
    fun `supports array_search unique flip diff intersect preg_split json flags try catch match and include stub`() {
        PhpWidgetEngine.clearCache()
        val php = """
            ${'$'}a = ["x" => 10, "y" => 20, "z" => 10];
            ${'$'}uniq = array_values(array_unique(${'$'}a));
            ${'$'}idx = array_search(20, ${'$'}uniq);
            ${'$'}flipped = array_flip(["a" => "one", "b" => "two"]);
            ${'$'}diff = array_values(array_diff([1, 2, 3, 4], [2, 4]));
            ${'$'}inter = array_values(array_intersect([1, 2, 3], [2, 3, 5]));
            ${'$'}parts = preg_split('/[,;]\s*/', "one, two;three");
            ${'$'}label = match (${'$'}idx) {
                0 => "zero",
                1 => "one",
                default => "other",
            };
            ${'$'}caught = "";
            try {
                throw new Exception("boom");
            } catch (Exception ${'$'}e) {
                ${'$'}caught = ${'$'}e->getMessage();
            } finally {
                ${'$'}fin = "done";
            }
            ${'$'}inc = include("missing.php");
            echo json_encode([
                "idx" => ${'$'}idx,
                "flip" => ${'$'}flipped["two"],
                "diff" => ${'$'}diff,
                "inter" => ${'$'}inter,
                "parts" => ${'$'}parts,
                "label" => ${'$'}label,
                "caught" => ${'$'}caught,
                "fin" => ${'$'}fin,
                "inc" => ${'$'}inc
            ], JSON_UNESCAPED_UNICODE);
        """.trimIndent()

        val res = PhpWidgetEngine.execute(phpCode = php, htmlCode = "")
        assertNull(res.error)
        assertTrue(res.renderedHtml.contains("\"idx\":1"))
        assertTrue(res.renderedHtml.contains("\"flip\":\"b\""))
        assertTrue(res.renderedHtml.contains("\"diff\":[1,3]"))
        assertTrue(res.renderedHtml.contains("\"inter\":[2,3]"))
        assertTrue(res.renderedHtml.contains("\"parts\":[\"one\",\"two\",\"three\"]"))
        assertTrue(res.renderedHtml.contains("\"label\":\"one\""))
        assertTrue(res.renderedHtml.contains("\"caught\":\"boom\""))
        assertTrue(res.renderedHtml.contains("\"fin\":\"done\""))
        assertTrue(res.renderedHtml.contains("\"inc\":false"))
    }

    @Test
    fun `autoescape escapes short echo output when enabled and allows raw html when disabled`() {
        PhpWidgetEngine.clearCache()
        val html = "<div><?= ${'$'}raw ?></div>"
        val php = "${'$'}raw = \"<b>hi</b>\";"

        val escaped = PhpWidgetEngine.execute(phpCode = php, htmlCode = html, autoescape = true, useCache = false)
        assertNull(escaped.error)
        assertEquals("<div>&lt;b&gt;hi&lt;/b&gt;</div>", escaped.renderedHtml)

        val unescaped = PhpWidgetEngine.execute(phpCode = php, htmlCode = html, autoescape = false, useCache = false)
        assertNull(unescaped.error)
        assertEquals("<div><b>hi</b></div>", unescaped.renderedHtml)
    }

    @Test
    fun `caches deterministic scripts by hash and bypasses cache for clock functions`() {
        PhpWidgetEngine.clearCache()
        val detPhp = "${'$'}val = 6 * 7;"
        val detHtml = "<span><?= ${'$'}val ?></span>"

        val first = PhpWidgetEngine.execute(detPhp, detHtml, widgetTitle = "Cache", widgetSize = "2x2")
        val second = PhpWidgetEngine.execute(detPhp, detHtml, widgetTitle = "Cache", widgetSize = "2x2")
        assertEquals("<span>42</span>", first.renderedHtml)
        assertEquals(false, first.fromCache)
        assertEquals(true, second.fromCache)

        val timeFirst = PhpWidgetEngine.execute("echo time();", "", useCache = true)
        val timeSecond = PhpWidgetEngine.execute("echo time();", "", useCache = true)
        assertEquals(false, timeFirst.fromCache)
        assertEquals(false, timeSecond.fromCache)
    }
}
