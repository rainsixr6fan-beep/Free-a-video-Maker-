package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Api
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.Api
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.configureAppCheck
import com.example.data.CodeFrameRepository
import com.example.ui.AppDestination
import com.example.ui.AuthScreen
import com.example.ui.CodeFrameViewModel
import com.example.ui.DataUiState
import com.example.ui.screens.AccountScreen
import com.example.ui.screens.ApiScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.signOutUser
import com.example.ui.theme.CodeFrameTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI or Firebase calls.
        configureAppCheck(this, intent)

        // STEP 2: Enable edge-to-edge display and render CodeFrame studio UI.
        enableEdgeToEdge()
        setContent {
            CodeFrameTheme {
                CodeFrameRoot()
            }
        }
    }
}

@Composable
private fun CodeFrameRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        val uid = user.uid
        key(uid) {
            AuthenticatedStudioApp(
                uid = uid,
                user = user
            )
        }
    }
}

private data class NavItem(
    val destination: AppDestination,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

@Composable
private fun AuthenticatedStudioApp(
    uid: String,
    user: FirebaseUser
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val vm: CodeFrameViewModel = viewModel(
        key = uid,
        factory = viewModelFactory {
            initializer {
                CodeFrameViewModel(repository = CodeFrameRepository(context.applicationContext))
            }
        }
    )

    val destination by vm.activeDestination.collectAsStateWithLifecycle()
    val activeProject by vm.activeProject.collectAsStateWithLifecycle()
    val draftCode by vm.draftCode.collectAsStateWithLifecycle()
    val renderRevision by vm.renderRevision.collectAsStateWithLifecycle()
    val generationState by vm.generationState.collectAsStateWithLifecycle()
    val exportState by vm.exportState.collectAsStateWithLifecycle()
    val projectsState by vm.projectsState.collectAsStateWithLifecycle()
    val scenes by vm.scenesState.collectAsStateWithLifecycle()
    val apiKeysState by vm.apiKeysState.collectAsStateWithLifecycle()
    val apiLogs by vm.apiLogsState.collectAsStateWithLifecycle()
    val apiServerStatus by vm.apiServerStatus.collectAsStateWithLifecycle()
    val freshApiKey by vm.freshlyCreatedApiKey.collectAsStateWithLifecycle()
    val playgroundResp by vm.playgroundResponse.collectAsStateWithLifecycle()
    val playgroundLoading by vm.playgroundLoading.collectAsStateWithLifecycle()
    val toastMsg by vm.toastMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(toastMsg) {
        val msg = toastMsg
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            vm.clearToast()
        }
    }

    // Back from secondary tabs returns to Studio first
    BackHandler(enabled = destination != AppDestination.STUDIO) {
        vm.navigate(AppDestination.STUDIO)
    }

    val navItems = remember {
        listOf(
            NavItem(AppDestination.STUDIO, R.string.nav_studio, Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome),
            NavItem(AppDestination.LIBRARY, R.string.nav_library, Icons.Rounded.VideoLibrary, Icons.Outlined.VideoLibrary),
            NavItem(AppDestination.API, R.string.nav_api, Icons.Rounded.Api, Icons.Outlined.Api),
            NavItem(AppDestination.ACCOUNT, R.string.nav_settings, Icons.Rounded.Person, Icons.Outlined.PersonOutline)
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 680.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp
                    ) {
                        navItems.forEach { item ->
                            val selected = destination == item.destination
                            NavigationBarItem(
                                selected = selected,
                                onClick = { vm.navigate(item.destination) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes)
                                    )
                                },
                                label = { Text(stringResource(item.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        navItems.forEach { item ->
                            val selected = destination == item.destination
                            NavigationRailItem(
                                selected = selected,
                                onClick = { vm.navigate(item.destination) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes)
                                    )
                                },
                                label = { Text(stringResource(item.labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }

                when (destination) {
                    AppDestination.STUDIO -> StudioScreen(
                        project = activeProject,
                        scenes = scenes,
                        draftCode = draftCode,
                        renderRevision = renderRevision,
                        generationState = generationState,
                        exportState = exportState,
                        viewModel = vm,
                        modifier = Modifier.weight(1f)
                    )
                    AppDestination.LIBRARY -> LibraryScreen(
                        projectsState = projectsState,
                        onOpenProject = { vm.openProject(it) },
                        onNewProject = { vm.newBlankProject() },
                        onToggleStar = { vm.toggleProjectStar(it) },
                        onDuplicate = { vm.duplicateProject(it) },
                        onDelete = { vm.deleteProject(it) },
                        modifier = Modifier.weight(1f)
                    )
                    AppDestination.API -> ApiScreen(
                        serverStatus = apiServerStatus,
                        apiKeysState = apiKeysState,
                        apiLogs = apiLogs,
                        freshApiKey = freshApiKey,
                        playgroundResponse = playgroundResp,
                        playgroundLoading = playgroundLoading,
                        openApiSpec = vm.getOpenApiSpec(),
                        onToggleServer = { vm.toggleApiServer() },
                        onUpdateOptions = { reqAuth, localOnly -> vm.updateApiServerOptions(reqAuth, localOnly) },
                        onCreateApiKey = { label, scope -> vm.createApiKey(label, scope) },
                        onClearFreshKey = { vm.clearFreshApiKey() },
                        onToggleApiKey = { vm.toggleApiKey(it) },
                        onDeleteApiKey = { vm.deleteApiKey(it) },
                        onRunPlayground = { m, p, b -> vm.runApiPlayground(m, p, b) },
                        onClearLogs = { vm.clearApiLogs() },
                        modifier = Modifier.weight(1f)
                    )
                    AppDestination.ACCOUNT -> AccountScreen(
                        user = user,
                        projectsCount = (projectsState as? DataUiState.Success)?.data?.size ?: 0,
                        apiKeysCount = (apiKeysState as? DataUiState.Success)?.data?.size ?: 0,
                        apiServerStatus = apiServerStatus,
                        onSignOut = { signOutUser(credentialManager, scope) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
