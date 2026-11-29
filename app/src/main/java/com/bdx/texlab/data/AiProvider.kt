package com.bdx.texlab.data

/** One AI provider a Max member may bring their own key for. */
data class AiProviderOption(
    /** The proxy's own id: `gemini`, `openai` or `xai`. */
    val id: String,
    val label: String,
    /** A model id that usually works for this provider; the field stays editable. */
    val modelHint: String,
    /** True when this provider can be handed the method's PDF, not just its recorded details. */
    val readsPdf: Boolean,
)

/** The provider and key the proxy holds for this member. [keyPreview] is the last four characters. */
data class AiProviderConfig(
    val provider: String,
    val model: String,
    val keyPreview: String,
    val updatedAt: String,
)

/** What `GET /api/ai/provider` reports for the signed-in member. */
data class AiProviderInfo(
    val options: List<AiProviderOption> = emptyList(),
    val configured: AiProviderConfig? = null,
    /** True only for a Max member: the proxy refuses a key from any other level. */
    val canSet: Boolean = false,
    /** False when the Worker has no KV namespace to keep keys in. */
    val kvReady: Boolean = true,
) {
    fun labelFor(id: String): String = options.firstOrNull { it.id == id }?.label ?: id
    fun option(id: String): AiProviderOption? = options.firstOrNull { it.id == id }

    /** The provider the screen starts on: the saved one, else the first on offer. */
    val initialProvider: String
        get() = configured?.provider ?: options.firstOrNull()?.id ?: "gemini"
}
