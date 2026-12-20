package com.example.ui

import android.content.Context
import android.net.Uri
import android.webkit.WebView
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ApiKeyEntry
import com.example.data.ApiKeyScope
import com.example.data.ApiRequestLog
import com.example.data.AspectRatioPreset
import com.example.data.CodeFrameRepository
import com.example.data.SceneTransition
import com.example.data.VideoProject
import com.example.data.VideoScene
import com.example.data.VideoStyle
import com.example.engine.AiVideoCoder
import com.example.engine.ApiServerStatus
import com.example.engine.ExportProgress
import com.example.engine.LocalApiServer
import com.example.engine.VideoExporter
import com.example.engine.VideoTemplates
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface DataUiState<out T> {
    data object Loading : DataUiState<Nothing>
    data class Success<T>(val data: T) : DataUiState<T>
    data class Error(val message: String) : DataUiState<Nothing>
}

sealed interface GenerationState {
    data object Idle : GenerationState
    data class Streaming(val label: String, val charsReceived: Int) : GenerationState
    data class Success(val message: String) : GenerationState
    data class Error(val message: String) : GenerationState
}

sealed interface ExportState {
    data object Idle : ExportState
    data class Exporting(val progress: ExportProgress) : ExportState
    data class Success(val uri: Uri, val label: String) : ExportState
    data class Error(val message: String) : ExportState
}

enum class AppDestination { STUDIO, LIBRARY, API, ACCOUNT }

@OptIn(ExperimentalCoroutinesApi::class)
class CodeFrameViewModel(
    private val repository: CodeFrameRepository,
    private val aiCoder: AiVideoCoder = AiVideoCoder()
) : ViewModel() {

    private val _activeDestination = MutableStateFlow(AppDestination.STUDIO)
    val activeDestination: StateFlow<AppDestination> = _activeDestination.asStateFlow()

    private val _activeProject = MutableStateFlow(VideoTemplates.starterProject())
    val activeProject: StateFlow<VideoProject> = _activeProject.asStateFlow()

    private val _draftCode = MutableStateFlow(VideoTemplates.DEFAULT_STARTER_CODE)
    val draftCode: StateFlow<String> = _draftCode.asStateFlow()

    private val _renderRevision = MutableStateFlow(1)
    val renderRevision: StateFlow<Int> = _renderRevision.asStateFlow()

    private val _generationState = MutableStateFlow<GenerationState>(GenerationState.Idle)
    val generationState: StateFlow<GenerationState> = _generationState.asStateFlow()

    private val _exportState = MutableStateFlow<ExportState>(ExportState.Idle)
    val exportState: StateFlow<ExportState> = _exportState.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _freshlyCreatedApiKey = MutableStateFlow<Pair<String, String>?>(null)
    val freshlyCreatedApiKey: StateFlow<Pair<String, String>?> = _freshlyCreatedApiKey.asStateFlow()

    private val _playgroundResponse = MutableStateFlow<Pair<Int, String>?>(null)
    val playgroundResponse: StateFlow<Pair<Int, String>?> = _playgroundResponse.asStateFlow()

    private val _playgroundLoading = MutableStateFlow(false)
    val playgroundLoading: StateFlow<Boolean> = _playgroundLoading.asStateFlow()

    private val _apiServerStatus = MutableStateFlow(ApiServerStatus())
    val apiServerStatus: StateFlow<ApiServerStatus> = _apiServerStatus.asStateFlow()

    // Two-tier cancellation-safe Firestore flows
    val projectsState: StateFlow<DataUiState<List<VideoProject>>> = repository.observeProjects()
        .map<List<VideoProject>, DataUiState<List<VideoProject>>> { DataUiState.Success(it) }
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            emit(DataUiState.Error((fsErr ?: error).message ?: "Failed to load projects."))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DataUiState.Loading)

    val scenesState: StateFlow<List<VideoScene>> = _activeProject
        .map { it.id }
        .flatMapLatest { projectId ->
            if (projectId.isBlank()) flowOf(emptyList())
            else repository.observeScenes(projectId)
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val apiKeysState: StateFlow<DataUiState<List<ApiKeyEntry>>> = repository.observeApiKeys()
        .map<List<ApiKeyEntry>, DataUiState<List<ApiKeyEntry>>> { DataUiState.Success(it) }
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            emit(DataUiState.Error((fsErr ?: error).message ?: "Failed to load API keys."))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DataUiState.Loading)

    val apiLogsState: StateFlow<List<ApiRequestLog>> = repository.observeApiLogs()
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val localApiServer = LocalApiServer(
        repository = repository,
        aiCoder = aiCoder,
        scope = viewModelScope,
        apiKeysProvider = { (apiKeysState.value as? DataUiState.Success)?.data ?: emptyList() },
        onStatusChanged = { status -> _apiServerStatus.value = status }
    )

    init {
        // Boot embedded REST API server automatically on port 8787 (localhost-safe by default until user toggles LAN)
        localApiServer.start(port = 8787, localhostOnly = true, requireAuth = false)
    }

    override fun onCleared() {
        localApiServer.stop()
        super.onCleared()
    }

    fun navigate(destination: AppDestination) {
        _activeDestination.value = destination
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun clearFreshApiKey() {
        _freshlyCreatedApiKey.value = null
    }

    fun resetGenerationState() {
        _generationState.value = GenerationState.Idle
    }

    fun resetExportState() {
        _exportState.value = ExportState.Idle
    }

    fun newBlankProject() {
        val fresh = VideoTemplates.starterProject("New Video ${(100..999).random()}")
        _activeProject.value = fresh
        _draftCode.value = fresh.engineCode
        _renderRevision.value++
        _activeDestination.value = AppDestination.STUDIO
    }

    fun openProject(project: VideoProject) {
        _activeProject.value = project
        _draftCode.value = project.engineCode
        _renderRevision.value++
        _activeDestination.value = AppDestination.STUDIO
    }

    fun updateDraftCode(code: String) {
        _draftCode.value = code
    }

    fun applyDraftCodeToPreview() {
        _activeProject.value = _activeProject.value.copy(engineCode = _draftCode.value)
        _renderRevision.value++
        _toastMessage.value = "Code compiled to live preview"
    }

    fun updateFormat(
        aspectRatio: AspectRatioPreset? = null,
        width: Long? = null,
        height: Long? = null,
        fps: Long? = null,
        durationSec: Double? = null,
        style: VideoStyle? = null,
        title: String? = null
    ) {
        val cur = _activeProject.value
        val nextW = width ?: aspectRatio?.width ?: cur.width
        val nextH = height ?: aspectRatio?.height ?: cur.height
        val nextRatio = aspectRatio?.name ?: cur.aspectRatio
        _activeProject.value = cur.copy(
            title = title ?: cur.title,
            aspectRatio = nextRatio,
            width = nextW.coerceIn(128L, 7680L),
            height = nextH.coerceIn(128L, 4320L),
            fps = (fps ?: cur.fps).coerceIn(1L, 120L),
            durationSec = (durationSec ?: cur.durationSec).coerceIn(0.5, 3600.0),
            style = style?.name ?: cur.style,
            accentHex = style?.accentHex ?: cur.accentHex,
            bgHex = style?.bgHex ?: cur.bgHex
        )
        _renderRevision.value++
    }

    fun generateVideo(prompt: String, style: VideoStyle) {
        val trimmed = prompt.trim()
        if (trimmed.isBlank()) {
            _generationState.value = GenerationState.Error("Describe the video you want CodeFrame to code.")
            return
        }
        viewModelScope.launch {
            val cur = _activeProject.value
            _generationState.value = GenerationState.Streaming("Coding animation with AI…", 0)
            val result = aiCoder.generateVideoCode(
                prompt = trimmed,
                style = style,
                width = cur.width,
                height = cur.height,
                fps = cur.fps,
                durationSec = cur.durationSec,
                onStreamProgress = { chars ->
                    _generationState.value = GenerationState.Streaming("Writing Canvas code…", chars)
                }
            )
            result.onSuccess { spec ->
                val toSave = cur.copy(
                    title = spec.title,
                    prompt = trimmed,
                    style = spec.suggestedStyle.name,
                    engineCode = spec.engineCode,
                    accentHex = spec.accentHex,
                    bgHex = spec.bgHex,
                    sceneCount = 1L,
                    version = 1L
                )
                val saved = repository.createProject(toSave)
                saved.onSuccess { persisted ->
                    _activeProject.value = persisted
                    _draftCode.value = persisted.engineCode
                    _renderRevision.value++
                    _generationState.value = GenerationState.Success("Generated \"${persisted.title}\" & saved to cloud")
                }.onFailure { err ->
                    // Still load generated code into live preview even if cloud save failed
                    _activeProject.value = toSave
                    _draftCode.value = toSave.engineCode
                    _renderRevision.value++
                    _generationState.value = GenerationState.Error(
                        "Preview ready, cloud save failed: ${err.localizedMessage}"
                    )
                }
            }.onFailure { err ->
                _generationState.value = GenerationState.Error(
                    err.localizedMessage ?: "AI video coding failed."
                )
            }
        }
    }

    fun iterateCurrentVideo(instruction: String) {
        val trimmed = instruction.trim()
        if (trimmed.isBlank()) return
        viewModelScope.launch {
            val cur = _activeProject.value
            _generationState.value = GenerationState.Streaming("Refactoring video code…", 0)
            val result = aiCoder.iterateVideoCode(
                currentCode = _draftCode.value.ifBlank { cur.engineCode },
                instruction = trimmed,
                style = cur.styleEnum(),
                width = cur.width,
                height = cur.height,
                fps = cur.fps,
                durationSec = cur.durationSec,
                onStreamProgress = { chars ->
                    _generationState.value = GenerationState.Streaming("Updating animation code…", chars)
                }
            )
            result.onSuccess { spec ->
                val nextVersion = cur.version + 1L
                val updated = cur.copy(
                    title = spec.title.ifBlank { cur.title },
                    prompt = "$trimmed • ${cur.prompt}".take(4000),
                    engineCode = spec.engineCode,
                    accentHex = spec.accentHex,
                    bgHex = spec.bgHex,
                    version = nextVersion
                )
                _activeProject.value = updated
                _draftCode.value = updated.engineCode
                _renderRevision.value++
                if (cur.id.isNotBlank()) {
                    repository.updateProject(
                        projectId = cur.id,
                        title = updated.title,
                        prompt = updated.prompt,
                        engineCode = updated.engineCode,
                        accentHex = updated.accentHex,
                        bgHex = updated.bgHex,
                        version = nextVersion
                    )
                }
                _generationState.value = GenerationState.Success("Updated to v$nextVersion")
            }.onFailure { err ->
                _generationState.value = GenerationState.Error(
                    err.localizedMessage ?: "Failed to iterate video code."
                )
            }
        }
    }

    fun saveActiveProject() {
        viewModelScope.launch {
            val cur = _activeProject.value.copy(engineCode = _draftCode.value)
            if (cur.id.isBlank()) {
                repository.createProject(cur)
                    .onSuccess { saved ->
                        _activeProject.value = saved
                        _toastMessage.value = "Saved \"${saved.title}\""
                    }
                    .onFailure { _toastMessage.value = "Save failed: ${it.localizedMessage}" }
            } else {
                val nextVer = cur.version + 1L
                repository.updateProject(
                    projectId = cur.id,
                    title = cur.title,
                    prompt = cur.prompt,
                    style = cur.style,
                    aspectRatio = cur.aspectRatio,
                    width = cur.width,
                    height = cur.height,
                    fps = cur.fps,
                    durationSec = cur.durationSec,
                    engineCode = cur.engineCode,
                    accentHex = cur.accentHex,
                    bgHex = cur.bgHex,
                    sceneCount = maxOf(1L, scenesState.value.size.toLong()),
                    version = nextVer,
                    starred = cur.starred
                ).onSuccess {
                    _activeProject.value = cur.copy(version = nextVer)
                    _toastMessage.value = "Saved v$nextVer"
                }.onFailure {
                    _toastMessage.value = "Update failed: ${it.localizedMessage}"
                }
            }
        }
    }

    fun toggleProjectStar(project: VideoProject) {
        viewModelScope.launch {
            val next = !project.starred
            if (project.id == _activeProject.value.id) {
                _activeProject.value = _activeProject.value.copy(starred = next)
            }
            if (project.id.isNotBlank()) {
                repository.updateProject(projectId = project.id, starred = next)
            }
        }
    }

    fun duplicateProject(project: VideoProject) {
        viewModelScope.launch {
            val copy = project.copy(
                id = "",
                title = "${project.title} (Copy)".take(120),
                version = 1L,
                starred = false
            )
            repository.createProject(copy)
                .onSuccess { _toastMessage.value = "Duplicated \"${project.title}\"" }
                .onFailure { _toastMessage.value = "Duplicate failed: ${it.localizedMessage}" }
        }
    }

    fun deleteProject(project: VideoProject) {
        viewModelScope.launch {
            if (project.id.isBlank()) return@launch
            repository.deleteProject(project.id)
                .onSuccess {
                    if (_activeProject.value.id == project.id) {
                        val starter = VideoTemplates.starterProject()
                        _activeProject.value = starter
                        _draftCode.value = starter.engineCode
                        _renderRevision.value++
                    }
                    _toastMessage.value = "Deleted \"${project.title}\""
                }
                .onFailure { _toastMessage.value = "Delete failed: ${it.localizedMessage}" }
        }
    }

    fun addAiScene(scenePrompt: String, durationSec: Double, transition: SceneTransition) {
        viewModelScope.launch {
            var project = _activeProject.value
            if (project.id.isBlank()) {
                val created = repository.createProject(project.copy(engineCode = _draftCode.value))
                    .getOrElse {
                        _toastMessage.value = "Save project first: ${it.localizedMessage}"
                        return@launch
                    }
                project = created
                _activeProject.value = created
            }

            _generationState.value = GenerationState.Streaming("Coding new scene…", 0)
            val result = aiCoder.generateSceneCode(
                projectTitle = project.title,
                scenePrompt = scenePrompt,
                style = project.styleEnum(),
                durationSec = durationSec,
                transition = transition,
                onStreamProgress = { chars ->
                    _generationState.value = GenerationState.Streaming("Writing scene JS…", chars)
                }
            )
            result.onSuccess { spec ->
                val currentScenes = scenesState.value
                // If this is the first scene added, seed scene 0 with the existing main code so nothing is lost
                if (currentScenes.isEmpty()) {
                    repository.addScene(
                        project.id,
                        VideoScene(
                            title = "Main Scene",
                            prompt = project.prompt,
                            durationSec = project.durationSec,
                            transition = SceneTransition.CUT.name,
                            orderIndex = 0L,
                            code = _draftCode.value
                        )
                    )
                }
                val orderIdx = if (currentScenes.isEmpty()) 1L else currentScenes.size.toLong()
                repository.addScene(
                    project.id,
                    VideoScene(
                        title = spec.title,
                        prompt = scenePrompt,
                        durationSec = spec.durationSec,
                        transition = spec.transition.name,
                        orderIndex = orderIdx,
                        code = spec.code
                    )
                ).onSuccess {
                    val newCount = orderIdx + 1L
                    val newTotalDur = (if (currentScenes.isEmpty()) project.durationSec else currentScenes.sumOf { it.durationSec }) + spec.durationSec
                    repository.updateProject(
                        projectId = project.id,
                        sceneCount = newCount,
                        durationSec = newTotalDur.coerceIn(0.5, 3600.0)
                    )
                    _activeProject.value = _activeProject.value.copy(
                        sceneCount = newCount,
                        durationSec = newTotalDur.coerceIn(0.5, 3600.0)
                    )
                    _renderRevision.value++
                    _generationState.value = GenerationState.Success("Added scene \"${spec.title}\"")
                }
            }.onFailure { err ->
                _generationState.value = GenerationState.Error(err.localizedMessage ?: "Scene generation failed.")
            }
        }
    }

    fun deleteScene(scene: VideoScene) {
        viewModelScope.launch {
            val pid = _activeProject.value.id
            if (pid.isBlank() || scene.id.isBlank()) return@launch
            repository.deleteScene(pid, scene.id).onSuccess {
                val remaining = (scenesState.value.size - 1).coerceAtLeast(1).toLong()
                repository.updateProject(projectId = pid, sceneCount = remaining)
                _renderRevision.value++
                _toastMessage.value = "Removed scene"
            }
        }
    }

    fun exportMp4(
        context: Context,
        webView: WebView?,
        width: Int,
        height: Int,
        fps: Int,
        durationSec: Double
    ) {
        if (webView == null) {
            _exportState.value = ExportState.Error("Preview player is not ready yet.")
            return
        }
        viewModelScope.launch {
            _exportState.value = ExportState.Exporting(
                ExportProgress(0, (durationSec * fps).toInt().coerceAtLeast(1), "Starting encoder…")
            )
            val result = VideoExporter.exportToMp4(
                context = context,
                webView = webView,
                project = _activeProject.value.copy(engineCode = _draftCode.value),
                exportWidth = width,
                exportHeight = height,
                exportFps = fps,
                durationSec = durationSec,
                onProgress = { progress -> _exportState.value = ExportState.Exporting(progress) }
            )
            result.onSuccess { uri ->
                _exportState.value = ExportState.Success(uri, "Saved ${width}×${height} @ ${fps} FPS to Movies/CodeFrame")
            }.onFailure { err ->
                _exportState.value = ExportState.Error(err.localizedMessage ?: "MP4 export failed.")
            }
        }
    }

    // --- API Server & Keys ---
    fun toggleApiServer() {
        val st = _apiServerStatus.value
        if (st.running) {
            localApiServer.stop()
        } else {
            localApiServer.start(st.port, st.localhostOnly, st.requireAuth)
        }
    }

    fun setApiServerPort(port: Int) {
        val st = _apiServerStatus.value
        val validPort = port.coerceIn(1024, 65535)
        localApiServer.start(validPort, st.localhostOnly, st.requireAuth)
    }

    fun updateApiServerOptions(requireAuth: Boolean, localhostOnly: Boolean) {
        localApiServer.updateOptions(requireAuth, localhostOnly)
    }

    fun createApiKey(label: String, scope: ApiKeyScope) {
        viewModelScope.launch {
            repository.createApiKey(label, scope)
                .onSuccess { (entry, rawKey) ->
                    _freshlyCreatedApiKey.value = entry.label to rawKey
                    _toastMessage.value = "API key \"${entry.label}\" created"
                }
                .onFailure { _toastMessage.value = "Failed to create key: ${it.localizedMessage}" }
        }
    }

    fun toggleApiKey(key: ApiKeyEntry) {
        viewModelScope.launch {
            repository.setApiKeyEnabled(key.id, !key.enabled)
        }
    }

    fun deleteApiKey(key: ApiKeyEntry) {
        viewModelScope.launch {
            repository.deleteApiKey(key.id)
                .onSuccess { _toastMessage.value = "Revoked \"${key.label}\"" }
        }
    }

    fun clearApiLogs() {
        viewModelScope.launch {
            repository.clearApiLogs(apiLogsState.value)
                .onSuccess { _toastMessage.value = "API logs cleared" }
        }
    }

    fun runApiPlayground(method: String, path: String, body: String) {
        viewModelScope.launch {
            _playgroundLoading.value = true
            _playgroundResponse.value = null
            try {
                val (status, respBody) = localApiServer.runPlaygroundRequest(method, path, body)
                _playgroundResponse.value = status to respBody
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _playgroundResponse.value = 500 to (e.localizedMessage ?: "Request failed")
            } finally {
                _playgroundLoading.value = false
            }
        }
    }

    fun getOpenApiSpec(): String = localApiServer.buildOpenApiSpec(_apiServerStatus.value.lanUrl)
}
