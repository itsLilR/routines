package dev.lilrajoo.routines

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.lifecycle.repeatOnLifecycle
import dev.lilrajoo.routines.update.CheckResult
import dev.lilrajoo.routines.update.UpdateClient
import dev.lilrajoo.routines.update.openCheckDue
import dev.lilrajoo.routines.update.shouldShowWhatsNew
import dev.lilrajoo.routines.ui.about.WhatsNewDialog
import kotlinx.coroutines.flow.first
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import dev.lilrajoo.routines.ui.theme.Motion
import dev.lilrajoo.routines.ui.theme.motionTween
import dev.lilrajoo.routines.ui.theme.rememberReduceMotion
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import dev.lilrajoo.routines.ui.about.AboutScreen
import dev.lilrajoo.routines.ui.settings.SettingsScreen
import dev.lilrajoo.routines.ui.theme.AppTheme
import dev.lilrajoo.routines.ui.theme.RoutinesTheme
import dev.lilrajoo.routines.ui.theme.ThemeMode
import dev.lilrajoo.routines.ui.log.LogScreen
import kotlinx.coroutines.launch
import dev.lilrajoo.routines.ui.places.PlacesScreen
import dev.lilrajoo.routines.engine.RuleKind
import dev.lilrajoo.routines.ui.automations.AutomationEditorScreen
import dev.lilrajoo.routines.ui.modes.ModeEditorScreen
import dev.lilrajoo.routines.ui.rules.TemplateKind
import dev.lilrajoo.routines.ui.rules.TemplatesScreen
import dev.lilrajoo.routines.ui.rules.RulesScreen
import dev.lilrajoo.routines.ui.home.HomeScreen
import dev.lilrajoo.routines.ui.backup.WelcomeBackScreen
import dev.lilrajoo.routines.ui.backup.isFreshInstall
import dev.lilrajoo.routines.ui.setup.HealthCard
import dev.lilrajoo.routines.ui.setup.SetupScreen
import dev.lilrajoo.routines.ui.setup.allRequiredOk
import dev.lilrajoo.routines.ui.setup.missingRequired
import dev.lilrajoo.routines.ui.setup.rearmEverything
import dev.lilrajoo.routines.ui.setup.rememberHealthState
import dev.lilrajoo.routines.ui.setup.shouldRearm
import dev.lilrajoo.routines.ui.water.WaterScreen
import dev.lilrajoo.routines.ui.water.WaterSettingsScreen

private enum class Tab(val label: String, val icon: ImageVector) {
    Home("Home", Icons.Filled.Home),
    Routines("Automate", Icons.AutoMirrored.Filled.List),
    Water("Water", Icons.Filled.Favorite),
    Settings("Settings", Icons.Filled.Settings),
}

/** A screen opened from a tab; system back returns to that tab. */
private enum class Sub { None, Places, RuleEditor, ModeEditor, Templates, WaterSettings, Log, About }

/** When the app last looked for an update on coming to the front, and the tags already offered this run. */
private var lastOpenUpdateCheck = 0L
private val openUpdateOffered = mutableSetOf<String>()

private const val EXTRA_TAB = "tab"
private const val EXTRA_OPEN = "open"

class MainActivity : ComponentActivity() {
    /** Tab requested by the launching intent (the widget sends "water"); consumed once by the UI. */
    private var requestedTab by mutableStateOf<String?>(null)

    /** Screen requested by the launching intent (the update notification sends "about"); consumed once. */
    private var requestedOpen by mutableStateOf<String?>(null)

    /** Opening the app is a good moment to catch an arrival or a Tailscale switch that was missed. */
    override fun onStart() {
        super.onStart()
        val container = (application as RoutinesApp).container
        container.appScope.launch {
            try {
                dev.lilrajoo.routines.places.PlaceWatcher.check(applicationContext, container)
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("MainActivity", "Checking places failed", e)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // After a rotation the saved UI state wins; only a fresh launch honours the extra.
        if (savedInstanceState == null) {
            requestedTab = intent.getStringExtra(EXTRA_TAB)
            requestedOpen = intent.getStringExtra(EXTRA_OPEN)
        }
        val container = (application as RoutinesApp).container
        setContent {
            val themeMode by container.settings.themeMode.collectAsState(initial = ThemeMode.SYSTEM)
            val appTheme by container.settings.appTheme.collectAsState(initial = AppTheme.DEFAULT)
            val pureBlack by container.settings.pureBlack.collectAsState(initial = false)
            RoutinesTheme(themeMode, appTheme, pureBlack) {
                Surface(Modifier.fillMaxSize()) {
                    var tab by rememberSaveable { mutableStateOf(Tab.Home) }
                    var sub by rememberSaveable { mutableStateOf(Sub.None) }
                    // Kept here, not in RulesScreen, so coming back from templates or an editor keeps the same view.
                    var automateView by rememberSaveable { mutableStateOf(dev.lilrajoo.routines.ui.rules.AutomateView.AUTOMATIONS) }
                    var editingRuleId by rememberSaveable { mutableLongStateOf(0L) }
                    var editingKind by rememberSaveable { mutableStateOf(RuleKind.AUTOMATION) }
                    var editingTemplate by rememberSaveable { mutableStateOf<String?>(null) }
                    var editingModeId by rememberSaveable { mutableLongStateOf(0L) }
                    var editingModeTemplate by rememberSaveable { mutableStateOf<String?>(null) }
                    var templatesKind by rememberSaveable { mutableStateOf(TemplateKind.AUTOMATION) }
                    var aboutCheckOnOpen by rememberSaveable { mutableStateOf(false) }

                    LaunchedEffect(requestedTab) {
                        if (requestedTab == "water") {
                            tab = Tab.Water
                            sub = Sub.None
                        }
                        requestedTab = null
                    }

                    LaunchedEffect(requestedOpen) {
                        if (requestedOpen == "about") {
                            aboutCheckOnOpen = true
                            tab = Tab.Settings
                            sub = Sub.About
                        }
                        requestedOpen = null
                    }

                    val context = LocalContext.current
                    val health = rememberHealthState(container)
                    val requiredOk = allRequiredOk(health.items)
                    val setupComplete by container.settings.setupComplete.collectAsState<Boolean, Boolean?>(initial = null)
                    var reopenSetup by rememberSaveable { mutableStateOf(false) }

                    // Permissions granted after setup (e.g. from system settings): register what was blocked.
                    var wasRequiredOk by remember { mutableStateOf<Boolean?>(null) }
                    LaunchedEffect(requiredOk) {
                        val rearm = shouldRearm(wasRequiredOk, requiredOk)
                        wasRequiredOk = requiredOk
                        if (rearm) container.appScope.launch { rearmEverything(context, container) }
                    }

                    // Sub-screen -> its tab; non-start tab -> Home; otherwise the system exits.
                    BackHandler(enabled = sub != Sub.None || tab != Tab.Home || reopenSetup) {
                        if (reopenSetup) reopenSetup = false
                        else if (sub != Sub.None) sub = Sub.None else tab = Tab.Home
                    }

                    val snackbar = remember { SnackbarHostState() }
                    val uiScope = rememberCoroutineScope()
                    val notify: (String) -> Unit = { msg -> uiScope.launch { snackbar.showSnackbar(msg) } }
                    fun editMacro(id: Long, template: String? = null) { editingTemplate = template; editingRuleId = id; editingKind = RuleKind.MACRO; sub = Sub.RuleEditor }
                    fun editAutomation(id: Long, template: String? = null) { editingTemplate = template; editingRuleId = id; editingKind = RuleKind.AUTOMATION; sub = Sub.RuleEditor }

                    // "Welcome back" once, on a fresh install, before setup: restore a backup or start fresh.
                    val welcomeDone by container.settings.welcomeDone.collectAsState<Boolean, Boolean?>(initial = null)
                    var showWelcome by remember { mutableStateOf<Boolean?>(null) }
                    LaunchedEffect(welcomeDone) {
                        when (welcomeDone) {
                            null -> Unit
                            true -> showWelcome = false
                            false -> {
                                val fresh = try {
                                    isFreshInstall(container)
                                } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    false
                                }
                                // Not fresh (e.g. an upgrade with rules): never offer it later either.
                                if (!fresh) container.settings.setWelcomeDone()
                                showWelcome = fresh
                            }
                        }
                    }

                    if (setupComplete == null || showWelcome == null) return@Surface
                    if (showWelcome == true) {
                        WelcomeBackScreen(
                            container,
                            onDone = {
                                showWelcome = false
                                container.appScope.launch {
                                    container.settings.setWelcomeDone()
                                    container.settings.setLastSeenVersion(BuildConfig.VERSION_NAME)
                                }
                            },
                            modifier = Modifier.safeDrawingPadding(),
                        )
                        return@Surface
                    }
                    if (setupComplete == false || reopenSetup) {
                        SetupScreen(
                            container,
                            health,
                            onFinished = { reopenSetup = false },
                            modifier = Modifier.safeDrawingPadding(),
                        )
                        return@Surface
                    }

                    // "What's new" once after moving to a new version. "loading" until the stored value is read.
                    val lastSeen by container.settings.lastSeenVersion.collectAsState<String?, String?>(initial = "loading")
                    var whatsNewOpen by remember { mutableStateOf(false) }
                    var whatsNewNotes by remember { mutableStateOf<String?>(null) }
                    LaunchedEffect(lastSeen) {
                        if (lastSeen != "loading" && shouldShowWhatsNew(lastSeen, BuildConfig.VERSION_NAME)) {
                            whatsNewNotes = UpdateClient.fetchNotes(BuildConfig.VERSION_NAME)
                            whatsNewOpen = true
                        }
                    }
                    if (whatsNewOpen) {
                        WhatsNewDialog(BuildConfig.VERSION_NAME, whatsNewNotes) {
                            whatsNewOpen = false
                            container.appScope.launch { container.settings.setLastSeenVersion(BuildConfig.VERSION_NAME) }
                        }
                    }

                    // Auto-backup without a password: ask for one, after "What's new" is out of the way.
                    val askBackupPassword by container.settings.askForBackupPassword.collectAsState(initial = false)
                    // Stays open while it works: setting the password turns the setting above off before the save sheet shows.
                    var backupPasswordOpen by remember { mutableStateOf(false) }
                    val whatsNewDone = lastSeen != "loading" && !shouldShowWhatsNew(lastSeen, BuildConfig.VERSION_NAME)
                    LaunchedEffect(askBackupPassword, whatsNewDone) {
                        if (askBackupPassword && whatsNewDone) backupPasswordOpen = true
                    }
                    if (backupPasswordOpen) {
                        dev.lilrajoo.routines.ui.backup.SetBackupPasswordDialog(
                            container,
                            change = false,
                            onDone = { message ->
                                backupPasswordOpen = false
                                notify(message)
                            },
                            onDismiss = {
                                backupPasswordOpen = false
                                container.appScope.launch { container.settings.skipBackupPassword() }
                            },
                        )
                    }

                    // Each time the app comes to the front (at most every 10 minutes), look for an update.
                    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
                    LaunchedEffect(lifecycleOwner) {
                        lifecycleOwner.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
                            val now = System.currentTimeMillis()
                            if (!container.settings.autoUpdateCheck.first() || !openCheckDue(lastOpenUpdateCheck, now)) return@repeatOnLifecycle
                            lastOpenUpdateCheck = now
                            val result = UpdateClient.check(BuildConfig.VERSION_NAME)
                            if (result is CheckResult.Available && openUpdateOffered.add(result.info.tag)) {
                                val tap = snackbar.showSnackbar(
                                    "Update ${result.info.tag} is available",
                                    actionLabel = "View",
                                    duration = androidx.compose.material3.SnackbarDuration.Long,
                                )
                                if (tap == androidx.compose.material3.SnackbarResult.ActionPerformed) {
                                    aboutCheckOnOpen = true
                                    tab = Tab.Settings
                                    sub = Sub.About
                                }
                            }
                        }
                    }

                    Scaffold(
                        contentWindowInsets = WindowInsets(0),
                        snackbarHost = { SnackbarHost(snackbar) },
                        bottomBar = {
                            if (sub == Sub.None) {
                                NavigationBar {
                                    Tab.entries.forEach { t ->
                                        NavigationBarItem(
                                            selected = tab == t,
                                            onClick = { tab = t },
                                            icon = { Icon(t.icon, contentDescription = null) },
                                            label = { Text(t.label) },
                                        )
                                    }
                                }
                            }
                        },
                    ) { padding: PaddingValues ->
                        val modifier = Modifier.padding(padding).consumeWindowInsets(padding)
                        val reduce = rememberReduceMotion()
                        AnimatedContent(
                            targetState = sub,
                            transitionSpec = {
                                if (reduce) {
                                    EnterTransition.None togetherWith ExitTransition.None
                                } else if (targetState != Sub.None) {
                                    (slideInHorizontally(tween(Motion.MEDIUM_MS)) { it / 3 } + fadeIn(tween(Motion.MEDIUM_MS))) togetherWith
                                        fadeOut(tween(Motion.FAST_MS))
                                } else {
                                    fadeIn(tween(Motion.MEDIUM_MS)) togetherWith
                                        (slideOutHorizontally(tween(Motion.MEDIUM_MS)) { it / 3 } + fadeOut(tween(Motion.MEDIUM_MS)))
                                }.using(SizeTransform(clip = false))
                            },
                            label = "subScreen",
                        ) { shown ->
                        when (shown) {
                            Sub.Places -> PlacesScreen(container, onBack = { sub = Sub.None }, modifier = modifier)
                            Sub.RuleEditor -> AutomationEditorScreen(
                                container,
                                ruleId = editingRuleId,
                                kind = editingKind,
                                templateId = editingTemplate,
                                onDone = { sub = Sub.None },
                                notify = notify,
                                modifier = modifier,
                            )
                            Sub.ModeEditor -> ModeEditorScreen(
                                container,
                                modeId = editingModeId,
                                templateId = editingModeTemplate,
                                onDone = { sub = Sub.None },
                                notify = notify,
                                modifier = modifier,
                            )
                            Sub.Templates -> TemplatesScreen(
                                kind = templatesKind,
                                onPick = { id ->
                                    when (templatesKind) {
                                        TemplateKind.AUTOMATION -> editAutomation(0L, id)
                                        TemplateKind.MACRO -> editMacro(0L, id)
                                        TemplateKind.MODE -> { editingModeTemplate = id; editingModeId = 0L; sub = Sub.ModeEditor }
                                    }
                                },
                                onBack = { sub = Sub.None },
                                modifier = modifier,
                            )
                            Sub.WaterSettings -> WaterSettingsScreen(container, onBack = { sub = Sub.None }, modifier = modifier)
                            Sub.Log -> LogScreen(container, onBack = { sub = Sub.None }, modifier = modifier)
                            Sub.About -> AboutScreen(
                                container,
                                checkOnOpen = aboutCheckOnOpen,
                                onBack = { sub = Sub.None },
                                notify = notify,
                                modifier = modifier,
                            )
                            Sub.None -> Crossfade(tab, animationSpec = motionTween(reduce, Motion.FADE_MS), label = "tab") { shownTab ->
                              when (shownTab) {
                                Tab.Home -> Column(modifier) {
                                    if (missingRequired(health.items).isNotEmpty()) {
                                        HealthCard(health.items, onClick = { reopenSetup = true })
                                    }
                                    HomeScreen(
                                        container,
                                        onEditMacro = { id -> editMacro(id) },
                                        onEditAutomation = { id -> editAutomation(id) },
                                        notify = notify,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                Tab.Routines -> RulesScreen(
                                    container,
                                    onOpenPlaces = { sub = Sub.Places },
                                    onEditRule = { id -> editAutomation(id) },
                                    onEditMacro = { id -> editMacro(id) },
                                    onEditMode = { id -> editingModeTemplate = null; editingModeId = id; sub = Sub.ModeEditor },
                                    onOpenTemplates = { kind -> templatesKind = kind; sub = Sub.Templates },
                                    notify = notify,
                                    view = automateView,
                                    onViewChange = { automateView = it },
                                    modifier = modifier,
                                )
                                Tab.Water -> WaterScreen(
                                    container,
                                    onOpenSettings = { sub = Sub.WaterSettings },
                                    modifier = modifier,
                                )
                                Tab.Settings -> SettingsScreen(
                                    container,
                                    onOpenLog = { sub = Sub.Log },
                                    onOpenAbout = { aboutCheckOnOpen = false; sub = Sub.About },
                                    notify = notify,
                                    modifier = modifier,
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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        requestedTab = intent.getStringExtra(EXTRA_TAB)
        requestedOpen = intent.getStringExtra(EXTRA_OPEN)
    }
}
