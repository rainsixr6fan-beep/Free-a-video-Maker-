package com.example.ui.screens

import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.VideoProject
import com.example.data.VideoScene
import com.example.data.VideoStyle
import com.example.ui.CodeFrameViewModel
import com.example.ui.ExportState
import com.example.ui.GenerationState
import com.example.ui.components.StudioBadge
import com.example.ui.components.VideoPreviewPlayer

@Composable
fun StudioScreen(
    project: VideoProject,
    scenes: List<VideoScene>,
    draftCode: String,
    renderRevision: Int,
    generationState: GenerationState,
    exportState: ExportState,
    viewModel: CodeFrameViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var promptText by remember(project.id) { mutableStateOf(project.prompt) }
    var selectedStyle by remember(project.id) { mutableStateOf(project.styleEnum()) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var showFullscreen by remember { mutableStateOf(false) }

    val tabLabels = listOf("Prompt", "Code", "Scenes", "Export")

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header banner with subtle procedural artwork backdrop
                Surface(
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Image(
                            painter = painterResource(id = R.drawable.img_studio_banner),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            alpha = 0.55f,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(86.dp)
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(86.dp)
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(
                                            MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                                            MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                                            MaterialTheme.colorScheme.surface.copy(alpha = 0.25f)
                                        )
                                    )
                                )
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(86.dp)
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    StudioBadge(
                                        text = "UNLIMITED",
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.AllInclusive,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = project.title,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { viewModel.toggleProjectStar(project) },
                                    modifier = Modifier.testTag("studio_star_button")
                                ) {
                                    Icon(
                                        imageVector = if (project.starred) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                        contentDescription = stringResource(R.string.cd_star),
                                        tint = if (project.starred) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.newBlankProject() },
                                    modifier = Modifier.testTag("studio_new_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = stringResource(R.string.cd_add),
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.saveActiveProject() },
                                    modifier = Modifier.testTag("studio_save_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Save,
                                        contentDescription = stringResource(R.string.save_project_cta),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }

                // Live deterministic video code player
                VideoPreviewPlayer(
                    project = project,
                    scenes = scenes,
                    revision = renderRevision,
                    onWebViewReady = { webViewRef = it },
                    onFullscreenClick = { showFullscreen = true }
                )

                // Segmented Workbench Switcher
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    tabLabels.forEachIndexed { idx, label ->
                        SegmentedButton(
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = tabLabels.size),
                            colors = SegmentedButtonDefaults.colors(
                                activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                activeContentColor = MaterialTheme.colorScheme.primary,
                                inactiveContainerColor = MaterialTheme.colorScheme.surface,
                                inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            modifier = Modifier.testTag("studio_tab_${label.lowercase()}")
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1
                            )
                        }
                    }
                }

                when (selectedTab) {
                    0 -> StudioPromptTab(
                        project = project,
                        promptText = promptText,
                        onPromptChange = { promptText = it },
                        selectedStyle = selectedStyle,
                        onStyleSelected = { style ->
                            selectedStyle = style
                            viewModel.updateFormat(style = style)
                        },
                        generationState = generationState,
                        onGenerate = { viewModel.generateVideo(promptText, selectedStyle) },
                        onIterate = { instr -> viewModel.iterateCurrentVideo(instr) },
                        onFormatChange = { ratio, fps, dur ->
                            viewModel.updateFormat(aspectRatio = ratio, fps = fps, durationSec = dur)
                        }
                    )
                    1 -> StudioCodeTab(
                        code = draftCode,
                        onCodeChange = { viewModel.updateDraftCode(it) },
                        onApplyCode = { viewModel.applyDraftCodeToPreview() },
                        onAiFix = { instr -> viewModel.iterateCurrentVideo(instr) }
                    )
                    2 -> StudioScenesTab(
                        scenes = scenes,
                        generationState = generationState,
                        onAddAiScene = { p, d, t -> viewModel.addAiScene(p, d, t) },
                        onDeleteScene = { viewModel.deleteScene(it) }
                    )
                    3 -> StudioExportTab(
                        project = project,
                        scenes = scenes,
                        code = draftCode,
                        exportState = exportState,
                        onExportMp4 = { w, h, fps, dur ->
                            viewModel.exportMp4(context, webViewRef, w, h, fps, dur)
                        }
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showFullscreen) {
        BackHandler { showFullscreen = false }
        Dialog(
            onDismissRequest = { showFullscreen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                VideoPreviewPlayer(
                    project = project,
                    scenes = scenes,
                    revision = renderRevision,
                    modifier = Modifier.fillMaxWidth()
                )
                IconButton(
                    onClick = { showFullscreen = false },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surface)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_close),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}
