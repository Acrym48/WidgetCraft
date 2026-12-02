package com.example.model

enum class AiApiFormat(val displayName: String) {
    OPENAI_COMPATIBLE("OpenAI-совместимый"),
    GEMINI("Google Gemini API"),
    ANTHROPIC("Anthropic Claude");

    companion object {
        fun fromRaw(raw: String?): AiApiFormat =
            entries.firstOrNull { it.name == raw } ?: OPENAI_COMPATIBLE
    }
}

enum class AiPreset(
    val displayName: String,
    val apiFormat: AiApiFormat,
    val defaultBaseUrl: String,
    val defaultModel: String,
    val requiresApiKey: Boolean
) {
    OPENAI(
        displayName = "OpenAI",
        apiFormat = AiApiFormat.OPENAI_COMPATIBLE,
        defaultBaseUrl = "https://api.openai.com/v1",
        defaultModel = "gpt-4o-mini",
        requiresApiKey = true
    ),
    OPENROUTER(
        displayName = "OpenRouter",
        apiFormat = AiApiFormat.OPENAI_COMPATIBLE,
        defaultBaseUrl = "https://openrouter.ai/api/v1",
        defaultModel = "google/gemini-2.5-flash",
        requiresApiKey = true
    ),
    GROQ(
        displayName = "Groq",
        apiFormat = AiApiFormat.OPENAI_COMPATIBLE,
        defaultBaseUrl = "https://api.groq.com/openai/v1",
        defaultModel = "llama-3.3-70b-versatile",
        requiresApiKey = true
    ),
    DEEPSEEK(
        displayName = "DeepSeek",
        apiFormat = AiApiFormat.OPENAI_COMPATIBLE,
        defaultBaseUrl = "https://api.deepseek.com/v1",
        defaultModel = "deepseek-chat",
        requiresApiKey = true
    ),
    GEMINI(
        displayName = "Gemini API",
        apiFormat = AiApiFormat.GEMINI,
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta",
        defaultModel = "gemini-2.5-flash",
        requiresApiKey = true
    ),
    ANTHROPIC(
        displayName = "Claude",
        apiFormat = AiApiFormat.ANTHROPIC,
        defaultBaseUrl = "https://api.anthropic.com/v1",
        defaultModel = "claude-3-7-sonnet-latest",
        requiresApiKey = true
    ),
    OLLAMA(
        displayName = "Ollama / Local",
        apiFormat = AiApiFormat.OPENAI_COMPATIBLE,
        defaultBaseUrl = "http://10.0.2.2:11434/v1",
        defaultModel = "qwen2.5-coder",
        requiresApiKey = false
    ),
    CUSTOM(
        displayName = "Свой URL",
        apiFormat = AiApiFormat.OPENAI_COMPATIBLE,
        defaultBaseUrl = "https://",
        defaultModel = "custom-model",
        requiresApiKey = false
    );

    companion object {
        fun fromRaw(raw: String?): AiPreset =
            entries.firstOrNull { it.name == raw } ?: OPENAI
    }
}

data class AiProviderConfig(
    val preset: AiPreset = AiPreset.OPENAI,
    val apiFormat: AiApiFormat = AiApiFormat.OPENAI_COMPATIBLE,
    val baseUrl: String = AiPreset.OPENAI.defaultBaseUrl,
    val model: String = AiPreset.OPENAI.defaultModel,
    val apiKey: String = ""
) {
    fun isReadyToUse(): Boolean {
        val cleanUrl = baseUrl.trim()
        val hasValidScheme = cleanUrl.startsWith("https://") || cleanUrl.startsWith("http://")
        val hasModel = model.trim().isNotEmpty()
        val keyOk = !preset.requiresApiKey || apiKey.trim().isNotEmpty()
        return hasValidScheme && hasModel && keyOk
    }
}

data class AiGeneratedWidget(
    val title: String,
    val description: String,
    val htmlCode: String,
    val cssCode: String,
    val jsCode: String,
    val phpCode: String = ""
)
