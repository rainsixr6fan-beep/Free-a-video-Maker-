package com.example.ui.components

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.data.VideoProject
import com.example.data.VideoScene
import com.example.engine.VideoTemplates
import com.example.ui.theme.JetBrainsMonoFamily
import java.io.ByteArrayInputStream

private class PreviewBridge(
    private val mainHandler: Handler,
    private val onProgressUpdate: (Double, Double, Boolean) -> Unit,
    private val onJsError: (String) -> Unit
) {
    @JavascriptInterface
    fun onProgress(currentSec: Double, totalSec: Double, isPlaying: Boolean) {
        mainHandler.post { onProgressUpdate(currentSec, totalSec, isPlaying) }
    }

    @JavascriptInterface
    fun onError(message: String) {
        mainHandler.post { onJsError(message) }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun VideoPreviewPlayer(
    project: VideoProject,
    scenes: List<VideoScene>,
    revision: Int,
    onWebViewReady: (WebView?) -> Unit = {},
    onFullscreenClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var isPlaying by remember { mutableStateOf(true) }
    var isLooping by remember { mutableStateOf(true) }
    var currentSec by remember { mutableDoubleStateOf(0.0) }
    var totalSec by remember { mutableDoubleStateOf(project.durationSec.coerceAtLeast(0.5)) }
    var jsError by remember { mutableStateOf<String?>(null) }
    var speed by remember { mutableStateOf(1.0) }

    val ratio = remember(project.width, project.height) {
        (project.width.toFloat() / project.height.coerceAtLeast(1L).toFloat()).coerceIn(0.65f, 2.35f)
    }

    val htmlContent = remember(project.id, project.width, project.height, project.fps, project.durationSec, project.engineCode, scenes, revision) {
        VideoTemplates.buildStandaloneHtml(project, scenes, autoPlay = true, embeddedControls = false)
    }

    DisposableEffect(Unit) {
        onDispose {
            onWebViewReady(null)
            webViewRef?.apply {
                stopLoading()
                removeJavascriptInterface("CodeFrameBridge")
                destroy()
            }
            webViewRef = null
        }
    }

    LaunchedEffect(htmlContent) {
        jsError = null
        isPlaying = true
        currentSec = 0.0
        webViewRef?.loadDataWithBaseURL("about:blank", htmlContent, "text/html", "UTF-8", null)
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Top subtle telemetry bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatusDot(
                        active = isPlaying && jsError == null,
                        activeColor = MaterialTheme.colorScheme.primary,
                        inactiveColor = MaterialTheme.colorScheme.tertiary
                    )
                    Text(
                        text = "${project.width}×${project.height}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "• ${project.fps} FPS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (scenes.size > 1) {
                        Text(
                            text = "• ${scenes.size} SCENES",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
                Text(
                    text = "v${project.version}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Sandboxed live canvas viewport
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(ratio)
                    .background(Color(0xFF06070A)),
                contentAlignment = Alignment.Center
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            setBackgroundColor(android.graphics.Color.parseColor("#06070A"))
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = false
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            @Suppress("DEPRECATION")
                            settings.allowFileAccessFromFileURLs = false
                            @Suppress("DEPRECATION")
                            settings.allowUniversalAccessFromFileURLs = false
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            settings.cacheMode = WebSettings.LOAD_NO_CACHE
                            settings.useWideViewPort = false
                            webViewClient = object : WebViewClient() {
                                override fun shouldInterceptRequest(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): WebResourceResponse? {
                                    val scheme = request?.url?.scheme.orEmpty()
                                    return if (scheme == "http" || scheme == "https") {
                                        // Block external network calls from AI-generated canvas code
                                        WebResourceResponse(
                                            "text/plain",
                                            "UTF-8",
                                            403,
                                            "Blocked",
                                            emptyMap(),
                                            ByteArrayInputStream(ByteArray(0))
                                        )
                                    } else {
                                        super.shouldInterceptRequest(view, request)
                                    }
                                }
                            }
                            addJavascriptInterface(
                                PreviewBridge(
                                    mainHandler = mainHandler,
                                    onProgressUpdate = { cur, dur, playing ->
                                        currentSec = cur
                                        totalSec = dur.coerceAtLeast(0.5)
                                        isPlaying = playing
                                    },
                                    onJsError = { msg -> jsError = msg }
                                ),
                                "CodeFrameBridge"
                            )
                            webViewRef = this
                            onWebViewReady(this)
                            loadDataWithBaseURL("about:blank", htmlContent, "text/html", "UTF-8", null)
                        }
                    }
                )
            }

            if (jsError != null) {
                Text(
                    text = "Runtime: ${jsError.orEmpty()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.errorContainer)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }

            // Timeline scrubber + playback controls
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = formatTimecode(currentSec),
                        fontFamily = JetBrainsMonoFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Slider(
                        value = (currentSec / totalSec.coerceAtLeast(0.5)).toFloat().coerceIn(0f, 1f),
                        onValueChange = { frac ->
                            val target = frac * totalSec
                            currentSec = target
                            webViewRef?.evaluateJavascript("window.__cfSeek && window.__cfSeek($target);", null)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp),
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                        )
                    )
                    Text(
                        text = formatTimecode(totalSec),
                        fontFamily = JetBrainsMonoFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                val next = !isPlaying
                                isPlaying = next
                                webViewRef?.evaluateJavascript(
                                    if (next) "window.__cfPlay && window.__cfPlay();"
                                    else "window.__cfPause && window.__cfPause();",
                                    null
                                )
                            },
                            modifier = Modifier.testTag("preview_play_pause_button")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = stringResource(R.string.cd_play_pause),
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        IconButton(onClick = {
                            currentSec = 0.0
                            webViewRef?.evaluateJavascript("window.__cfSeek && window.__cfSeek(0); window.__cfPlay && window.__cfPlay();", null)
                        }) {
                            Icon(
                                imageVector = Icons.Rounded.Replay,
                                contentDescription = stringResource(R.string.cd_restart),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        IconButton(onClick = {
                            isLooping = !isLooping
                            webViewRef?.evaluateJavascript("window.__cfSetLoop && window.__cfSetLoop($isLooping);", null)
                        }) {
                            Icon(
                                imageVector = Icons.Rounded.Repeat,
                                contentDescription = stringResource(R.string.cd_toggle_loop),
                                tint = if (isLooping) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            onClick = {
                                val nextSpeed = when (speed) {
                                    0.5 -> 1.0
                                    1.0 -> 1.5
                                    1.5 -> 2.0
                                    else -> 0.5
                                }
                                speed = nextSpeed
                                webViewRef?.evaluateJavascript("window.__cfSetSpeed && window.__cfSetSpeed($nextSpeed);", null)
                            },
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "${speed}x",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                        if (onFullscreenClick != null) {
                            Spacer(modifier = Modifier.width(4.dp))
                            IconButton(onClick = onFullscreenClick) {
                                Icon(
                                    imageVector = Icons.Rounded.Fullscreen,
                                    contentDescription = stringResource(R.string.cd_fullscreen),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatTimecode(sec: Double): String {
    val safe = sec.coerceAtLeast(0.0)
    val mins = (safe / 60).toInt()
    val remSec = (safe % 60).toInt()
    val hundredths = ((safe - safe.toInt()) * 100).toInt().coerceIn(0, 99)
    return "%02d:%02d.%02d".format(mins, remSec, hundredths)
}
