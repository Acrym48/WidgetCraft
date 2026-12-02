package com.example.data

import com.example.model.AiApiFormat
import com.example.model.AiGeneratedWidget
import com.example.model.AiProviderConfig
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class AiWidgetService {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun generateWidget(
        config: AiProviderConfig,
        userPrompt: String,
        currentTitle: String,
        currentHtml: String,
        currentCss: String,
        currentJs: String,
        modifyExisting: Boolean,
        currentPhp: String = ""
    ): Result<AiGeneratedWidget> = withContext(Dispatchers.IO) {
        try {
            val cleanPrompt = userPrompt.trim()
            require(cleanPrompt.isNotEmpty()) { "Введите описание виджета или задачу для ИИ." }
            validateConfig(config)

            val systemPrompt = """
You are an expert frontend engineer crafting compact, tactile Material You mobile widgets using HTML, CSS, JavaScript, and optional embedded PHP.
Return ONLY valid JSON with this exact structure (no markdown commentary outside JSON):
{
  "title": "Short Russian widget title (<= 40 chars)",
  "description": "Short 1-sentence Russian summary (<= 120 chars)",
  "html": "HTML fragment for inside <body> (no <html>/<head>/<body> tags; can use <?= ... ?> or <?php ... ?>)",
  "css": "CSS rules using Material You CSS custom properties",
  "js": "Vanilla JavaScript code",
  "php": "Optional PHP code executed before rendering HTML (leave empty string if not needed)"
}

Available CSS variables injected at runtime:
--md-primary, --md-on-primary, --md-primary-container, --md-on-primary-container,
--md-secondary, --md-on-secondary, --md-secondary-container, --md-on-secondary-container,
--md-tertiary, --md-tertiary-container, --md-surface, --md-surface-container-low,
--md-surface-container, --md-surface-container-high, --md-on-surface, --md-on-surface-variant,
--md-outline-variant, --md-error.

Rules:
- Root container should fill 100% width and height with rounded corners (24px-28px) and responsive clamp/vmin padding.
- Keep circular elements strictly 1:1 (aspect-ratio: 1 / 1; flex-shrink: 0) and use responsive vmin/clamp sizing so widgets never squash on compact 2x2 home screen cells.
- Use smooth interactive JS with zero external CDN dependencies (everything self-contained).
- For live clocks, timers, or periodic widgets, define `window.onWidgetUpdate = function() { ... };` so background refreshes update the view without losing state.
            """.trimIndent()

            val fullUserPrompt = if (modifyExisting) {
                """
Задача: $cleanPrompt

Текущий виджет «$currentTitle»:
--- PHP ---
$currentPhp
--- HTML ---
$currentHtml
--- CSS ---
$currentCss
--- JS ---
$currentJs
                """.trimIndent()
            } else {
                "Создай новый интерактивный виджет по запросу: $cleanPrompt"
            }

            val rawResponse = executeCompletion(config, systemPrompt, fullUserPrompt)
            val parsed = parseWidgetJson(rawResponse)
            Result.success(parsed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun testConnection(config: AiProviderConfig): Result<String> = withContext(Dispatchers.IO) {
        try {
            validateConfig(config)
            val reply = executeCompletion(
                config = config,
                systemPrompt = "Reply briefly.",
                userPrompt = "Ответь одним словом: OK"
            )
            Result.success(reply.trim().take(80).ifBlank { "OK" })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun validateConfig(config: AiProviderConfig) {
        val url = config.baseUrl.trim()
        require(url.startsWith("https://") || url.startsWith("http://")) {
            "Укажите корректный Base URL (начинается с https:// или http://)"
        }
        require(config.model.trim().isNotEmpty()) {
            "Укажите название модели ИИ (например, gpt-4o-mini или qwen2.5-coder)"
        }
        if (config.preset.requiresApiKey) {
            require(config.apiKey.trim().isNotEmpty()) {
                "Укажите API-ключ для ${config.preset.displayName} в настройках ИИ"
            }
        }
    }

    private fun executeCompletion(
        config: AiProviderConfig,
        systemPrompt: String,
        userPrompt: String
    ): String {
        val jsonMedia = "application/json; charset=utf-8".toMediaType()
        val cleanBase = config.baseUrl.trim().trimEnd('/')
        val cleanModel = config.model.trim()
        val cleanKey = config.apiKey.trim()

        val requestBuilder = Request.Builder()
        val requestBodyString: String
        val targetUrl: String

        when (config.apiFormat) {
            AiApiFormat.OPENAI_COMPATIBLE -> {
                targetUrl = if (cleanBase.endsWith("/chat/completions")) {
                    cleanBase
                } else {
                    "$cleanBase/chat/completions"
                }
                val messages = JSONArray().apply {
                    put(JSONObject().apply {
                        put("role", "system")
                        put("content", systemPrompt)
                    })
                    put(JSONObject().apply {
                        put("role", "user")
                        put("content", userPrompt)
                    })
                }
                requestBodyString = JSONObject().apply {
                    put("model", cleanModel)
                    put("messages", messages)
                    put("temperature", 0.4)
                }.toString()
                if (cleanKey.isNotEmpty()) {
                    requestBuilder.addHeader("Authorization", "Bearer $cleanKey")
                }
            }

            AiApiFormat.GEMINI -> {
                targetUrl = if (cleanBase.endsWith(":generateContent")) {
                    cleanBase
                } else {
                    "$cleanBase/models/$cleanModel:generateContent"
                }
                val contents = JSONArray().apply {
                    put(JSONObject().apply {
                        put("role", "user")
                        put("parts", JSONArray().apply {
                            put(JSONObject().apply { put("text", userPrompt) })
                        })
                    })
                }
                requestBodyString = JSONObject().apply {
                    put("system_instruction", JSONObject().apply {
                        put("parts", JSONArray().apply {
                            put(JSONObject().apply { put("text", systemPrompt) })
                        })
                    })
                    put("contents", contents)
                    put("generationConfig", JSONObject().apply {
                        put("temperature", 0.4)
                    })
                }.toString()
                if (cleanKey.isNotEmpty()) {
                    requestBuilder.addHeader("x-goog-api-key", cleanKey)
                }
            }

            AiApiFormat.ANTHROPIC -> {
                targetUrl = if (cleanBase.endsWith("/messages")) {
                    cleanBase
                } else {
                    "$cleanBase/messages"
                }
                val messages = JSONArray().apply {
                    put(JSONObject().apply {
                        put("role", "user")
                        put("content", userPrompt)
                    })
                }
                requestBodyString = JSONObject().apply {
                    put("model", cleanModel)
                    put("max_tokens", 4096)
                    put("system", systemPrompt)
                    put("messages", messages)
                }.toString()
                if (cleanKey.isNotEmpty()) {
                    requestBuilder.addHeader("x-api-key", cleanKey)
                }
                requestBuilder.addHeader("anthropic-version", "2023-06-01")
            }
        }

        val request = requestBuilder
            .url(targetUrl)
            .addHeader("Content-Type", "application/json")
            .post(requestBodyString.toRequestBody(jsonMedia))
            .build()

        client.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val errDetail = extractApiErrorMessage(rawBody)
                throw IllegalStateException("HTTP ${response.code}: $errDetail")
            }
            return extractTextFromResponse(config.apiFormat, rawBody)
        }
    }

    private fun extractApiErrorMessage(rawBody: String): String {
        if (rawBody.isBlank()) return "Пустой ответ сервера"
        return try {
            val json = JSONObject(rawBody)
            val errObj = json.optJSONObject("error")
            errObj?.optString("message")?.takeIf { it.isNotBlank() }
                ?: json.optString("message").takeIf { it.isNotBlank() }
                ?: rawBody.take(180)
        } catch (_: Exception) {
            rawBody.take(180)
        }
    }

    private fun extractTextFromResponse(format: AiApiFormat, rawBody: String): String {
        val json = JSONObject(rawBody)
        return when (format) {
            AiApiFormat.OPENAI_COMPATIBLE -> {
                val choices = json.getJSONArray("choices")
                val message = choices.getJSONObject(0).getJSONObject("message")
                message.optString("content").ifBlank {
                    message.optString("reasoning_content")
                }
            }

            AiApiFormat.GEMINI -> {
                val candidates = json.getJSONArray("candidates")
                val parts = candidates.getJSONObject(0)
                    .getJSONObject("content")
                    .getJSONArray("parts")
                parts.getJSONObject(0).getString("text")
            }

            AiApiFormat.ANTHROPIC -> {
                val content = json.getJSONArray("content")
                content.getJSONObject(0).getString("text")
            }
        }
    }

    private val moshi = Moshi.Builder().build()
    private val mapAdapter = moshi.adapter<Map<String, Any?>>(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    )

    internal fun parseWidgetJson(rawText: String): AiGeneratedWidget {
        val cleaned = rawText.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        require(start >= 0 && end > start) {
            "Модель вернула ответ не в формате JSON. Попробуйте уточнить запрос."
        }
        val jsonSlice = cleaned.substring(start, end + 1)
        val map = mapAdapter.fromJson(jsonSlice)
            ?: throw IllegalArgumentException("Не удалось разобрать JSON-ответ модели.")

        fun stringField(key: String, default: String): String =
            (map[key] as? String)?.takeIf { it.isNotEmpty() } ?: default

        return AiGeneratedWidget(
            title = stringField("title", "ИИ-виджет").take(WidgetRepository.MAX_TITLE_LEN),
            description = stringField("description", "Сгенерировано с помощью ИИ").take(WidgetRepository.MAX_DESC_LEN),
            htmlCode = stringField("html", "").take(WidgetRepository.MAX_CODE_LEN),
            cssCode = stringField("css", "").take(WidgetRepository.MAX_CODE_LEN),
            jsCode = stringField("js", "").take(WidgetRepository.MAX_CODE_LEN),
            phpCode = stringField("php", "").take(WidgetRepository.MAX_CODE_LEN)
        )
    }
}
