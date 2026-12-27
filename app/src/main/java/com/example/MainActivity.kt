package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.LocalNotificationHelper
import com.example.data.PendingRegistration
import com.example.data.SupportRepository
import com.example.data.UiState
import com.example.data.attemptAutoSignIn
import com.example.data.performSignOut
import com.example.ui.MainViewModel
import com.example.ui.components.BrandLogo
import com.example.ui.screens.AdminManagementScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BlogScreen
import com.example.ui.screens.BrandSplashScreen
import com.example.ui.screens.BroadcastScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.ProfileAndSecurityScreen
import com.example.ui.theme.CenterSupportTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.delay

enum class AppTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    CHAT("chat", "Chat", Icons.Filled.Forum, Icons.Outlined.Forum),
    BROADCAST("broadcast", "Broadcast", Icons.Filled.Campaign, Icons.Outlined.Campaign),
    BLOG("blog", "Blog", Icons.Filled.Article, Icons.Outlined.Article),
    ALERTS("alerts", "Alerts", Icons.Filled.Notifications, Icons.Outlined.Notifications),
    PROFILE("profile", "Account", Icons.Filled.Person, Icons.Outlined.Person)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        LocalNotificationHelper.ensureChannel(this)
        setContent {
            CenterSupportTheme {
                CenterSupportRoot()
            }
        }
    }
}

@Composable
private fun CenterSupportRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var showSplash by remember { mutableStateOf(true) }
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var pendingReg by remember { mutableStateOf<PendingRegistration?>(null) }
    var openAdminAfterAuth by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            scope = scope,
            onAuthSuccess = { currentUser = Firebase.auth.currentUser },
            onUnauthenticated = {}
        )
        delay(1300L)
        showSplash = false
    }

    Crossfade(targetState = Triple(showSplash, currentUser?.uid, currentUser?.email), label = "rootTransition") { (splash, uid, email) ->
        when {
            splash -> BrandSplashScreen()
            uid.isNullOrBlank() -> AuthScreen(
                onPrepareRegistration = { pendingReg = it },
                onRequestAdminConsoleAfterAuth = { openAdminAfterAuth = it },
                onAuthSuccess = { currentUser = Firebase.auth.currentUser }
            )
            else -> key(uid) {
                val repo = remember(context) { SupportRepository(context) }
                val regSnapshot = remember(uid) { pendingReg }
                val adminOpenSnapshot = remember(uid) { openAdminAfterAuth }
                val vm: MainViewModel = viewModel(
                    key = uid,
                    factory = viewModelFactory {
                        initializer {
                            MainViewModel(
                                repository = repo,
                                currentUserId = uid,
                                pendingRegistration = regSnapshot,
                                openAdminInitially = adminOpenSnapshot
                            )
                        }
                    }
                )
                CenterSupportShell(
                    viewModel = vm,
                    userEmail = email.orEmpty(),
                    onSignOut = {
                        pendingReg = null
                        openAdminAfterAuth = false
                        performSignOut(credentialManager, scope) {
                            currentUser = null
                        }
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CenterSupportShell(
    viewModel: MainViewModel,
    userEmail: String,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val myAdminGrant by viewModel.myAdminGrant.collectAsStateWithLifecycle()
    val adminMode by viewModel.adminModeActive.collectAsStateWithLifecycle()
    val profileState by viewModel.myProfile.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val messagesState by viewModel.groupMessages.collectAsStateWithLifecycle()
    val broadcastsState by viewModel.broadcasts.collectAsStateWithLifecycle()
    val repliesState by viewModel.broadcastReplies.collectAsStateWithLifecycle()
    val blogsState by viewModel.blogPosts.collectAsStateWithLifecycle()
    val servicesState by viewModel.services.collectAsStateWithLifecycle()
    val supportAdminsState by viewModel.supportAdmins.collectAsStateWithLifecycle()
    val notificationsState by viewModel.notifications.collectAsStateWithLifecycle()
    val usersState by viewModel.allUsers.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(AppTab.CHAT) }

    val displayName = (profileState as? UiState.Success)?.data?.displayName?.takeIf { it.isNotBlank() }
        ?: userEmail.substringBefore("@").ifBlank { "Member" }
    val notificationCount = (notificationsState as? UiState.Success)?.data?.size ?: 0

    LaunchedEffect(viewModel) {
        viewModel.toastMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.newNotificationAlert.collect { alert ->
            LocalNotificationHelper.showNotification(
                context = context,
                id = alert.id.hashCode(),
                title = alert.title,
                body = alert.body
            )
            snackbarHostState.showSnackbar("${alert.title}: ${alert.body}")
        }
    }

    if (adminMode && isAdmin) {
        BackHandler { viewModel.setAdminMode(false) }
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { innerPadding ->
            Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                AdminManagementScreen(
                    adminName = displayName,
                    myAdminGrant = myAdminGrant,
                    settings = settings,
                    usersState = usersState,
                    broadcastsState = broadcastsState,
                    blogsState = blogsState,
                    servicesState = servicesState,
                    supportAdminsState = supportAdminsState,
                    onCreateBroadcast = { t, b, c, p -> viewModel.createBroadcast(displayName, t, b, c, p) },
                    onAddService = { n, d, c, s -> viewModel.addService(n, d, c, s) },
                    onDeleteService = { viewModel.deleteService(it) },
                    onCreateBlog = { t, s, c, cat, cov, feat, mins ->
                        viewModel.createBlog(displayName, t, s, c, cat, cov, feat, mins)
                    },
                    onUpdateSupportAdmin = { slot, n, t, d, st, bio ->
                        viewModel.updateSupportAdmin(slot, n, t, d, st, bio)
                    },
                    onToggleUserPasswordChange = { uid, allowed -> viewModel.toggleUserPasswordChange(uid, allowed) },
                    onToggleUserStatus = { uid, st -> viewModel.toggleUserStatus(uid, st) },
                    onToggleUserAdminRole = { uid, name, makeAdmin -> viewModel.grantOrRevokeAdmin(uid, name, makeAdmin) },
                    onUpdateMyAdminCredentials = { name, user, pass -> viewModel.updateAdminCredentials(name, user, pass) },
                    onSendNotification = { target, t, b, type -> viewModel.sendCustomNotification(target, t, b, type) },
                    onUpdateGlobalSettings = { gn, gd, ap, ab, ac, n ->
                        viewModel.updateGlobalSettings(gn, gd, ap, ab, ac, n)
                    },
                    onBackToUserApp = { viewModel.setAdminMode(false) }
                )
            }
        }
        return
    }

    if (currentTab != AppTab.CHAT) {
        BackHandler { currentTab = AppTab.CHAT }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            BrandLogo(size = 34.dp)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Center Support Chat",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = currentTab.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    },
                    actions = {
                        if (isAdmin) {
                            IconButton(
                                onClick = { viewModel.setAdminMode(true) },
                                modifier = Modifier.testTag("top_admin_console_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AdminPanelSettings,
                                    contentDescription = "Open Admin Management",
                                    tint = MaterialTheme.colorScheme.tertiary
                                )
                            }
                        }
                        IconButton(
                            onClick = { currentTab = AppTab.ALERTS },
                            modifier = Modifier.testTag("top_notifications_button")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (notificationCount > 0) {
                                        Badge { Text(notificationCount.coerceAtMost(99).toString()) }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Notifications,
                                    contentDescription = "Notifications"
                                )
                            }
                        }
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    if (tab == AppTab.ALERTS && notificationCount > 0) {
                                        BadgedBox(badge = { Badge { Text(notificationCount.coerceAtMost(99).toString()) } }) {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label
                                            )
                                        }
                                    } else {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    }
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("nav_${tab.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                if (useRail) {
                    NavigationRail {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("rail_${tab.route}")
                            )
                        }
                    }
                }

                when (currentTab) {
                    AppTab.CHAT -> ChatScreen(
                        currentUserId = viewModel.currentUserId,
                        currentUserName = displayName,
                        isAdmin = isAdmin,
                        settings = settings,
                        messagesState = messagesState,
                        broadcastsState = broadcastsState,
                        supportAdminsState = supportAdminsState,
                        onSendMessage = { text, att -> viewModel.sendGroupMessage(displayName, text, att) },
                        onDeleteMessage = { viewModel.deleteGroupMessage(it) },
                        onOpenBroadcastTab = { currentTab = AppTab.BROADCAST },
                        onShowMessage = { viewModel.showMessage(it) }
                    )

                    AppTab.BROADCAST -> BroadcastScreen(
                        currentUserId = viewModel.currentUserId,
                        isAdmin = isAdmin,
                        settings = settings,
                        broadcastsState = broadcastsState,
                        repliesState = repliesState,
                        onSendReply = { bcId, text, att -> viewModel.sendBroadcastReply(bcId, displayName, text, att) },
                        onDeleteBroadcast = { viewModel.deleteBroadcast(it) },
                        onShowMessage = { viewModel.showMessage(it) }
                    )

                    AppTab.BLOG -> BlogScreen(
                        isAdmin = isAdmin,
                        blogState = blogsState,
                        servicesState = servicesState,
                        onDeleteBlog = { viewModel.deleteBlog(it) }
                    )

                    AppTab.ALERTS -> NotificationsScreen(
                        notificationsState = notificationsState,
                        onShowMessage = { viewModel.showMessage(it) }
                    )

                    AppTab.PROFILE -> ProfileAndSecurityScreen(
                        email = userEmail,
                        profileState = profileState,
                        isAdmin = isAdmin,
                        settings = settings,
                        onUpdateDisplayName = { viewModel.updateMyName(it) },
                        onUpdatePasscode = { viewModel.updateMyPasscode(it) },
                        onEnterAdminManagement = { viewModel.setAdminMode(true) },
                        onSignOut = onSignOut
                    )
                }
            }
        }
    }
}
