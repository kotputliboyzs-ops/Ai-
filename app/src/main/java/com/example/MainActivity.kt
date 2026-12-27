package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.configureAppCheck
import com.example.data.model.ThemeMode
import com.example.data.model.safeEnum
import com.example.data.repository.AuraFirestoreRepository
import com.example.ui.components.AuraBackground
import com.example.ui.components.SensitiveActionDialog
import com.example.ui.screens.AuraAssistantScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ControlsHubScreen
import com.example.ui.screens.LifePlannerScreen
import com.example.ui.screens.MemorySettingsScreen
import com.example.ui.screens.signOutUser
import com.example.ui.theme.AuraTheme
import com.example.viewmodel.AuraViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

private data class NavDestination(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val NAV_DESTINATIONS = listOf(
    NavDestination("Aura", Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_aura"),
    NavDestination("Life", Icons.Rounded.CalendarMonth, Icons.Outlined.CalendarMonth, "nav_life"),
    NavDestination("Controls", Icons.Rounded.Tune, Icons.Outlined.Tune, "nav_controls"),
    NavDestination("Memory", Icons.Rounded.Psychology, Icons.Outlined.Psychology, "nav_memory")
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Must run before Compose UI, ViewModels, or any Firebase call.
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            AppContent()
        }
    }
}

@Composable
fun AppContent() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    if (currentUser == null) {
        AuraTheme(themeMode = ThemeMode.DARK) {
            AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
        }
    } else {
        val uid = currentUser!!.uid
        val displayName = currentUser?.displayName ?: "Friend"
        val email = currentUser?.email
        key(uid) {
            AuraAuthenticatedShell(
                uid = uid,
                displayName = displayName,
                userEmail = email,
                onSignedOut = { currentUser = null }
            )
        }
    }
}

@Composable
private fun AuraAuthenticatedShell(
    uid: String,
    displayName: String,
    userEmail: String?,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val viewModel: AuraViewModel = viewModel(
        key = uid,
        factory = viewModelFactory {
            initializer {
                val repo = AuraFirestoreRepository(context.applicationContext)
                AuraViewModel(
                    appContext = context.applicationContext,
                    displayNameFallback = displayName,
                    repo = repo
                )
            }
        }
    )

    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val themeOverride by viewModel.effectiveTheme.collectAsStateWithLifecycle()
    val themeMode = themeOverride ?: safeEnum(profile?.themeMode, ThemeMode.DARK)
    val banner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val pendingConfirmation by viewModel.pendingConfirmation.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedTab by remember { mutableIntStateOf(0) }

    LaunchedEffect(banner) {
        banner?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearBanner()
        }
    }

    AuraTheme(themeMode = themeMode) {
        AuraBackground {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 600.dp

                Scaffold(
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        if (!useRail) {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                                windowInsets = WindowInsets.navigationBars
                            ) {
                                NAV_DESTINATIONS.forEachIndexed { idx, dest ->
                                    NavigationBarItem(
                                        selected = selectedTab == idx,
                                        onClick = { selectedTab = idx },
                                        icon = {
                                            Icon(
                                                imageVector = if (selectedTab == idx) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = dest.label
                                            )
                                        },
                                        label = { Text(dest.label) },
                                        modifier = Modifier.testTag(dest.testTag)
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
                                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                                modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)
                            ) {
                                NAV_DESTINATIONS.forEachIndexed { idx, dest ->
                                    NavigationRailItem(
                                        selected = selectedTab == idx,
                                        onClick = { selectedTab = idx },
                                        icon = {
                                            Icon(
                                                imageVector = if (selectedTab == idx) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = dest.label
                                            )
                                        },
                                        label = { Text(dest.label) },
                                        modifier = Modifier.testTag(dest.testTag)
                                    )
                                }
                            }
                        }

                        Box(modifier = Modifier.weight(1f)) {
                            when (selectedTab) {
                                0 -> AuraAssistantScreen(viewModel)
                                1 -> LifePlannerScreen(viewModel)
                                2 -> ControlsHubScreen(viewModel)
                                3 -> MemorySettingsScreen(
                                    viewModel = viewModel,
                                    userEmail = userEmail,
                                    onSignOut = {
                                        viewModel.lockVault()
                                        signOutUser(credentialManager, scope, onSignedOut)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            pendingConfirmation?.let { action ->
                SensitiveActionDialog(
                    action = action,
                    onConfirm = { viewModel.confirmAndExecuteAction(action) },
                    onDismiss = { viewModel.dismissConfirmation() }
                )
            }
        }
    }
}
