package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class VideoStyle(val label: String, val accentHex: String, val bgHex: String) {
    KINETIC("Kinetic Type", "#00F0B5", "#0B0D12"),
    CINEMATIC("Cinematic", "#FFB547", "#0A090F"),
    NEON_CYBER("Neon Cyber", "#00F0B5", "#070912"),
    MINIMAL_GEO("Minimal Geo", "#F2F5FA", "#0D1017"),
    PARTICLE_FX("Particles", "#8B6EFF", "#080A14"),
    DATA_VIZ("Data Story", "#38BDF8", "#0B0E17"),
    SHADER_ART("Generative", "#FF6B9D", "#0A0710"),
    CUSTOM("Custom", "#00F0B5", "#0B0D12");

    companion object {
        fun fromRaw(raw: String?): VideoStyle =
            entries.firstOrNull { it.name == raw } ?: KINETIC
    }
}

enum class AspectRatioPreset(val label: String, val width: Long, val height: Long) {
    LANDSCAPE_16_9("16:9", 1280L, 720L),
    PORTRAIT_9_16("9:16", 720L, 1280L),
    SQUARE_1_1("1:1", 1080L, 1080L),
    SOCIAL_4_5("4:5", 1080L, 1350L),
    ULTRAWIDE_21_9("21:9", 1920L, 822L),
    CUSTOM("Custom", 1920L, 1080L);

    companion object {
        fun fromRaw(raw: String?): AspectRatioPreset =
            entries.firstOrNull { it.name == raw } ?: LANDSCAPE_16_9
    }
}

enum class SceneTransition(val label: String) {
    CUT("Cut"),
    CROSSFADE("Crossfade"),
    SLIDE_LEFT("Slide"),
    ZOOM_IN("Zoom"),
    GLITCH("Glitch"),
    WIPE("Wipe");

    companion object {
        fun fromRaw(raw: String?): SceneTransition =
            entries.firstOrNull { it.name == raw } ?: CROSSFADE
    }
}

enum class ApiKeyScope(val label: String) {
    READ_ONLY("Read Only"),
    GENERATE("Generate"),
    FULL_ACCESS("Full Access");

    companion object {
        fun fromRaw(raw: String?): ApiKeyScope =
            entries.firstOrNull { it.name == raw } ?: FULL_ACCESS
    }
}

@Keep
@IgnoreExtraProperties
data class VideoProject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "Untitled Video",
    val prompt: String = "",
    val style: String = VideoStyle.KINETIC.name,
    val aspectRatio: String = AspectRatioPreset.LANDSCAPE_16_9.name,
    val width: Long = 1280L,
    val height: Long = 720L,
    val fps: Long = 60L,
    val durationSec: Double = 10.0,
    val engineCode: String = "",
    val accentHex: String = "#00F0B5",
    val bgHex: String = "#0B0D12",
    val sceneCount: Long = 1L,
    val version: Long = 1L,
    val starred: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun styleEnum(): VideoStyle = VideoStyle.fromRaw(style)
    fun aspectEnum(): AspectRatioPreset = AspectRatioPreset.fromRaw(aspectRatio)
    val totalFrames: Long get() = (durationSec * fps).toLong().coerceAtLeast(1L)
}

@Keep
@IgnoreExtraProperties
data class VideoScene(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val orderIndex: Long = 0L,
    val title: String = "Scene",
    val prompt: String = "",
    val durationSec: Double = 4.0,
    val transition: String = SceneTransition.CROSSFADE.name,
    val code: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun transitionEnum(): SceneTransition = SceneTransition.fromRaw(transition)
}

@Keep
@IgnoreExtraProperties
data class ApiKeyEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val label: String = "",
    val keyPrefix: String = "",
    val keyHash: String = "",
    val scope: String = ApiKeyScope.FULL_ACCESS.name,
    val enabled: Boolean = true,
    val requestCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun scopeEnum(): ApiKeyScope = ApiKeyScope.fromRaw(scope)
}

@Keep
@IgnoreExtraProperties
data class ApiRequestLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val method: String = "GET",
    val endpoint: String = "/api/v1/status",
    val statusCode: Long = 200L,
    val latencyMs: Long = 0L,
    val summary: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class GeneratedVideoSpec(
    val title: String,
    val engineCode: String,
    val accentHex: String,
    val bgHex: String,
    val suggestedStyle: VideoStyle,
    val sceneSummary: String
)

data class GeneratedSceneSpec(
    val title: String,
    val code: String,
    val durationSec: Double,
    val transition: SceneTransition
)
