package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ApiKeyEntry
import com.example.data.ApiKeyScope
import com.example.data.ApiRequestLog
import com.example.engine.ApiServerStatus
import com.example.engine.VideoExporter
import com.example.ui.DataUiState
import com.example.ui.components.CodeSnippetCard
import com.example.ui.components.StatusDot
import com.example.ui.components.StudioBadge
import com.example.ui.components.copyToClipboard
import com.example.ui.theme.JetBrainsMonoFamily

@Composable
fun ApiScreen(
    serverStatus: ApiServerStatus,
    apiKeysState: DataUiState<List<ApiKeyEntry>>,
    apiLogs: List<ApiRequestLog>,
    freshApiKey: Pair<String, String>?,
    playgroundResponse: Pair<Int, String>?,
    playgroundLoading: Boolean,
    openApiSpec: String,
    onToggleServer: () -> Unit,
    onUpdateOptions: (Boolean, Boolean) -> Unit,
    onCreateApiKey: (String, ApiKeyScope) -> Unit,
    onClearFreshKey: () -> Unit,
    onToggleApiKey: (ApiKeyEntry) -> Unit,
    onDeleteApiKey: (ApiKeyEntry) -> Unit,
    onRunPlayground: (String, String, String) -> Unit,
    onClearLogs: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var showCreateKeyDialog by remember { mutableStateOf(false) }

    val subTabs = listOf("Endpoints", "Keys", "Test", "Logs")

    Column(
        modifier = modifier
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.api_title),
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Built-in HTTP/1.1 Server • OpenAPI 3.1 • Unlimited Calls",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StudioBadge(
                    text = if (serverStatus.running) "LIVE :${serverStatus.port}" else "STOPPED",
                    color = if (serverStatus.running) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                )
            }

            // Live Server Control Card
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(
                    1.dp,
                    if (serverStatus.running) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                    else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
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
                            StatusDot(
                                active = serverStatus.running,
                                activeColor = MaterialTheme.colorScheme.primary,
                                inactiveColor = MaterialTheme.colorScheme.error
                            )
                            Text(
                                text = serverStatus.lanUrl,
                                fontFamily = JetBrainsMonoFamily,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Row {
                            IconButton(onClick = { copyToClipboard(context, "API Base URL", serverStatus.lanUrl) }) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = stringResource(R.string.cd_copy),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = onToggleServer,
                                modifier = Modifier.testTag("api_server_toggle_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PowerSettingsNew,
                                    contentDescription = "Toggle API server",
                                    tint = if (serverStatus.running) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Require Bearer API Key", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "Validate SHA-256 hashed keys on API calls",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = serverStatus.requireAuth,
                            onCheckedChange = { onUpdateOptions(it, serverStatus.localhostOnly) }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Localhost Only (127.0.0.1)", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "Turn off to allow devices on your Wi-Fi",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = serverStatus.localhostOnly,
                            onCheckedChange = { onUpdateOptions(serverStatus.requireAuth, it) }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StudioBadge(
                            text = "${serverStatus.servedRequests} SERVED",
                            color = MaterialTheme.colorScheme.tertiary
                        )
                        StudioBadge(
                            text = "RATE LIMIT: NONE",
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                subTabs.forEachIndexed { idx, label ->
                    SegmentedButton(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = subTabs.size),
                        modifier = Modifier.testTag("api_tab_${label.lowercase()}")
                    ) {
                        Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                }
            }

            when (selectedTab) {
                0 -> ApiEndpointsTab(
                    baseUrl = serverStatus.lanUrl,
                    openApiSpec = openApiSpec,
                    onShareOpenApi = {
                        VideoExporter.shareTextAsFile(
                            context,
                            "codeframe-openapi.json",
                            openApiSpec,
                            "application/json",
                            "Share OpenAPI 3.1 Spec"
                        )
                    }
                )
                1 -> ApiKeysTab(
                    apiKeysState = apiKeysState,
                    onOpenCreateDialog = { showCreateKeyDialog = true },
                    onToggleKey = onToggleApiKey,
                    onDeleteKey = onDeleteApiKey
                )
                2 -> ApiPlaygroundTab(
                    baseUrl = serverStatus.lanUrl,
                    loading = playgroundLoading,
                    response = playgroundResponse,
                    onRun = onRunPlayground
                )
                3 -> ApiLogsTab(
                    logs = apiLogs,
                    onClearLogs = onClearLogs
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showCreateKeyDialog) {
        var label by remember { mutableStateOf("") }
        var scope by remember { mutableStateOf(ApiKeyScope.FULL_ACCESS) }
        AlertDialog(
            onDismissRequest = { showCreateKeyDialog = false },
            title = { Text("Create Unlimited API Key") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = label,
                        onValueChange = { label = it },
                        label = { Text("Key Label") },
                        placeholder = { Text("e.g. n8n Video Pipeline") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Scope", style = MaterialTheme.typography.labelSmall)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ApiKeyScope.entries.forEach { s ->
                            FilterChip(
                                selected = scope == s,
                                onClick = { scope = s },
                                label = { Text(s.label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onCreateApiKey(label.ifBlank { "Studio Key" }, scope)
                    showCreateKeyDialog = false
                }) { Text("Create Key") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateKeyDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (freshApiKey != null) {
        AlertDialog(
            onDismissRequest = onClearFreshKey,
            title = { Text("Save Your API Key") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Only a SHA-256 hash is stored in Firestore. Copy your secret key for \"${freshApiKey.first}\" now:",
                        style = MaterialTheme.typography.bodySmall
                    )
                    CodeSnippetCard(
                        title = "Bearer Secret",
                        badge = "ONCE",
                        badgeColor = MaterialTheme.colorScheme.tertiary,
                        code = freshApiKey.second
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    copyToClipboard(context, "API Key", freshApiKey.second)
                    onClearFreshKey()
                }) { Text("Copy & Close") }
            }
        )
    }
}

@Composable
private fun ApiEndpointsTab(
    baseUrl: String,
    openApiSpec: String,
    onShareOpenApi: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CodeSnippetCard(
            title = "/api/v1/generate (AI Codes Video)",
            badge = "POST",
            badgeColor = MaterialTheme.colorScheme.primary,
            code = """
curl -X POST $baseUrl/api/v1/generate \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer YOUR_KEY" \
  -d '{
    "prompt": "Neon cyberpunk launch intro",
    "style": "NEON_CYBER",
    "width": 1920,
    "height": 1080,
    "fps": 60,
    "duration": 15
  }'
            """.trimIndent()
        )
        CodeSnippetCard(
            title = "/api/v1/iterate (Refine Code)",
            badge = "POST",
            badgeColor = MaterialTheme.colorScheme.secondary,
            code = """
curl -X POST $baseUrl/api/v1/iterate \
  -H "Content-Type: application/json" \
  -d '{
    "projectId": "YOUR_PROJECT_ID",
    "instruction": "Add faster glitch transitions & gold glow"
  }'
            """.trimIndent()
        )
        CodeSnippetCard(
            title = "/api/v1/projects/{id}/player",
            badge = "GET",
            badgeColor = MaterialTheme.colorScheme.tertiary,
            code = "curl $baseUrl/api/v1/projects/YOUR_ID/player > video.html"
        )
        CodeSnippetCard(
            title = "JavaScript SDK Fetch",
            badge = "JS",
            badgeColor = MaterialTheme.colorScheme.primary,
            code = """
const res = await fetch("$baseUrl/api/v1/generate", {
  method: "POST",
  headers: { "Content-Type": "application/json" },
  body: JSON.stringify({ prompt: "3D tunnel warp", fps: 60 })
});
const { playerUrl, codeUrl, engineCode } = await res.json();
            """.trimIndent()
        )
        OutlinedButton(
            onClick = onShareOpenApi,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.Rounded.Share, null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Export OpenAPI 3.1 JSON Spec (${openApiSpec.length}B)")
        }
    }
}

@Composable
private fun ApiKeysTab(
    apiKeysState: DataUiState<List<ApiKeyEntry>>,
    onOpenCreateDialog: () -> Unit,
    onToggleKey: (ApiKeyEntry) -> Unit,
    onDeleteKey: (ApiKeyEntry) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(
            onClick = onOpenCreateDialog,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("create_api_key_button"),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.api_create_key), fontWeight = FontWeight.Bold)
        }

        when (apiKeysState) {
            DataUiState.Loading -> CircularProgressIndicator()
            is DataUiState.Error -> Text(apiKeysState.message, color = MaterialTheme.colorScheme.error)
            is DataUiState.Success -> {
                if (apiKeysState.data.isEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.Key, null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(30.dp))
                            Text("No API keys yet", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Create unlimited keys to authenticate external automation scripts.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    apiKeysState.data.forEach { key ->
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(key.label, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "${key.keyPrefix}••••••  •  ${key.requestCount} calls",
                                        fontFamily = JetBrainsMonoFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    StudioBadge(
                                        text = key.scopeEnum().label,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                                Switch(checked = key.enabled, onCheckedChange = { onToggleKey(key) })
                                IconButton(onClick = { onDeleteKey(key) }) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = stringResource(R.string.cd_delete),
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ApiPlaygroundTab(
    baseUrl: String,
    loading: Boolean,
    response: Pair<Int, String>?,
    onRun: (String, String, String) -> Unit
) {
    var method by remember { mutableStateOf("GET") }
    var path by remember { mutableStateOf("/api/v1/status") }
    var body by remember { mutableStateOf("{\n  \"prompt\": \"Glowing cyan particle tunnel\",\n  \"style\": \"PARTICLE_FX\",\n  \"fps\": 60,\n  \"duration\": 8\n}") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                Triple("Status", "GET", "/api/v1/status"),
                Triple("Projects", "GET", "/api/v1/projects"),
                Triple("OpenAPI", "GET", "/api/v1/openapi.json"),
                Triple("Generate", "POST", "/api/v1/generate")
            ).forEach { (label, m, p) ->
                FilterChip(
                    selected = path == p && method == m,
                    onClick = { method = m; path = p },
                    label = { Text("$m $label", style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        OutlinedTextField(
            value = "$method $path",
            onValueChange = {},
            readOnly = true,
            label = { Text("Request ($baseUrl)") },
            modifier = Modifier.fillMaxWidth()
        )

        AnimatedVisibility(visible = method == "POST") {
            OutlinedTextField(
                value = body,
                onValueChange = { body = it },
                label = { Text("JSON Body") },
                minLines = 4,
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                modifier = Modifier.fillMaxWidth()
            )
        }

        Button(
            onClick = { onRun(method, path, if (method == "POST") body else "") },
            enabled = !loading,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("run_api_playground_button"),
            shape = RoundedCornerShape(12.dp)
        ) {
            if (loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
            else Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(if (loading) "Executing…" else "Send Live Request", fontWeight = FontWeight.Bold)
        }

        if (response != null) {
            val statusColor = if (response.first in 200..299) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            CodeSnippetCard(
                title = "Response",
                badge = "HTTP ${response.first}",
                badgeColor = statusColor,
                code = response.second
            )
        }
    }
}

@Composable
private fun ApiLogsTab(
    logs: List<ApiRequestLog>,
    onClearLogs: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Recent Requests (${logs.size})",
                style = MaterialTheme.typography.titleSmall
            )
            if (logs.isNotEmpty()) {
                TextButton(onClick = onClearLogs) { Text("Clear") }
            }
        }
        if (logs.isEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Text(
                    text = "No API requests logged yet. Test an endpoint in the Test tab or call the live server via cURL.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                )
            }
        } else {
            logs.forEach { log ->
                val ok = log.statusCode in 200..299
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StudioBadge(
                            text = "${log.statusCode}",
                            color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${log.method} ${log.endpoint}",
                                fontFamily = JetBrainsMonoFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${log.summary} • ${log.latencyMs}ms",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
