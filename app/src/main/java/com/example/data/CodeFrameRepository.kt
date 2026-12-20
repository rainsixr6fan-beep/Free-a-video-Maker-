package com.example.data

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class CodeFrameRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("Sign in with Google before accessing cloud projects.")
        }
        return uid
    }

    private fun projectsCol(uid: String) =
        db.collection("users").document(uid).collection("projects")

    private fun scenesCol(uid: String, projectId: String) =
        projectsCol(uid).document(projectId).collection("scenes")

    private fun apiKeysCol(uid: String) =
        db.collection("users").document(uid).collection("apiKeys")

    private fun apiLogsCol(uid: String) =
        db.collection("users").document(uid).collection("apiLogs")

    fun observeProjects(): Flow<List<VideoProject>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/projects"
        emitAll(
            projectsCol(uid)
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        VideoProject::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeScenes(projectId: String): Flow<List<VideoScene>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/projects/$projectId/scenes"
        emitAll(
            scenesCol(uid, projectId)
                .orderBy("orderIndex", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        VideoScene::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeApiKeys(): Flow<List<ApiKeyEntry>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/apiKeys"
        emitAll(
            apiKeysCol(uid)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ApiKeyEntry::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeApiLogs(): Flow<List<ApiRequestLog>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/apiLogs"
        emitAll(
            apiLogsCol(uid)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(100)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ApiRequestLog::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createProject(project: VideoProject): Result<VideoProject> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects"
        return try {
            val uid = requireUserId()
            val docRef = projectsCol(uid).document()
            docPath = docRef.path
            val safeTitle = project.title.trim().ifBlank { "Untitled Video" }.take(120)
            val safePrompt = project.prompt.take(4000)
            val safeCode = project.engineCode.take(200000).ifBlank { "/* empty */" }
            val safeWidth = project.width.coerceIn(128L, 7680L)
            val safeHeight = project.height.coerceIn(128L, 4320L)
            val safeFps = project.fps.coerceIn(1L, 120L)
            val safeDuration = project.durationSec.coerceIn(0.5, 3600.0)
            val payload = mapOf(
                "userId" to uid,
                "title" to safeTitle,
                "prompt" to safePrompt,
                "style" to VideoStyle.fromRaw(project.style).name,
                "aspectRatio" to AspectRatioPreset.fromRaw(project.aspectRatio).name,
                "width" to safeWidth,
                "height" to safeHeight,
                "fps" to safeFps,
                "durationSec" to safeDuration,
                "engineCode" to safeCode,
                "accentHex" to project.accentHex.take(16).ifBlank { "#00F0B5" },
                "bgHex" to project.bgHex.take(16).ifBlank { "#0B0D12" },
                "sceneCount" to project.sceneCount.coerceIn(1L, 500L),
                "version" to project.version.coerceIn(1L, 100000L),
                "starred" to project.starred,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(
                project.copy(
                    id = docRef.id,
                    userId = uid,
                    title = safeTitle,
                    prompt = safePrompt,
                    width = safeWidth,
                    height = safeHeight,
                    fps = safeFps,
                    durationSec = safeDuration,
                    engineCode = safeCode
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateProject(
        projectId: String,
        title: String? = null,
        prompt: String? = null,
        style: String? = null,
        aspectRatio: String? = null,
        width: Long? = null,
        height: Long? = null,
        fps: Long? = null,
        durationSec: Double? = null,
        engineCode: String? = null,
        accentHex: String? = null,
        bgHex: String? = null,
        sceneCount: Long? = null,
        version: Long? = null,
        starred: Boolean? = null
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            require(projectId.isNotBlank()) { "Project ID cannot be blank." }
            val docRef = projectsCol(uid).document(projectId)
            docPath = docRef.path
            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            title?.let { updates["title"] = it.trim().ifBlank { "Untitled Video" }.take(120) }
            prompt?.let { updates["prompt"] = it.take(4000) }
            style?.let { updates["style"] = VideoStyle.fromRaw(it).name }
            aspectRatio?.let { updates["aspectRatio"] = AspectRatioPreset.fromRaw(it).name }
            width?.let { updates["width"] = it.coerceIn(128L, 7680L) }
            height?.let { updates["height"] = it.coerceIn(128L, 4320L) }
            fps?.let { updates["fps"] = it.coerceIn(1L, 120L) }
            durationSec?.let { updates["durationSec"] = it.coerceIn(0.5, 3600.0) }
            engineCode?.let { updates["engineCode"] = it.take(200000).ifBlank { "/* empty */" } }
            accentHex?.let { updates["accentHex"] = it.take(16).ifBlank { "#00F0B5" } }
            bgHex?.let { updates["bgHex"] = it.take(16).ifBlank { "#0B0D12" } }
            sceneCount?.let { updates["sceneCount"] = it.coerceIn(1L, 500L) }
            version?.let { updates["version"] = it.coerceIn(1L, 100000L) }
            starred?.let { updates["starred"] = it }
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteProject(projectId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            require(projectId.isNotBlank()) { "Project ID cannot be blank." }
            // Delete child scenes first for clean storage hygiene
            val scenesSnapshot = scenesCol(uid, projectId).get().await()
            for (sceneDoc in scenesSnapshot.documents) {
                sceneDoc.reference.delete().await()
            }
            val docRef = projectsCol(uid).document(projectId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun getProjectOnce(projectId: String): Result<VideoProject?> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            val docRef = projectsCol(uid).document(projectId)
            docPath = docRef.path
            val snap = docRef.get().await()
            val item = snap.toObject(
                VideoProject::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            Result.success(item)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docPath)
            Result.failure(e)
        }
    }

    suspend fun listProjectsOnce(): Result<List<VideoProject>> {
        var colPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects"
        return try {
            val uid = requireUserId()
            colPath = "users/$uid/projects"
            val snap = projectsCol(uid)
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .get()
                .await()
            Result.success(
                snap.toObjects(
                    VideoProject::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, colPath)
            Result.failure(e)
        }
    }

    suspend fun addScene(projectId: String, scene: VideoScene): Result<VideoScene> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId/scenes"
        return try {
            val uid = requireUserId()
            require(projectId.isNotBlank()) { "Project ID cannot be blank." }
            val docRef = scenesCol(uid, projectId).document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "projectId" to projectId,
                "orderIndex" to scene.orderIndex.coerceIn(0L, 1000L),
                "title" to scene.title.trim().ifBlank { "Scene" }.take(120),
                "prompt" to scene.prompt.take(2000),
                "durationSec" to scene.durationSec.coerceIn(0.5, 600.0),
                "transition" to SceneTransition.fromRaw(scene.transition).name,
                "code" to scene.code.take(100000).ifBlank { "ctx.clearRect(0, 0, w, h);" },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(scene.copy(id = docRef.id, userId = uid, projectId = projectId))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateScene(
        projectId: String,
        sceneId: String,
        title: String? = null,
        prompt: String? = null,
        durationSec: Double? = null,
        transition: String? = null,
        code: String? = null,
        orderIndex: Long? = null
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId/scenes/$sceneId"
        return try {
            val uid = requireUserId()
            val docRef = scenesCol(uid, projectId).document(sceneId)
            docPath = docRef.path
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            title?.let { updates["title"] = it.trim().ifBlank { "Scene" }.take(120) }
            prompt?.let { updates["prompt"] = it.take(2000) }
            durationSec?.let { updates["durationSec"] = it.coerceIn(0.5, 600.0) }
            transition?.let { updates["transition"] = SceneTransition.fromRaw(it).name }
            code?.let { updates["code"] = it.take(100000).ifBlank { "ctx.clearRect(0, 0, w, h);" } }
            orderIndex?.let { updates["orderIndex"] = it.coerceIn(0L, 1000L) }
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteScene(projectId: String, sceneId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId/scenes/$sceneId"
        return try {
            val uid = requireUserId()
            val docRef = scenesCol(uid, projectId).document(sceneId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun createApiKey(label: String, scope: ApiKeyScope): Result<Pair<ApiKeyEntry, String>> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/apiKeys"
        return try {
            val uid = requireUserId()
            val rawKey = CryptoUtils.generateApiKey()
            val prefix = CryptoUtils.keyPrefix(rawKey)
            val hash = CryptoUtils.sha256Hex(rawKey)
            val docRef = apiKeysCol(uid).document()
            docPath = docRef.path
            val safeLabel = label.trim().ifBlank { "Studio Key" }.take(80)
            val payload = mapOf(
                "userId" to uid,
                "label" to safeLabel,
                "keyPrefix" to prefix,
                "keyHash" to hash,
                "scope" to scope.name,
                "enabled" to true,
                "requestCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            val entry = ApiKeyEntry(
                id = docRef.id,
                userId = uid,
                label = safeLabel,
                keyPrefix = prefix,
                keyHash = hash,
                scope = scope.name,
                enabled = true,
                requestCount = 0L
            )
            Result.success(entry to rawKey)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun setApiKeyEnabled(keyId: String, enabled: Boolean): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/apiKeys/$keyId"
        return try {
            val uid = requireUserId()
            val docRef = apiKeysCol(uid).document(keyId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "enabled" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun incrementApiKeyUsage(keyId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/apiKeys/$keyId"
        return try {
            val uid = requireUserId()
            val docRef = apiKeysCol(uid).document(keyId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "requestCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteApiKey(keyId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/apiKeys/$keyId"
        return try {
            val uid = requireUserId()
            val docRef = apiKeysCol(uid).document(keyId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordApiLog(
        method: String,
        endpoint: String,
        statusCode: Int,
        latencyMs: Long,
        summary: String
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/apiLogs"
        return try {
            val uid = requireUserId()
            val docRef = apiLogsCol(uid).document()
            docPath = docRef.path
            val safeMethod = when (method.uppercase()) {
                "GET", "POST", "DELETE", "OPTIONS" -> method.uppercase()
                else -> "GET"
            }
            val payload = mapOf(
                "userId" to uid,
                "method" to safeMethod,
                "endpoint" to endpoint.take(200).ifBlank { "/" },
                "statusCode" to statusCode.coerceIn(100, 599).toLong(),
                "latencyMs" to latencyMs.coerceIn(0L, 120000L),
                "summary" to summary.take(240),
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun clearApiLogs(logs: List<ApiRequestLog>): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Unauthenticated"))
        return try {
            for (log in logs) {
                if (log.id.isNotBlank()) {
                    apiLogsCol(uid).document(log.id).delete().await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$uid/apiLogs")
            Result.failure(e)
        }
    }
}
