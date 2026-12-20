package com.example.engine

import android.util.Log
import com.example.data.GeneratedSceneSpec
import com.example.data.GeneratedVideoSpec
import com.example.data.SceneTransition
import com.example.data.VideoStyle
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AiVideoCoder"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class AiVideoCoder {

    private val videoSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Short punchy video project title (2-5 words)"),
            "engineCode" to Schema.string(
                description = "Pure JavaScript defining function render(ctx, t, w, h, p) { ... } using HTML5 Canvas 2D API. Deterministic based only on t (time in seconds). No external images, no fetch, no DOM access."
            ),
            "accentHex" to Schema.string(description = "Primary accent hex color like #00F0B5"),
            "bgHex" to Schema.string(description = "Background hex color like #0B0D12"),
            "suggestedStyle" to Schema.enumeration(
                values = VideoStyle.entries.map { it.name },
                description = "Closest visual style enum"
            ),
            "sceneSummary" to Schema.string(description = "One-sentence description of the animation")
        )
    )

    private val sceneSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Short scene title (2-4 words)"),
            "code" to Schema.string(
                description = "Pure JavaScript defining function render(ctx, t, w, h, p) { ... } for this single scene."
            ),
            "durationSec" to Schema.double(description = "Suggested duration in seconds between 2 and 12"),
            "transition" to Schema.enumeration(
                values = SceneTransition.entries.map { it.name },
                description = "Transition into this scene"
            )
        )
    )

    private val systemPrompt = content {
        text(
            """
            You are CodeFrame, an elite procedural motion-graphics & creative coding engineer.
            Your job is to WRITE deterministic HTML5 Canvas 2D JavaScript that renders breathtaking, smooth, studio-grade animated videos.

            STRICT CODE CONTRACT:
            1. Define EXACTLY: function render(ctx, t, w, h, p) { ... }
            2. `t` is elapsed time in seconds (float >= 0). `w` and `h` are canvas pixels. `p` has `{ title, accent, bg, width, height, fps, duration }`.
            3. Make the animation 100% deterministic from `t` (NO Math.random() inside render — use deterministic hashes like Math.sin(i * 127.1 + 311.7) * 43758.5453 % 1).
            4. Scale ALL coordinates, radii, line widths, and font sizes relative to `const s = Math.min(w, h) / 720;` so it looks razor sharp at 720p, 1080p, 9:16 vertical, 1:1 square, and 4K.
            5. NEVER use fetch(), XMLHttpRequest, Image URLs, localStorage, document, window.location, or external assets. Pure Canvas 2D API only!
            6. Craft rich visual depth: radial gradients, layered glowing geometry, smooth easing curves, subtle grain/grids, harmonic particles, crisp kinetic typography with bold hierarchy, and a clean progress indicator or seamless loop.
            7. Fill the entire background on frame 0 (`ctx.fillRect(0, 0, w, h)`) so there are no blank/transparent frames.
            8. Avoid syntax errors or undefined variables. Return ONLY valid raw JSON matching the schema.
            """.trimIndent()
        )
    }

    private fun buildVideoModel(name: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = name,
            systemInstruction = systemPrompt,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = videoSchema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig { thinkingLevel = level }
            }
        )

    private fun buildSceneModel(name: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = name,
            systemInstruction = systemPrompt,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = sceneSchema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig { thinkingLevel = level }
            }
        )

    private val primaryVideoModel by lazy { buildVideoModel("gemini-4-hydrogen", ThinkingLevel.LOW) }
    private val fallbackVideoModel by lazy { buildVideoModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL) }

    private val primarySceneModel by lazy { buildSceneModel("gemini-4-hydrogen", ThinkingLevel.LOW) }
    private val fallbackSceneModel by lazy { buildSceneModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL) }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun generateVideoCode(
        prompt: String,
        style: VideoStyle,
        width: Long,
        height: Long,
        fps: Long,
        durationSec: Double,
        onStreamProgress: (Int) -> Unit = {}
    ): Result<GeneratedVideoSpec> {
        val fullPrompt = """
            Create a complete procedural video render program.
            USER PROMPT: $prompt
            STYLE: ${style.label} (accent: ${style.accentHex}, background: ${style.bgHex})
            FORMAT: ${width}x${height} px at ${fps} FPS, duration ${durationSec} seconds.
            Make it visually extraordinary, layered, fluid, and unmistakably tailored to the prompt.
        """.trimIndent()
        return executeVideoGeneration(fullPrompt, style, onStreamProgress)
    }

    suspend fun iterateVideoCode(
        currentCode: String,
        instruction: String,
        style: VideoStyle,
        width: Long,
        height: Long,
        fps: Long,
        durationSec: Double,
        onStreamProgress: (Int) -> Unit = {}
    ): Result<GeneratedVideoSpec> {
        val fullPrompt = """
            Modify and elevate the existing CodeFrame Canvas video code according to the user's instruction.
            Keep the function signature `function render(ctx, t, w, h, p)` deterministic and error-free.
            TARGET FORMAT: ${width}x${height} px, ${fps} FPS, ${durationSec}s, style ${style.label}.
            USER EDIT INSTRUCTION: $instruction

            EXISTING CODE:
            $currentCode
        """.trimIndent()
        return executeVideoGeneration(fullPrompt, style, onStreamProgress)
    }

    private suspend fun executeVideoGeneration(
        fullPrompt: String,
        fallbackStyle: VideoStyle,
        onStreamProgress: (Int) -> Unit
    ): Result<GeneratedVideoSpec> {
        return try {
            val jsonString = runWithFallback(primaryVideoModel, fallbackVideoModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(fullPrompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        onStreamProgress(buffer.length)
                    }
                }
                buffer.toString()
            }
            if (jsonString.isBlank()) {
                return Result.failure(IllegalStateException("AI returned an empty response."))
            }
            val json = JSONObject(jsonString)
            val code = json.optString("engineCode").trim()
            if (code.isBlank()) {
                return Result.failure(IllegalStateException("AI response did not include video code."))
            }
            Result.success(
                GeneratedVideoSpec(
                    title = json.optString("title", "AI Coded Video").take(120).ifBlank { "AI Coded Video" },
                    engineCode = code,
                    accentHex = json.optString("accentHex", fallbackStyle.accentHex).ifBlank { fallbackStyle.accentHex },
                    bgHex = json.optString("bgHex", fallbackStyle.bgHex).ifBlank { fallbackStyle.bgHex },
                    suggestedStyle = VideoStyle.fromRaw(json.optString("suggestedStyle", fallbackStyle.name)),
                    sceneSummary = json.optString("sceneSummary", "Procedural animated video")
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Video generation timed out", e)
            Result.failure(Exception("Generation timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Video code generation failed", e)
            Result.failure(e)
        }
    }

    suspend fun generateSceneCode(
        projectTitle: String,
        scenePrompt: String,
        style: VideoStyle,
        durationSec: Double,
        transition: SceneTransition,
        onStreamProgress: (Int) -> Unit = {}
    ): Result<GeneratedSceneSpec> {
        val fullPrompt = """
            Create a single self-contained scene for the video project "$projectTitle".
            SCENE PROMPT: $scenePrompt
            STYLE: ${style.label} (accent: ${style.accentHex}, bg: ${style.bgHex})
            DURATION: $durationSec seconds
            TRANSITION INTO SCENE: ${transition.name}
            Define `function render(ctx, t, w, h, p)` starting cleanly at t=0.
        """.trimIndent()
        return try {
            val jsonString = runWithFallback(primarySceneModel, fallbackSceneModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(fullPrompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        onStreamProgress(buffer.length)
                    }
                }
                buffer.toString()
            }
            if (jsonString.isBlank()) {
                return Result.failure(IllegalStateException("AI returned an empty scene response."))
            }
            val json = JSONObject(jsonString)
            val code = json.optString("code").trim()
            if (code.isBlank()) {
                return Result.failure(IllegalStateException("AI response did not include scene code."))
            }
            Result.success(
                GeneratedSceneSpec(
                    title = json.optString("title", "New Scene").take(120).ifBlank { "New Scene" },
                    code = code,
                    durationSec = json.optDouble("durationSec", durationSec).coerceIn(0.5, 600.0),
                    transition = SceneTransition.fromRaw(json.optString("transition", transition.name))
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Scene generation timed out", e)
            Result.failure(Exception("Scene generation timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Scene generation failed", e)
            Result.failure(e)
        }
    }
}
