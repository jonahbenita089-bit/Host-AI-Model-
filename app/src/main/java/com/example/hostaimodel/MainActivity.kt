package com.example.hostaimodel

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.hostaimodel.ui.components.AnimatedSplashOverlay
import com.example.hostaimodel.ui.components.BottomNavigationBar
import com.example.hostaimodel.ui.components.Screen
import com.example.hostaimodel.ui.components.WelcomeOnboardingDialog
import com.example.hostaimodel.ui.screens.*
import com.example.hostaimodel.ui.theme.HostAiModelTheme
import com.example.hostaimodel.viewmodel.HostAiViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        setContent {
            val initialDeepLinkPostId = remember { extractDeepLinkPostId(intent) }
            var currentUid by remember { mutableStateOf(Firebase.auth.currentUser?.uid) }
            var authInitialized by remember { mutableStateOf(false) }
            var showSplash by remember { mutableStateOf(true) }

            DisposableEffect(Unit) {
                val listener = FirebaseAuth.AuthStateListener { auth ->
                    currentUid = auth.currentUser?.uid
                    authInitialized = true
                }
                Firebase.auth.addAuthStateListener(listener)
                onDispose { Firebase.auth.removeAuthStateListener(listener) }
            }

            // Enforce min 1.5s splash display and max 3s timeout while auth resolves
            LaunchedEffect(Unit) {
                val startTime = System.currentTimeMillis()
                delay(1500)
                while (!authInitialized && System.currentTimeMillis() - startTime < 3000) {
                    delay(50)
                }
                showSplash = false
            }

            val prefs = remember { getSharedPreferences("hostaimodel_prefs", Context.MODE_PRIVATE) }
            var showWelcome by remember { mutableStateOf(!prefs.getBoolean("has_seen_welcome", false)) }

            key(currentUid) {
                val viewModel: HostAiViewModel = viewModel(key = currentUid ?: "signed_out")
                val userProfile by viewModel.userProfile.collectAsState()
                val statusMessage by viewModel.statusMessage.collectAsState()
                val snackbarHostState = remember { SnackbarHostState() }

                val darkTheme = when (userProfile?.darkThemeOverride) {
                    "dark" -> true
                    "light" -> false
                    else -> isSystemInDarkTheme()
                }

                LaunchedEffect(statusMessage) {
                    if (!statusMessage.isNullOrBlank()) {
                        snackbarHostState.showSnackbar(statusMessage!!)
                        viewModel.clearStatusMessage()
                    }
                }

                HostAiModelTheme(darkTheme = darkTheme) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        if (currentUid == null) {
                            AuthScreen(
                                onSignedIn = {
                                    currentUid = Firebase.auth.currentUser?.uid
                                }
                            )
                        } else {
                            MainAppNavigation(
                                viewModel = viewModel,
                                snackbarHostState = snackbarHostState,
                                initialDeepLinkPostId = initialDeepLinkPostId,
                                onReplayWelcome = { showWelcome = true },
                                onSignedOut = {
                                    currentUid = null
                                }
                            )

                            if (!showSplash && showWelcome) {
                                WelcomeOnboardingDialog(
                                    onDismiss = {
                                        prefs.edit().putBoolean("has_seen_welcome", true).apply()
                                        showWelcome = false
                                    }
                                )
                            }
                        }

                        AnimatedSplashOverlay(visible = showSplash)
                    }
                }
            }
        }
    }
}

@Composable
private fun MainAppNavigation(
    viewModel: HostAiViewModel,
    snackbarHostState: SnackbarHostState,
    initialDeepLinkPostId: String? = null,
    onReplayWelcome: () -> Unit,
    onSignedOut: () -> Unit
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    LaunchedEffect(initialDeepLinkPostId) {
        if (!initialDeepLinkPostId.isNullOrBlank()) {
            navController.navigate("feed?postId=${Uri.encode(initialDeepLinkPostId)}") {
                popUpTo(navController.graph.startDestinationId) { saveState = true }
                launchSingleTop = true
            }
        }
    }

    val isFeedRoute = currentRoute == Screen.Feed.route || currentRoute?.startsWith("feed?") == true

    val showBottomNav = currentRoute in listOf(
        Screen.Home.route,
        Screen.Project.route,
        Screen.Hosted.route,
        Screen.Feed.route,
        Screen.MyModels.route,
        Screen.Me.route
    ) || currentRoute?.startsWith("feed?") == true

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (showBottomNav) {
                BottomNavigationBar(
                    currentRoute = currentRoute ?: Screen.Home.route,
                    isImmersiveFeed = isFeedRoute,
                    onNavigate = { route ->
                        navController.navigate(route) {
                            popUpTo(navController.graph.startDestinationId) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = if (isFeedRoute) {
                Modifier.fillMaxSize()
            } else {
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            }
        ) {
            NavHost(
                navController = navController,
                startDestination = Screen.Home.route
            ) {
                composable(Screen.Home.route) {
                    val profile by viewModel.userProfile.collectAsState()
                    val models by viewModel.models.collectAsState()
                    val projects by viewModel.projects.collectAsState()
                    val hostedApps by viewModel.hostedApps.collectAsState()
                    val isBusy by viewModel.isLoading.collectAsState()
                    var provisionedAccess by remember { mutableStateOf<com.example.hostaimodel.data.PublishResult?>(null) }

                    HomeScreen(
                        userProfile = profile,
                        models = models,
                        projects = projects,
                        hostedApps = hostedApps,
                        onNavigateGetModel = { navController.navigate("get_model") },
                        onNavigateHostModel = { navController.navigate("host_wizard?modelId=&projectId=&templateId=") },
                        onNavigateProjects = { navController.navigate(Screen.Project.route) },
                        onNavigateHosted = { navController.navigate(Screen.Hosted.route) },
                        onLaunchTemplate = { template ->
                            navController.navigate("host_wizard?modelId=&projectId=&templateId=${Uri.encode(template.id)}")
                        },
                        onProvisionOmniVideoKey = {
                            val omni = com.example.hostaimodel.data.WebAppTemplates.allTemplates.first()
                            viewModel.provisionTemplateAndKey(omni) { res ->
                                res.onSuccess { provisionedAccess = it }
                            }
                        },
                        provisionedResult = provisionedAccess,
                        isProvisioning = isBusy,
                        onDismissProvisioned = { provisionedAccess = null },
                        onOpenProvisionedApp = { title, url, appId, projId ->
                            provisionedAccess = null
                            navController.navigate(
                                "webview_app?title=${Uri.encode(title)}&url=${Uri.encode(url)}&appId=${Uri.encode(appId)}&postId=&projectId=${Uri.encode(projId)}"
                            )
                        }
                    )
                }

                composable(Screen.Project.route) {
                    ProjectScreen(
                        viewModel = viewModel,
                        onNavigateEdit = { projectId ->
                            navController.navigate("host_wizard?modelId=&projectId=${Uri.encode(projectId)}")
                        }
                    )
                }

                composable(Screen.Hosted.route) {
                    HostedScreen(
                        viewModel = viewModel,
                        onOpenApp = { name, url, appId, projectId ->
                            navController.navigate(
                                "webview_app?title=${Uri.encode(name)}&url=${Uri.encode(url)}&appId=${Uri.encode(appId)}&postId=&projectId=${Uri.encode(projectId)}"
                            )
                        },
                        onOpenApiKeys = { projectId ->
                            navController.navigate("api_keys/${Uri.encode(projectId)}")
                        },
                        onEditProject = { projectId ->
                            navController.navigate("host_wizard?modelId=&projectId=${Uri.encode(projectId)}")
                        },
                        onViewFeed = {
                            navController.navigate(Screen.Feed.route) {
                                popUpTo(navController.graph.startDestinationId) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    )
                }

                composable(Screen.Feed.route) {
                    FeedScreen(
                        viewModel = viewModel,
                        initialPostId = null,
                        bottomInset = innerPadding.calculateBottomPadding(),
                        onOpenApp = { name, url, postId, projectId ->
                            navController.navigate(
                                "webview_app?title=${Uri.encode(name)}&url=${Uri.encode(url)}&appId=&postId=${Uri.encode(postId)}&projectId=${Uri.encode(projectId)}"
                            )
                        },
                        onOpenAuthor = { authorId ->
                            navController.navigate("author_profile/${Uri.encode(authorId)}")
                        },
                        onNavigateHosted = {
                            navController.navigate(Screen.Hosted.route) {
                                popUpTo(navController.graph.startDestinationId) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    )
                }

                composable(
                    route = "feed?postId={postId}",
                    arguments = listOf(navArgument("postId") { type = NavType.StringType; defaultValue = "" })
                ) { backStackEntry ->
                    val targetPostId = backStackEntry.arguments?.getString("postId")?.takeIf { it.isNotBlank() }
                    FeedScreen(
                        viewModel = viewModel,
                        initialPostId = targetPostId,
                        bottomInset = innerPadding.calculateBottomPadding(),
                        onOpenApp = { name, url, postId, projectId ->
                            navController.navigate(
                                "webview_app?title=${Uri.encode(name)}&url=${Uri.encode(url)}&appId=&postId=${Uri.encode(postId)}&projectId=${Uri.encode(projectId)}"
                            )
                        },
                        onOpenAuthor = { authorId ->
                            navController.navigate("author_profile/${Uri.encode(authorId)}")
                        },
                        onNavigateHosted = {
                            navController.navigate(Screen.Hosted.route) {
                                popUpTo(navController.graph.startDestinationId) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    )
                }

                composable(
                    route = "author_profile/{authorId}",
                    arguments = listOf(navArgument("authorId") { type = NavType.StringType })
                ) { backStackEntry ->
                    val authorId = backStackEntry.arguments?.getString("authorId") ?: ""
                    AuthorProfileScreen(
                        authorId = authorId,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onOpenApp = { name, url, postId, projectId ->
                            navController.navigate(
                                "webview_app?title=${Uri.encode(name)}&url=${Uri.encode(url)}&appId=&postId=${Uri.encode(postId)}&projectId=${Uri.encode(projectId)}"
                            )
                        }
                    )
                }

                composable(Screen.MyModels.route) {
                    MyModelsScreen(
                        viewModel = viewModel,
                        onNavigateHostWithModel = { modelId ->
                            navController.navigate("host_wizard?modelId=${Uri.encode(modelId)}&projectId=")
                        }
                    )
                }

                composable(Screen.Me.route) {
                    MeScreen(
                        viewModel = viewModel,
                        onOpenApp = { name, url, postId, projectId ->
                            navController.navigate(
                                "webview_app?title=${Uri.encode(name)}&url=${Uri.encode(url)}&appId=&postId=${Uri.encode(postId)}&projectId=${Uri.encode(projectId)}"
                            )
                        },
                        onOpenApiKeys = { projectId ->
                            navController.navigate("api_keys/${Uri.encode(projectId)}")
                        },
                        onReplayWelcome = onReplayWelcome,
                        onSignedOut = onSignedOut
                    )
                }

                composable("get_model") {
                    GetModelScreen(
                        onBack = { navController.popBackStack() },
                        onRepoSelected = { name, url ->
                            navController.navigate("webview_repo?name=${Uri.encode(name)}&url=${Uri.encode(url)}")
                        }
                    )
                }

                composable(
                    route = "webview_repo?name={name}&url={url}",
                    arguments = listOf(
                        navArgument("name") { type = NavType.StringType; defaultValue = "Model Repo" },
                        navArgument("url") { type = NavType.StringType; defaultValue = "https://huggingface.co/models" }
                    )
                ) { backStackEntry ->
                    val name = backStackEntry.arguments?.getString("name") ?: "Model Repo"
                    val url = backStackEntry.arguments?.getString("url") ?: "https://huggingface.co/models"
                    WebViewScreen(
                        repoName = name,
                        initialUrl = url,
                        isAppViewer = false,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onNavigateHost = { modelId ->
                            navController.navigate("host_wizard?modelId=${Uri.encode(modelId)}&projectId=")
                        }
                    )
                }

                composable(
                    route = "webview_app?title={title}&url={url}&appId={appId}&postId={postId}&projectId={projectId}",
                    arguments = listOf(
                        navArgument("title") { type = NavType.StringType; defaultValue = "Web App" },
                        navArgument("url") { type = NavType.StringType; defaultValue = "https://app.hostaimodel.app" },
                        navArgument("appId") { type = NavType.StringType; defaultValue = "" },
                        navArgument("postId") { type = NavType.StringType; defaultValue = "" },
                        navArgument("projectId") { type = NavType.StringType; defaultValue = "" }
                    )
                ) { backStackEntry ->
                    val title = backStackEntry.arguments?.getString("title") ?: "Web App"
                    val url = backStackEntry.arguments?.getString("url") ?: "https://app.hostaimodel.app"
                    val appId = backStackEntry.arguments?.getString("appId")
                    val postId = backStackEntry.arguments?.getString("postId")
                    val projectId = backStackEntry.arguments?.getString("projectId")
                    WebViewScreen(
                        repoName = title,
                        initialUrl = url,
                        isAppViewer = true,
                        appId = appId,
                        postId = postId,
                        projectId = projectId,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onNavigateHost = {}
                    )
                }

                composable(
                    route = "host_wizard?modelId={modelId}&projectId={projectId}&templateId={templateId}",
                    arguments = listOf(
                        navArgument("modelId") { type = NavType.StringType; defaultValue = "" },
                        navArgument("projectId") { type = NavType.StringType; defaultValue = "" },
                        navArgument("templateId") { type = NavType.StringType; defaultValue = "" }
                    )
                ) { backStackEntry ->
                    val modelId = backStackEntry.arguments?.getString("modelId")
                    val projectId = backStackEntry.arguments?.getString("projectId")
                    val templateId = backStackEntry.arguments?.getString("templateId")
                    HostWizardScreen(
                        viewModel = viewModel,
                        preselectedModelId = modelId,
                        editProjectId = projectId,
                        templateId = templateId,
                        onFinish = {
                            navController.navigate(Screen.Hosted.route) {
                                popUpTo(Screen.Home.route)
                            }
                        },
                        onOpenApp = { name, url, appId, projId ->
                            navController.navigate(
                                "webview_app?title=${Uri.encode(name)}&url=${Uri.encode(url)}&appId=${Uri.encode(appId)}&postId=&projectId=${Uri.encode(projId)}"
                            )
                        },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(
                    route = "api_keys/{projectId}",
                    arguments = listOf(navArgument("projectId") { type = NavType.StringType })
                ) { backStackEntry ->
                    val projectId = backStackEntry.arguments?.getString("projectId") ?: ""
                    ApiKeyManagementScreen(
                        projectId = projectId,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() }
                    )
                }
            }
        }
    }
}

private fun extractDeepLinkPostId(intent: Intent?): String? {
    val extra = intent?.getStringExtra("postId")?.takeIf { it.isNotBlank() }
    if (extra != null) return extra
    val data = intent?.data ?: return null
    if (data.scheme == "hostaimodel" && data.host == "feed") {
        return data.pathSegments.firstOrNull()?.takeIf { it.isNotBlank() }
            ?: data.getQueryParameter("postId")?.takeIf { it.isNotBlank() }
    }
    if ((data.scheme == "https" || data.scheme == "http") &&
        data.host?.contains("hostaimodel.app") == true &&
        data.pathSegments.firstOrNull() == "feed"
    ) {
        return data.pathSegments.getOrNull(1)?.takeIf { it.isNotBlank() }
            ?: data.getQueryParameter("postId")?.takeIf { it.isNotBlank() }
    }
    return null
}
