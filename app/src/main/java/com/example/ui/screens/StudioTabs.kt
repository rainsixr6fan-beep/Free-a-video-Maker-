package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AspectRatioPreset
import com.example.data.SceneTransition
import com.example.data.VideoProject
import com.example.data.VideoScene
import com.example.data.VideoStyle
import com.example.engine.VideoExporter
import com.example.engine.VideoTemplates
import com.example.ui.ExportState
import com.example.ui.GenerationState
import com.example.ui.components.StudioBadge
import com.example.ui.components.copyToClipboard
import com.example.ui.theme.CodeBackground
import com.example.ui.theme.JetBrainsMonoFamily
import org.json.JSONObject

@Composable
fun StudioPromptTab(
    project: VideoProject,
    promptText: String,
    onPromptChange: (String) -> Unit,
    selectedStyle: VideoStyle,
    onStyleSelected: (VideoStyle) -> Unit,
    generationState: GenerationState,
    onGenerate: () -> Unit,
    onIterate: (String) -> Unit,
    onFormatChange: (AspectRatioPreset?, Long?, Double?) -> Unit
) {
    val isGenerating = generationState is GenerationState.Streaming
    var customDurInput by remember(project.durationSec) {
        mutableStateOf(project.durationSec.toInt().toString())
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        OutlinedTextField(
            value = promptText,
            onValueChange = onPromptChange,
            label = { Text("Video Prompt") },
            placeholder = { Text(stringResource(R.string.prompt_hint)) },
            minLines = 3,
            maxLines = 6,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("video_prompt_input"),
            shape = MaterialTheme.shapes.medium,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface
            )
        )

        // Starter prompt ideas
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            VideoTemplates.QUICK_PROMPTS.forEach { idea ->
                FilterChip(
                    selected = false,
                    onClick = { onPromptChange(idea) },
                    label = {
                        Text(
                            text = idea.take(28) + if (idea.length > 28) "…" else "",
                            style = MaterialTheme.typography.labelSmall
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                )
            }
        }

        // Visual style chips
        Text(
            text = "Style",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            VideoStyle.entries.filter { it != VideoStyle.CUSTOM }.forEach { style ->
                FilterChip(
                    selected = selectedStyle == style,
                    onClick = { onStyleSelected(style) },
                    label = { Text(style.label, style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.primary
                    )
                )
            }
        }

        // Format controls card (Aspect ratio, FPS, Unlimited Duration)
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Format & Timing",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    StudioBadge(text = "NO CAPS", color = MaterialTheme.colorScheme.tertiary)
                }

                // Aspect ratios
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AspectRatioPreset.entries.filter { it != AspectRatioPreset.CUSTOM }.forEach { preset ->
                        FilterChip(
                            selected = project.aspectEnum() == preset,
                            onClick = { onFormatChange(preset, null, null) },
                            label = { Text(preset.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                // FPS selector
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "FPS:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    listOf(24L, 30L, 60L, 120L).forEach { fpsOpt ->
                        FilterChip(
                            selected = project.fps == fpsOpt,
                            onClick = { onFormatChange(null, fpsOpt, null) },
                            label = { Text("$fpsOpt", style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                // Duration slider + unlimited numeric input (up to 3600s)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Duration: ${"%.0f".format(project.durationSec)}s (up to 3600s)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(
                            value = project.durationSec.toFloat().coerceIn(2f, 120f),
                            onValueChange = {
                                val sec = it.toInt().toDouble()
                                customDurInput = sec.toInt().toString()
                                onFormatChange(null, null, sec)
                            },
                            valueRange = 2f..120f,
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary
                            )
                        )
                    }
                    OutlinedTextField(
                        value = customDurInput,
                        onValueChange = { raw ->
                            val digits = raw.filter { it.isDigit() }.take(4)
                            customDurInput = digits
                            digits.toDoubleOrNull()?.coerceIn(1.0, 3600.0)?.let { sec ->
                                onFormatChange(null, null, sec)
                            }
                        },
                        label = { Text("sec") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.width(84.dp)
                    )
                }
            }
        }

        // Primary AI Generation Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onGenerate,
                enabled = !isGenerating,
                modifier = Modifier
                    .weight(1.4f)
                    .height(52.dp)
                    .testTag("generate_video_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                if (isGenerating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isGenerating) "Coding…" else stringResource(R.string.generate_video_cta),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            OutlinedButton(
                onClick = { onIterate(promptText) },
                enabled = !isGenerating && promptText.isNotBlank(),
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .testTag("iterate_video_button"),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary)
            ) {
                Text(
                    text = stringResource(R.string.regenerate_cta),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }

        // One-tap refinement chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            VideoTemplates.REFINE_CHIPS.forEach { chip ->
                Surface(
                    onClick = { if (!isGenerating) onIterate(chip) },
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = "✦ $chip",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }

        // Streaming / result feedback banner
        AnimatedVisibility(visible = generationState !is GenerationState.Idle) {
            when (generationState) {
                is GenerationState.Streaming -> {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = generationState.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "${generationState.charsReceived} chars",
                                    fontFamily = JetBrainsMonoFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth(),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                        }
                    }
                }
                is GenerationState.Success -> {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = "✓ ${generationState.message}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp)
                        )
                    }
                }
                is GenerationState.Error -> {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = generationState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp)
                        )
                    }
                }
                GenerationState.Idle -> {}
            }
        }
    }
}

@Composable
fun StudioCodeTab(
    code: String,
    onCodeChange: (String) -> Unit,
    onApplyCode: () -> Unit,
    onAiFix: (String) -> Unit
) {
    val context = LocalContext.current
    val lineCount = remember(code) { code.count { it == '\n' } + 1 }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Code,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "render.js",
                    fontFamily = JetBrainsMonoFamily,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                StudioBadge(text = "$lineCount lines", color = MaterialTheme.colorScheme.secondary)
            }
            Row {
                IconButton(onClick = { copyToClipboard(context, "Video Code", code) }) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = stringResource(R.string.cd_copy),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        OutlinedTextField(
            value = code,
            onValueChange = onCodeChange,
            modifier = Modifier
                .fillMaxWidth()
                .height(340.dp)
                .testTag("code_editor_input"),
            textStyle = MaterialTheme.typography.bodySmall.copy(
                fontFamily = JetBrainsMonoFamily,
                color = MaterialTheme.colorScheme.onSurface
            ),
            shape = MaterialTheme.shapes.medium,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = CodeBackground,
                unfocusedContainerColor = CodeBackground,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline
            )
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onApplyCode,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("run_code_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Run Code", fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = { onAiFix("Fix any syntax errors, polish the visuals, and improve smoothness") },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("AI Polish", color = MaterialTheme.colorScheme.secondary)
            }
        }
    }
}

@Composable
fun StudioScenesTab(
    scenes: List<VideoScene>,
    generationState: GenerationState,
    onAddAiScene: (String, Double, SceneTransition) -> Unit,
    onDeleteScene: (VideoScene) -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Multi-Scene Timeline",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (scenes.isEmpty()) "Single scene active • Stack unlimited scenes"
                    else "${scenes.size} scenes • ${"%.1f".format(scenes.sumOf { it.durationSec })}s total",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Button(
                onClick = { showAddDialog = true },
                enabled = generationState !is GenerationState.Streaming,
                modifier = Modifier.testTag("add_scene_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("AI Scene")
            }
        }

        if (scenes.isEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Movie,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(34.dp)
                    )
                    Text(
                        text = "Chain unlimited AI-coded scenes",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Each scene gets its own Canvas render code and transitions seamlessly with Crossfade, Slide, Zoom, Glitch, or Wipe.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            scenes.forEachIndexed { idx, scene ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .background(
                                    MaterialTheme.colorScheme.secondaryContainer,
                                    RoundedCornerShape(10.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${idx + 1}",
                                fontFamily = JetBrainsMonoFamily,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = scene.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                StudioBadge(
                                    text = "${"%.1f".format(scene.durationSec)}s",
                                    color = MaterialTheme.colorScheme.primary
                                )
                                StudioBadge(
                                    text = scene.transitionEnum().label,
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                            }
                        }
                        IconButton(onClick = { onDeleteScene(scene) }) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = stringResource(R.string.cd_delete),
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var prompt by remember { mutableStateOf("") }
        var duration by remember { mutableDoubleStateOf(5.0) }
        var transition by remember { mutableStateOf(SceneTransition.CROSSFADE) }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add AI-Coded Scene") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = prompt,
                        onValueChange = { prompt = it },
                        label = { Text("Describe this scene") },
                        placeholder = { Text("e.g. Exploding cyan starfield revealing '2026'") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Duration: ${"%.0f".format(duration)}s",
                        style = MaterialTheme.typography.labelSmall
                    )
                    Slider(
                        value = duration.toFloat(),
                        onValueChange = { duration = it.toInt().toDouble() },
                        valueRange = 2f..20f
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SceneTransition.entries.forEach { tr ->
                            FilterChip(
                                selected = transition == tr,
                                onClick = { transition = tr },
                                label = { Text(tr.label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (prompt.isNotBlank()) {
                            onAddAiScene(prompt.trim(), duration, transition)
                            showAddDialog = false
                        }
                    }
                ) {
                    Text("Code Scene")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun StudioExportTab(
    project: VideoProject,
    scenes: List<VideoScene>,
    code: String,
    exportState: ExportState,
    onExportMp4: (Int, Int, Int, Double) -> Unit
) {
    val context = LocalContext.current
    var presetIdx by remember { mutableIntStateOf(1) } // 0=480p, 1=720p, 2=1080p
    var fps by remember { mutableIntStateOf(30) }
    val exportPresets = listOf(
        Triple("480p Fast", 854, 480),
        Triple("720p HD", 1280, 720),
        Triple("1080p FHD", 1920, 1080)
    )
    val selectedPreset = exportPresets[presetIdx]
    val effectiveDur = remember(project, scenes) {
        if (scenes.isNotEmpty()) scenes.sumOf { it.durationSec } else project.durationSec
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.large,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Native H.264 MP4 Export",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    StudioBadge(text = "NO WATERMARK", color = MaterialTheme.colorScheme.primary)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    exportPresets.forEachIndexed { idx, (label, _, _) ->
                        FilterChip(
                            selected = presetIdx == idx,
                            onClick = { presetIdx = idx },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("FPS:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    listOf(24, 30, 60).forEach { f ->
                        FilterChip(
                            selected = fps == f,
                            onClick = { fps = f },
                            label = { Text("$f", style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                val isVertical = project.height > project.width
                val outW = if (isVertical) selectedPreset.third else selectedPreset.second
                val outH = if (isVertical) selectedPreset.second else selectedPreset.third
                val frames = (effectiveDur * fps).toInt()

                Text(
                    text = "Output: ${outW}×${outH} • $fps FPS • ${"%.1f".format(effectiveDur)}s ($frames frames)",
                    fontFamily = JetBrainsMonoFamily,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Button(
                    onClick = { onExportMp4(outW, outH, fps, effectiveDur) },
                    enabled = exportState !is ExportState.Exporting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("export_mp4_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.export_mp4_cta), fontWeight = FontWeight.Bold)
                }

                AnimatedVisibility(visible = exportState !is ExportState.Idle) {
                    when (exportState) {
                        is ExportState.Exporting -> {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = exportState.progress.status,
                                    fontFamily = JetBrainsMonoFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                LinearProgressIndicator(
                                    progress = { exportState.progress.fraction },
                                    modifier = Modifier.fillMaxWidth(),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        is ExportState.Success -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "✓ ${exportState.label}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = {
                                    VideoExporter.shareVideoUri(context, exportState.uri, project.title)
                                }) {
                                    Icon(Icons.Rounded.Share, null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Share")
                                }
                            }
                        }
                        is ExportState.Error -> {
                            Text(
                                text = exportState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        ExportState.Idle -> {}
                    }
                }
            }
        }

        // Source code & player exports
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = {
                    val html = VideoExporter.buildHtmlFile(project.copy(engineCode = code), scenes)
                    val safeName = project.title.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "video" }
                    VideoExporter.shareTextAsFile(context, "$safeName.html", html, "text/html", "Share HTML5 Video Player")
                },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Rounded.Share, null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("HTML Player", maxLines = 1)
            }
            OutlinedButton(
                onClick = {
                    val safeName = project.title.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "video" }
                    VideoExporter.shareTextAsFile(context, "$safeName.js", code, "text/javascript", "Share Render JS Module")
                },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Rounded.Code, null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("JS Module", maxLines = 1)
            }
        }

        OutlinedButton(
            onClick = {
                val json = JSONObject().apply {
                    put("title", project.title)
                    put("prompt", project.prompt)
                    put("style", project.style)
                    put("width", project.width)
                    put("height", project.height)
                    put("fps", project.fps)
                    put("durationSec", effectiveDur)
                    put("engineCode", code)
                }.toString(2)
                copyToClipboard(context, "Project JSON", json)
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Copy Full JSON API Payload")
        }
    }
}
