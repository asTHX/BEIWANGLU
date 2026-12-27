package com.example

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ContentPasteSearch
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailDefaults
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import com.example.data.local.LocalMemoStore
import com.example.data.local.TodayRecurringCompletionLedger
import com.example.data.model.MemoItem
import com.example.data.repository.MemoRepository
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.flow.collectLatest
import com.example.system.DDLNotificationHelper
import com.example.system.LocalImmersiveClockStateSetter
import com.example.system.LocalImmersiveFullscreen
import com.example.system.PomodoroForegroundService
import com.example.system.SyncImmersiveOnImeHide
import com.example.system.WeChatBannerMessage
import com.example.system.applyImmersiveSystemBars
import com.example.system.atelierTopBarWindowInsets
import com.example.system.ai.AiAssistantMode
import com.example.system.ai.AiExecutionDefaults
import com.example.system.configureAppCheck
import com.example.system.enforceImmersiveSystemBars
import com.example.ui.assistant.AiAssistantBottomSheet
import com.example.ui.assistant.AiAssistantViewModel
import com.example.ui.assistant.KeepAliveAndAiScreen
import com.example.ui.assistant.QuickShareDdlExtractSheet
import com.example.ui.calendar.CalendarScreen
import com.example.ui.components.atelierPressScale
import com.example.ui.editor.RichTextMemoEditorSheet
import com.example.ui.home.HomeScreen
import com.example.ui.pomodoro.BoundMemoFocusCompletionBar
import com.example.ui.pomodoro.FocusAnalyticsScreen
import com.example.ui.pomodoro.FocusSessionSummaryDialog
import com.example.ui.pomodoro.ImmersiveFocusClockOverlay
import com.example.ui.pomodoro.PomodoroScreen
import com.example.ui.pomodoro.PomodoroViewModel
import com.example.ui.pomodoro.StrictModeDistractionDialog
import com.example.ui.settings.AppPreferencesState
import com.example.ui.settings.CorePermissionGuideDialog
import com.example.ui.settings.SettingsMenuSheet
import com.example.ui.settings.ThemePreferenceMode
import com.example.ui.settings.areAllCorePermissionsReady
import com.example.ui.components.AtelierDialog
import com.example.ui.components.Md3ErrorState
import com.example.ui.components.Md3LoadingState
import com.example.ui.shell.AtelierEditorialHeader
import com.example.ui.shell.AtelierFloatingDockBar
import com.example.ui.shell.AtelierNavigationRail
import com.example.ui.theme.CampusDepth
import com.example.ui.theme.CampusPalette
import com.example.ui.theme.ChronoTypography
import com.example.ui.theme.EmphasizedTypography
import com.example.ui.theme.LocalWidthClass
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.PalettePickerBottomSheet
import com.example.ui.theme.WidthClass
import com.example.ui.viewmodel.MemoViewModel
import com.example.ui.viewmodel.UiState
import com.example.ui.auth.onGoogleSignInClicked
import com.example.ui.auth.signOutUser
import com.example.ui.theme.CampusShapeTokens
import com.example.widget.DDLAppWidgetProvider
import androidx.credentials.CredentialManager
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class MainNavTab(val label: String) {
    HOME("备忘清单"),
    CALENDAR("日历视图"),
    POMODORO("番茄专注"),
    ASSISTANT("效率工坊")
}

data class ExternalCapturePayload(
    val rawText: String,
    val sourceLabel: String,
    val returnToCaller: Boolean = true
)

class MainActivity : ComponentActivity() {
    private val openPomodoroTabTrigger = mutableIntStateOf(0)
    private val openWidgetQuickAddTrigger = mutableIntStateOf(0)
    private val pendingFocusMemoId = mutableStateOf<String?>(null)
    private val pendingOpenMemoId = mutableStateOf<String?>(null)
    private val pendingExternalCapture = mutableStateOf<ExternalCapturePayload?>(null)
    @Volatile
    private var immersiveFullscreenEnabled: Boolean = false
    @Volatile
    private var immersiveClockActive: Boolean = false

    private fun effectiveImmersiveEnabled(): Boolean =
        immersiveFullscreenEnabled || immersiveClockActive

    /**
     * Extracts explicit text passed via Android ACTION_SEND or ACTION_PROCESS_TEXT
     * and immediately strips the intent payload so configuration changes / resume
     * never re-trigger the quick capture sheet. Strictly never reads the clipboard.
     */
    private fun handleIncomingCaptureIntent(incoming: Intent?) {
        if (incoming == null) return
        when (incoming.action) {
            Intent.ACTION_SEND -> {
                val shared = incoming.getStringExtra(Intent.EXTRA_TEXT)?.trim()?.take(4000)
                incoming.removeExtra(Intent.EXTRA_TEXT)
                incoming.action = Intent.ACTION_MAIN
                if (!shared.isNullOrBlank()) {
                    pendingExternalCapture.value = ExternalCapturePayload(
                        rawText = shared,
                        sourceLabel = "来自系统分享",
                        returnToCaller = true
                    )
                }
            }
            Intent.ACTION_PROCESS_TEXT -> {
                val selected = incoming.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)
                    ?.toString()
                    ?.trim()
                    ?.take(4000)
                incoming.removeExtra(Intent.EXTRA_PROCESS_TEXT)
                incoming.action = Intent.ACTION_MAIN
                if (!selected.isNullOrBlank()) {
                    pendingExternalCapture.value = ExternalCapturePayload(
                        rawText = selected,
                        sourceLabel = "来自划词提取",
                        returnToCaller = true
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingCaptureIntent(intent)
        if (intent.getBooleanExtra(PomodoroForegroundService.EXTRA_OPEN_POMODORO_TAB, false)) {
            openPomodoroTabTrigger.intValue += 1
        }
        val focusMemoId = intent.getStringExtra(DDLNotificationHelper.EXTRA_BIND_MEMO_ID)
        if (!focusMemoId.isNullOrBlank()) {
            pendingFocusMemoId.value = focusMemoId
            intent.removeExtra(DDLNotificationHelper.EXTRA_BIND_MEMO_ID)
        }
        val openMemoId = intent.getStringExtra(DDLNotificationHelper.EXTRA_OPEN_MEMO_ID)
        if (!openMemoId.isNullOrBlank()) {
            pendingOpenMemoId.value = openMemoId
            intent.removeExtra(DDLNotificationHelper.EXTRA_OPEN_MEMO_ID)
        }
        if (intent.getBooleanExtra(DDLAppWidgetProvider.EXTRA_WIDGET_QUICK_ADD, false)) {
            openWidgetQuickAddTrigger.intValue += 1
        }
    }

    override fun onResume() {
        super.onResume()
        enforceImmersiveSystemBars(window, effectiveImmersiveEnabled(), ::effectiveImmersiveEnabled)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            enforceImmersiveSystemBars(window, effectiveImmersiveEnabled(), ::effectiveImmersiveEnabled)
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        enforceImmersiveSystemBars(window, effectiveImmersiveEnabled(), ::effectiveImmersiveEnabled)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI, ViewModels, or Firebase calls
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        DDLNotificationHelper.ensureChannels(this)
        PomodoroForegroundService.ensureChannels(this)
        com.example.system.DDLReminderGuardianWorker.ensurePeriodicGuardianScheduled(this)
        com.example.system.MemoAlarmScheduler.scheduleNextDailyPulse(this)

        val themePrefs = getSharedPreferences("campus_ddl_theme_prefs", Context.MODE_PRIVATE)
        val initialPrefs = AppPreferencesState.load(themePrefs)
        immersiveFullscreenEnabled = initialPrefs.immersiveFullscreen
        applyImmersiveSystemBars(window, immersiveFullscreenEnabled)

        com.example.system.MemoTimeEngine.requireManualCheckForDaily = initialPrefs.requireManualCheckForDaily
        if (intent?.getBooleanExtra(DDLAppWidgetProvider.EXTRA_WIDGET_QUICK_ADD, false) == true) {
            openWidgetQuickAddTrigger.intValue += 1
        }
        if (intent?.getBooleanExtra(PomodoroForegroundService.EXTRA_OPEN_POMODORO_TAB, false) == true) {
            openPomodoroTabTrigger.intValue += 1
        }
        val initialFocusMemoId = intent?.getStringExtra(DDLNotificationHelper.EXTRA_BIND_MEMO_ID)
        if (!initialFocusMemoId.isNullOrBlank()) {
            pendingFocusMemoId.value = initialFocusMemoId
            intent?.removeExtra(DDLNotificationHelper.EXTRA_BIND_MEMO_ID)
        }
        val initialOpenMemoId = intent?.getStringExtra(DDLNotificationHelper.EXTRA_OPEN_MEMO_ID)
        if (!initialOpenMemoId.isNullOrBlank()) {
            pendingOpenMemoId.value = initialOpenMemoId
            intent?.removeExtra(DDLNotificationHelper.EXTRA_OPEN_MEMO_ID)
        }
        handleIncomingCaptureIntent(intent)

        setContent {
            val systemDark = isSystemInDarkTheme()
            var appPrefs by remember { mutableStateOf(initialPrefs) }
            val isDarkMode = when (appPrefs.themeMode) {
                ThemePreferenceMode.SYSTEM -> systemDark
                ThemePreferenceMode.LIGHT -> false
                ThemePreferenceMode.DARK -> true
            }
            val currentPalette = CampusPalette.fromId(appPrefs.selectedPaletteId)

            LaunchedEffect(appPrefs.immersiveFullscreen) {
                immersiveFullscreenEnabled = appPrefs.immersiveFullscreen
                enforceImmersiveSystemBars(window, effectiveImmersiveEnabled(), ::effectiveImmersiveEnabled)
            }

            // Keep desktop widget synchronized whenever theme mode, palette, dynamic color, custom seed, or bg style changes
            LaunchedEffect(
                isDarkMode,
                currentPalette,
                appPrefs.useDynamicColor,
                appPrefs.customSeedColor,
                appPrefs.widgetBgStyle
            ) {
                DDLAppWidgetProvider.requestWidgetUpdate(this@MainActivity)
            }

            CompositionLocalProvider(
                LocalImmersiveFullscreen provides appPrefs.immersiveFullscreen,
                LocalImmersiveClockStateSetter provides { active ->
                    immersiveClockActive = active
                    enforceImmersiveSystemBars(window, effectiveImmersiveEnabled(), ::effectiveImmersiveEnabled)
                }
            ) {
                SyncImmersiveOnImeHide(enabled = appPrefs.immersiveFullscreen || immersiveClockActive)
                MyApplicationTheme(
                    darkTheme = isDarkMode,
                    palette = currentPalette,
                    dynamicColor = appPrefs.useDynamicColor,
                    customSeedColor = appPrefs.customSeedColor
                ) {
                    AppRoot(
                        isDarkMode = isDarkMode,
                        currentPalette = currentPalette,
                        appPreferences = appPrefs,
                        openWidgetQuickAddTrigger = openWidgetQuickAddTrigger.intValue,
                        openPomodoroTabTrigger = openPomodoroTabTrigger.intValue,
                        pendingFocusMemoId = pendingFocusMemoId.value,
                        onConsumePendingFocusMemo = { pendingFocusMemoId.value = null },
                        pendingOpenMemoId = pendingOpenMemoId.value,
                        onConsumePendingOpenMemo = { pendingOpenMemoId.value = null },
                        pendingExternalCapture = pendingExternalCapture.value,
                        onConsumeExternalCapture = { shouldReturnToCaller ->
                            pendingExternalCapture.value = null
                            if (shouldReturnToCaller) {
                                moveTaskToBack(true)
                            }
                        },
                        onUpdateAppPreferences = { updated ->
                            appPrefs = updated
                            immersiveFullscreenEnabled = updated.immersiveFullscreen
                            enforceImmersiveSystemBars(window, effectiveImmersiveEnabled(), ::effectiveImmersiveEnabled)
                            AppPreferencesState.save(themePrefs, updated)
                            DDLAppWidgetProvider.requestWidgetUpdate(this@MainActivity)
                        },
                        onToggleDarkMode = {
                            val nextMode = if (isDarkMode) ThemePreferenceMode.LIGHT else ThemePreferenceMode.DARK
                            val updated = appPrefs.copy(themeMode = nextMode)
                            appPrefs = updated
                            AppPreferencesState.save(themePrefs, updated)
                            DDLAppWidgetProvider.requestWidgetUpdate(this@MainActivity)
                        },
                        onSelectPalette = { newPalette ->
                            val updated = appPrefs.copy(
                                selectedPaletteId = newPalette.id,
                                useDynamicColor = false
                            )
                            appPrefs = updated
                            AppPreferencesState.save(themePrefs, updated)
                            DDLAppWidgetProvider.requestWidgetUpdate(this@MainActivity)
                        },
                        onSyncSystemBars = {
                            enforceImmersiveSystemBars(window, effectiveImmersiveEnabled(), ::effectiveImmersiveEnabled)
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun AppRoot(
    isDarkMode: Boolean,
    currentPalette: CampusPalette = CampusPalette.WARM_PAPER,
    appPreferences: AppPreferencesState = AppPreferencesState(),
    openWidgetQuickAddTrigger: Int = 0,
    openPomodoroTabTrigger: Int = 0,
    pendingFocusMemoId: String? = null,
    onConsumePendingFocusMemo: () -> Unit = {},
    pendingOpenMemoId: String? = null,
    onConsumePendingOpenMemo: () -> Unit = {},
    pendingExternalCapture: ExternalCapturePayload? = null,
    onConsumeExternalCapture: (shouldReturnToCaller: Boolean) -> Unit = {},
    onUpdateAppPreferences: (AppPreferencesState) -> Unit = {},
    onToggleDarkMode: () -> Unit,
    onSelectPalette: (CampusPalette) -> Unit = {},
    onSyncSystemBars: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    // Registration-free local-first default; seamlessly upgrades to Firebase UID if signed in via Settings
    var cloudUserUid by remember {
        mutableStateOf(
            runCatching { Firebase.auth.currentUser?.uid }.getOrNull()
        )
    }
    var cloudUserEmail by remember {
        mutableStateOf(
            runCatching {
                Firebase.auth.currentUser?.email ?: Firebase.auth.currentUser?.displayName
            }.getOrNull()
        )
    }
    var isCloudSyncBusy by remember { mutableStateOf(false) }
    var cloudAuthErrorDialogMessage by remember { mutableStateOf<String?>(null) }

    val activeUserId = cloudUserUid ?: LocalMemoStore.LOCAL_USER_ID

    AuthenticatedCampusDDLApp(
        currentUserId = activeUserId,
        cloudUserEmail = cloudUserEmail,
        isCloudSyncBusy = isCloudSyncBusy,
        onSignInCloudAccount = { notify ->
            if (!isCloudSyncBusy) {
                isCloudSyncBusy = true
                onGoogleSignInClicked(
                    context = context,
                    credentialManager = credentialManager,
                    onAuthSuccess = {
                        isCloudSyncBusy = false
                        val user = runCatching { Firebase.auth.currentUser }.getOrNull()
                        cloudUserUid = user?.uid
                        cloudUserEmail = user?.email ?: user?.displayName ?: "Google 账号"
                        notify("已登录 ${cloudUserEmail ?: "Google 账号"}，云端同步已开启")
                    },
                    onAuthError = { err ->
                        isCloudSyncBusy = false
                        cloudAuthErrorDialogMessage = err
                    },
                    scope = scope,
                    onAuthCancelled = {
                        isCloudSyncBusy = false
                    }
                )
            }
        },
        onSignOutCloudAccount = { notify ->
            if (!isCloudSyncBusy) {
                isCloudSyncBusy = true
                signOutUser(
                    credentialManager = credentialManager,
                    onSignOutComplete = {
                        isCloudSyncBusy = false
                        cloudUserUid = null
                        cloudUserEmail = null
                        notify("已退出云端账号，已切回本地离线模式")
                    },
                    scope = scope
                )
            }
        },
        isDarkMode = isDarkMode,
        currentPalette = currentPalette,
        appPreferences = appPreferences,
        openWidgetQuickAddTrigger = openWidgetQuickAddTrigger,
        openPomodoroTabTrigger = openPomodoroTabTrigger,
        pendingFocusMemoId = pendingFocusMemoId,
        onConsumePendingFocusMemo = onConsumePendingFocusMemo,
        pendingOpenMemoId = pendingOpenMemoId,
        onConsumePendingOpenMemo = onConsumePendingOpenMemo,
        pendingExternalCapture = pendingExternalCapture,
        onConsumeExternalCapture = onConsumeExternalCapture,
        onUpdateAppPreferences = onUpdateAppPreferences,
        onToggleDarkMode = onToggleDarkMode,
        onSelectPalette = onSelectPalette,
        onSyncSystemBars = onSyncSystemBars
    )

    cloudAuthErrorDialogMessage?.let { errorMsg ->
        AtelierDialog(
            onDismissRequest = { cloudAuthErrorDialogMessage = null },
            title = "无法开启云同步",
            actions = {
                com.example.ui.components.AtelierPrimaryButton(
                    text = "知道了",
                    onClick = { cloudAuthErrorDialogMessage = null },
                    modifier = Modifier.testTag("cloud_auth_error_confirm_btn")
                )
            }
        ) {
            Text(
                text = errorMsg,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthenticatedCampusDDLApp(
    currentUserId: String,
    cloudUserEmail: String? = null,
    isCloudSyncBusy: Boolean = false,
    onSignInCloudAccount: ((notify: (String) -> Unit) -> Unit)? = null,
    onSignOutCloudAccount: ((notify: (String) -> Unit) -> Unit)? = null,
    isDarkMode: Boolean,
    currentPalette: CampusPalette = CampusPalette.WARM_PAPER,
    appPreferences: AppPreferencesState = AppPreferencesState(),
    openWidgetQuickAddTrigger: Int = 0,
    openPomodoroTabTrigger: Int = 0,
    pendingFocusMemoId: String? = null,
    onConsumePendingFocusMemo: () -> Unit = {},
    pendingOpenMemoId: String? = null,
    onConsumePendingOpenMemo: () -> Unit = {},
    pendingExternalCapture: ExternalCapturePayload? = null,
    onConsumeExternalCapture: (shouldReturnToCaller: Boolean) -> Unit = {},
    onUpdateAppPreferences: (AppPreferencesState) -> Unit = {},
    onToggleDarkMode: () -> Unit,
    onSelectPalette: (CampusPalette) -> Unit = {},
    onSyncSystemBars: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val viewModel: MemoViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = runCatching {
                    if (com.google.firebase.FirebaseApp.getApps(app).isNotEmpty()) {
                        FirebaseFirestore.getInstance(databaseId)
                    } else {
                        null
                    }
                }.getOrNull()
                val localStore = LocalMemoStore(app)
                val recurringLedger = TodayRecurringCompletionLedger.getInstance(app)
                MemoViewModel(
                    repository = MemoRepository(db, localStore),
                    currentUserId = currentUserId,
                    recurringLedger = recurringLedger,
                    initialStatusFilter = appPreferences.defaultHomeStatusFilter.filter
                )
            }
        }
    )

    val pomodoroViewModel: PomodoroViewModel = viewModel()
    val aiAssistantViewModel: AiAssistantViewModel = viewModel()
    val aiAssistantUiState by aiAssistantViewModel.uiState.collectAsStateWithLifecycle()
    val pomodoroFocusSessions by remember(pomodoroViewModel) {
        pomodoroViewModel.uiState
            .map { it.allFocusSessions }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    LaunchedEffect(Unit) {
        pomodoroViewModel.loadStatsIfNeeded(context)
    }
    LaunchedEffect(appPreferences.defaultPomodoroMinutes) {
        pomodoroViewModel.applyPreferredFocusMinutes(appPreferences.defaultPomodoroMinutes)
    }
    LaunchedEffect(appPreferences.memoSortOrder) {
        viewModel.setMemoSortOrder(appPreferences.memoSortOrder)
    }
    LaunchedEffect(viewModel, pomodoroViewModel) {
        pomodoroViewModel.memoFocusAccumulated.collect { (memoId, deltaMinutes) ->
            viewModel.syncFocusedMinutesFromPomodoro(memoId, deltaMinutes)
        }
    }

    val memosState by viewModel.memosState.collectAsStateWithLifecycle()
    val categories by viewModel.categoriesState.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val currentTimeMillis by viewModel.currentTimeMillis.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(MainNavTab.HOME) }
    var tabTransitionDirection by rememberSaveable { mutableIntStateOf(1) }
    val navigateToTab: (MainNavTab) -> Unit = { target ->
        if (target != currentTab) {
            tabTransitionDirection = if (target.ordinal > currentTab.ordinal) 1 else -1
            currentTab = target
        }
    }
    var isEditorOpen by rememberSaveable { mutableStateOf(false) }
    var openEditorWithNlp by rememberSaveable { mutableStateOf(false) }
    var editingMemoId by rememberSaveable { mutableStateOf<String?>(null) }
    var editorDefaultDeadline by rememberSaveable { mutableLongStateOf(0L) }
    var editorUseExactSlotTime by rememberSaveable { mutableStateOf(false) }
    var showPaletteDialog by rememberSaveable { mutableStateOf(false) }
    var showSettingsSheet by rememberSaveable { mutableStateOf(false) }
    var showPermissionGuide by rememberSaveable { mutableStateOf(false) }
    var showWeekCalibrateDialog by rememberSaveable { mutableStateOf(false) }
    var showAiAssistantSheet by rememberSaveable { mutableStateOf(false) }
    var openToolboxStageBreakdownTrigger by rememberSaveable { mutableIntStateOf(0) }
    var academicWeekVersion by rememberSaveable { mutableStateOf(0) }
    var activeWeChatBanner by remember { mutableStateOf<WeChatBannerMessage?>(null) }
    var lastHandledWidgetQuickAdd by rememberSaveable { mutableIntStateOf(0) }
    var isImmersivePomodoroOpen by rememberSaveable { mutableStateOf(false) }
    var showFocusAnalytics by rememberSaveable { mutableStateOf(false) }
    var isHomeSearchExpanded by rememberSaveable { mutableStateOf(false) }
    val homeSearchFocusRequester = remember { FocusRequester() }
    val openAiAssistant: (AiAssistantMode) -> Unit = { targetMode ->
        aiAssistantViewModel.setMode(targetMode)
        showAiAssistantSheet = true
    }

    LaunchedEffect(currentTab) {
        if (currentTab != MainNavTab.HOME && isHomeSearchExpanded) {
            isHomeSearchExpanded = false
            if (searchQuery.isNotEmpty()) viewModel.updateSearchQuery("")
        }
    }

    LaunchedEffect(isHomeSearchExpanded) {
        if (isHomeSearchExpanded) {
            homeSearchFocusRequester.requestFocus()
        }
    }

    var notificationsEnabled by remember {
        mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled())
    }
    var dismissedNotificationBanner by rememberSaveable { mutableStateOf(false) }
    val openNotificationSettings = remember(context) {
        {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                }
            } else {
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.parse("package:${context.packageName}")
                }
            }
            runCatching {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.onFailure {
                runCatching {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.parse("package:${context.packageName}")
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    )
                }
            }
            Unit
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> pomodoroViewModel.onAppBackgrounded(context)
                Lifecycle.Event.ON_RESUME -> {
                    pomodoroViewModel.onAppForegrounded(context)
                    notificationsEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(openPomodoroTabTrigger) {
        if (openPomodoroTabTrigger > 0) {
            navigateToTab(MainNavTab.POMODORO)
        }
    }

    LaunchedEffect(openWidgetQuickAddTrigger) {
        if (openWidgetQuickAddTrigger > lastHandledWidgetQuickAdd) {
            lastHandledWidgetQuickAdd = openWidgetQuickAddTrigger
            editingMemoId = null
            openEditorWithNlp = false
            editorDefaultDeadline = 0L
            editorUseExactSlotTime = false
            isEditorOpen = true
        }
    }

    LaunchedEffect(appPreferences.hasCompletedPermissionGuide) {
        if (!appPreferences.hasCompletedPermissionGuide) {
            if (areAllCorePermissionsReady(context)) {
                onUpdateAppPreferences(appPreferences.copy(hasCompletedPermissionGuide = true))
            } else {
                showPermissionGuide = true
            }
        }
    }

    LaunchedEffect(Unit) {
        DDLNotificationHelper.bannerEvents.collect { msg ->
            activeWeChatBanner = msg
        }
    }

    LaunchedEffect(activeWeChatBanner) {
        if (activeWeChatBanner != null) {
            delay(5000L)
            activeWeChatBanner = null
        }
    }

    val memoSnackbarHostState = remember { SnackbarHostState() }
    val pomodoroSnackbarHostState = remember { SnackbarHostState() }
    val settingsSnackbarHostState = remember { SnackbarHostState() }
    val isSettingsOpenState by rememberUpdatedState(showSettingsSheet)

    LaunchedEffect(Unit) {
        pomodoroViewModel.events.collectLatest { msg ->
            val targetHost = if (isSettingsOpenState) {
                settingsSnackbarHostState
            } else {
                pomodoroSnackbarHostState
            }
            targetHost.currentSnackbarData?.dismiss()
            targetHost.showSnackbar(
                message = msg,
                duration = SnackbarDuration.Short
            )
        }
    }

    val allMemos = (memosState as? UiState.Success)?.data ?: emptyList()
    LaunchedEffect(allMemos) {
        pomodoroViewModel.syncBoundMemoFromList(allMemos)
    }
    LaunchedEffect(pendingFocusMemoId, memosState) {
        val targetId = pendingFocusMemoId ?: return@LaunchedEffect
        val loaded = memosState as? UiState.Success ?: return@LaunchedEffect
        val matched = loaded.data.firstOrNull { it.id == targetId }
        if (matched != null) {
            pomodoroViewModel.bindMemoTask(matched)
        }
        navigateToTab(MainNavTab.POMODORO)
        onConsumePendingFocusMemo()
    }
    LaunchedEffect(pendingOpenMemoId, memosState) {
        val targetId = pendingOpenMemoId ?: return@LaunchedEffect
        val loaded = memosState as? UiState.Success ?: return@LaunchedEffect
        val matched = loaded.data.firstOrNull { it.id == targetId }
        navigateToTab(MainNavTab.HOME)
        if (matched != null) {
            editingMemoId = matched.id
            editorDefaultDeadline = matched.deadlineMillis
            editorUseExactSlotTime = false
            openEditorWithNlp = false
            isEditorOpen = true
        }
        onConsumePendingOpenMemo()
    }
    val editingMemo = remember(allMemos, editingMemoId) {
        editingMemoId?.let { id -> allMemos.firstOrNull { it.id == id } }
    }
    val currentAcademicWeekBadge = remember(currentTimeMillis, academicWeekVersion) {
        com.example.system.CampusAcademicHelper.formatAcademicWeekBadge(context, currentTimeMillis)
    }

    LaunchedEffect(memosState, appPreferences.requireManualCheckForDaily, appPreferences.enableOngoingNotification) {
        val loaded = memosState as? UiState.Success ?: return@LaunchedEffect
        com.example.system.MemoTimeEngine.requireManualCheckForDaily = appPreferences.requireManualCheckForDaily
        viewModel.syncSystemOutputs(context, loaded.data)
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collectLatest { event ->
            val targetHost = if (isSettingsOpenState) {
                settingsSnackbarHostState
            } else {
                memoSnackbarHostState
            }
            targetHost.currentSnackbarData?.dismiss()
            val result = targetHost.showSnackbar(
                message = event.message,
                actionLabel = event.actionLabel,
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed && event.isUndoable) {
                viewModel.undoLastAction(context)
            }
        }
    }

    if (currentTab == MainNavTab.HOME && isHomeSearchExpanded) {
        BackHandler {
            isHomeSearchExpanded = false
            if (searchQuery.isNotEmpty()) viewModel.updateSearchQuery("")
        }
    }

    if (currentTab != MainNavTab.HOME) {
        BackHandler {
            navigateToTab(MainNavTab.HOME)
        }
    }

    val isPomodoroRunning by remember(pomodoroViewModel) {
        pomodoroViewModel.uiState
            .map { it.isRunning }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = false)
    val isFocusImmersiveChromeHidden = currentTab == MainNavTab.POMODORO && isPomodoroRunning

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val widthClass = WidthClass.fromWidth(maxWidth)
        val reducedMotion = com.example.ui.theme.LocalReducedMotion.current
        val openNewMemoEditor = {
            editingMemoId = null
            editorDefaultDeadline = 0L
            editorUseExactSlotTime = false
            isEditorOpen = true
        }
        var showFabQuickTools by remember { mutableStateOf(false) }
        val markFabAiHintSeen = {
            if (!appPreferences.hasSeenFabAiHint) {
                onUpdateAppPreferences(appPreferences.copy(hasSeenFabAiHint = true))
            }
        }
        val hasActiveSnackbar = memoSnackbarHostState.currentSnackbarData != null ||
            pomodoroSnackbarHostState.currentSnackbarData != null
        val showFabTooltip = widthClass.isCompact &&
            currentTab == MainNavTab.HOME &&
            allMemos.isNotEmpty() &&
            !appPreferences.hasSeenFabAiHint &&
            !hasActiveSnackbar &&
            !isFocusImmersiveChromeHidden &&
            !showFabQuickTools &&
            !isEditorOpen &&
            !showSettingsSheet &&
            !showAiAssistantSheet &&
            !showPermissionGuide &&
            !showPaletteDialog &&
            !showWeekCalibrateDialog &&
            !isImmersivePomodoroOpen &&
            !showFocusAnalytics

        LaunchedEffect(showFabTooltip) {
            if (showFabTooltip) {
                delay(3200L)
                markFabAiHintSeen()
            }
        }

        CompositionLocalProvider(LocalWidthClass provides widthClass) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (!isImmersivePomodoroOpen && !showFocusAnalytics) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        AnimatedVisibility(
                            visible = widthClass.useNavigationRail && !isFocusImmersiveChromeHidden,
                            enter = fadeIn(tween(com.example.ui.theme.CampusMotion.duration(220, reducedMotion))),
                            exit = fadeOut(tween(com.example.ui.theme.CampusMotion.duration(180, reducedMotion)))
                        ) {
                            AtelierNavigationRail(
                                currentTab = currentTab,
                                onSelectTab = navigateToTab,
                                onNewMemo = openNewMemoEditor,
                                onOpenAiAssistant = {
                                    markFabAiHintSeen()
                                    openAiAssistant(AiAssistantMode.QUICK_ACTION)
                                }
                            )
                        }

                        Scaffold(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            topBar = {
                                AtelierEditorialHeader(
                                    currentTab = currentTab,
                                    currentAcademicWeekBadge = currentAcademicWeekBadge,
                                    currentTimeMillis = currentTimeMillis,
                                    isHomeSearchExpanded = isHomeSearchExpanded,
                                    searchQuery = searchQuery,
                                    searchFocusRequester = homeSearchFocusRequester,
                                    showSettingsSheet = showSettingsSheet,
                                    pomodoroViewModel = pomodoroViewModel,
                                    onSearchQueryChange = viewModel::updateSearchQuery,
                                    onExpandSearch = { isHomeSearchExpanded = true },
                                    onCancelSearch = {
                                        viewModel.updateSearchQuery("")
                                        isHomeSearchExpanded = false
                                    },
                                    onOpenPalette = { showPaletteDialog = true },
                                    onOpenSettings = { showSettingsSheet = true },
                                    onOpenWeekCalibrate = { showWeekCalibrateDialog = true },
                                    onJumpToPomodoro = { navigateToTab(MainNavTab.POMODORO) },
                                    hideActionCluster = isFocusImmersiveChromeHidden
                                )
                            },
                            bottomBar = {
                                if (widthClass.isCompact) {
                                    AnimatedVisibility(
                                        visible = !isFocusImmersiveChromeHidden,
                                        enter = fadeIn(
                                            tween(com.example.ui.theme.CampusMotion.duration(220, reducedMotion))
                                        ) + expandVertically(expandFrom = Alignment.Bottom),
                                        exit = fadeOut(
                                            tween(com.example.ui.theme.CampusMotion.duration(180, reducedMotion))
                                        ) + shrinkVertically(shrinkTowards = Alignment.Bottom)
                                    ) {
                                        AtelierFloatingDockBar(
                                            currentTab = currentTab,
                                            pomodoroViewModel = pomodoroViewModel,
                                            onSelectTab = navigateToTab,
                                            onNewMemo = openNewMemoEditor,
                                            onOpenAiAssistant = {
                                                markFabAiHintSeen()
                                                openAiAssistant(AiAssistantMode.QUICK_ACTION)
                                            },
                                            onOpenFabQuickTools = {
                                                markFabAiHintSeen()
                                                showFabQuickTools = true
                                            }
                                        )
                                    }
                                }
                            },
                            snackbarHost = {
                                val snackbarBottomPadding = when {
                                    currentTab == MainNavTab.POMODORO && isFocusImmersiveChromeHidden -> 92.dp
                                    currentTab == MainNavTab.POMODORO -> 78.dp
                                    widthClass.isCompact && !isFocusImmersiveChromeHidden -> 12.dp
                                    else -> 16.dp
                                }
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = snackbarBottomPadding)
                                ) {
                                    AtelierSnackbarHost(hostState = pomodoroSnackbarHostState)
                                    AtelierSnackbarHost(hostState = memoSnackbarHostState)
                                }
                            }
                        ) { innerPadding ->
                            Box(
                                contentAlignment = Alignment.TopCenter,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(innerPadding)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .then(
                                            if (widthClass.contentMaxWidth != androidx.compose.ui.unit.Dp.Unspecified) {
                                                Modifier.widthIn(max = widthClass.contentMaxWidth)
                                            } else {
                                                Modifier
                                            }
                                        )
                                ) {
                                    when (val state = memosState) {
                                        is UiState.Loading -> {
                                            Md3LoadingState(message = "正在加载学途备忘...")
                                        }
                                        is UiState.Error -> {
                                            Md3ErrorState(
                                                title = "数据加载失败",
                                                message = state.message
                                            )
                                        }
                    is UiState.Success -> {
                        val reducedMotion = com.example.ui.theme.LocalReducedMotion.current
                        var visitedTabNames by rememberSaveable {
                            mutableStateOf(listOf(MainNavTab.HOME.name))
                        }
                        LaunchedEffect(currentTab) {
                            if (currentTab.name !in visitedTabNames) {
                                visitedTabNames = visitedTabNames + currentTab.name
                            }
                        }
                        val activeVisitedNames = remember(visitedTabNames, currentTab) {
                            if (currentTab.name in visitedTabNames) {
                                visitedTabNames
                            } else {
                                visitedTabNames + currentTab.name
                            }
                        }

                        Box(modifier = Modifier.fillMaxSize()) {
                            MainNavTab.entries.forEach { tab ->
                                if (tab.name in activeVisitedNames) {
                                    key(tab.name) {
                                        val isSelected = tab == currentTab
                                        KeepAliveTabSlot(
                                            isSelected = isSelected,
                                            transitionDirection = tabTransitionDirection,
                                            animateFirstAppear = tab != MainNavTab.HOME,
                                            reducedMotion = reducedMotion
                                        ) {
                                            when (tab) {
                                                MainNavTab.HOME -> {
                                                    HomeTabContainer(
                                                        allMemos = state.data,
                                                        categories = categories,
                                                        searchQuery = searchQuery,
                                                        currentTimeMillis = currentTimeMillis,
                                                        appPreferences = appPreferences,
                                                        viewModel = viewModel,
                                                        context = context,
                                                        onEditMemo = { memo ->
                                                            editingMemoId = memo.id
                                                            editorDefaultDeadline = memo.deadlineMillis
                                                            editorUseExactSlotTime = false
                                                            isEditorOpen = true
                                                        },
                                                        onStartPomodoroForMemo = { memo ->
                                                            pomodoroViewModel.bindMemoTask(memo)
                                                            navigateToTab(MainNavTab.POMODORO)
                                                        },
                                                        onCreateTodayMemo = {
                                                            editingMemoId = null
                                                            editorDefaultDeadline = 0L
                                                            editorUseExactSlotTime = false
                                                            isEditorOpen = true
                                                        },
                                                        showNotificationDeniedBanner = !notificationsEnabled && !dismissedNotificationBanner,
                                                        onOpenNotificationSettings = openNotificationSettings,
                                                        onDismissNotificationBanner = {
                                                            dismissedNotificationBanner = true
                                                        }
                                                    )
                                                }
                                                MainNavTab.CALENDAR -> {
                                                    CalendarTabContainer(
                                                        allMemos = state.data,
                                                        currentTimeMillis = currentTimeMillis,
                                                        academicWeekVersion = academicWeekVersion,
                                                        compactCardMode = appPreferences.compactCardMode,
                                                        viewModel = viewModel,
                                                        context = context,
                                                        onCreateMemoAtDate = { targetDateMillis ->
                                                            editingMemoId = null
                                                            openEditorWithNlp = false
                                                            editorDefaultDeadline = targetDateMillis
                                                            editorUseExactSlotTime = false
                                                            isEditorOpen = true
                                                        },
                                                        onCreateMemoAtSlot = { slotStartMillis ->
                                                            editingMemoId = null
                                                            openEditorWithNlp = false
                                                            editorDefaultDeadline = slotStartMillis
                                                            editorUseExactSlotTime = true
                                                            isEditorOpen = true
                                                        },
                                                        onEditMemo = { memo ->
                                                            editingMemoId = memo.id
                                                            openEditorWithNlp = false
                                                            editorDefaultDeadline = memo.deadlineMillis
                                                            editorUseExactSlotTime = false
                                                            isEditorOpen = true
                                                        },
                                                        onStartPomodoroForMemo = { memo ->
                                                            pomodoroViewModel.bindMemoTask(memo)
                                                            navigateToTab(MainNavTab.POMODORO)
                                                        }
                                                    )
                                                }
                                                MainNavTab.POMODORO -> {
                                                    PomodoroTabContainer(
                                                        viewModel = viewModel,
                                                        pomodoroViewModel = pomodoroViewModel,
                                                        context = context,
                                                        onOpenFocusAnalytics = { showFocusAnalytics = true },
                                                        onEnterImmersiveClock = { isImmersivePomodoroOpen = true }
                                                    )
                                                }
                                                MainNavTab.ASSISTANT -> {
                                                    AssistantTabContainer(
                                                        allMemos = state.data,
                                                        currentTimeMillis = currentTimeMillis,
                                                        academicWeekVersion = academicWeekVersion,
                                                        categories = categories,
                                                        appPreferences = appPreferences,
                                                        viewModel = viewModel,
                                                        pomodoroViewModel = pomodoroViewModel,
                                                        context = context,
                                                        onSwitchToHome = { navigateToTab(MainNavTab.HOME) },
                                                        onSwitchToPomodoro = { navigateToTab(MainNavTab.POMODORO) },
                                                        onOpenMemo = { memo ->
                                                            editingMemoId = memo.id
                                                            editorDefaultDeadline = memo.deadlineMillis
                                                            editorUseExactSlotTime = false
                                                            isEditorOpen = true
                                                        },
                                                        onOpenAiAssistant = { openAiAssistant(AiAssistantMode.PLAN_QA) },
                                                        onOpenNoticeExtract = {
                                                            editingMemoId = null
                                                            openEditorWithNlp = true
                                                            editorDefaultDeadline = 0L
                                                            editorUseExactSlotTime = false
                                                            isEditorOpen = true
                                                        },
                                                        onOpenFocusAnalytics = { showFocusAnalytics = true },
                                                        openStageBreakdownTrigger = openToolboxStageBreakdownTrigger,
                                                        aiConfigRevision = aiAssistantUiState.configRevision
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
                            }
                        }
                    }
                }
            }

            // One-shot M3E discovery tooltip bubble above the '+' FAB
            AnimatedVisibility(
                visible = showFabTooltip,
                enter = fadeIn(tween(if (reducedMotion) 1 else 220)) +
                    slideInVertically(tween(if (reducedMotion) 1 else 220)) { it / 2 },
                exit = fadeOut(tween(if (reducedMotion) 1 else 180)),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 16.dp, bottom = 86.dp)
                    .zIndex(20f)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.inverseSurface,
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { markFabAiHintSeen() }
                        .testTag("fab_ai_hint_tooltip")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "长按 + 或上滑，直呼 AI 与快捷工具",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }

            // Upward-drag '+' quick tools scrim + 3 spring-expanded M3E capsule buttons
            AnimatedVisibility(
                visible = showFabQuickTools,
                enter = fadeIn(tween(if (reducedMotion) 1 else 180)),
                exit = fadeOut(tween(if (reducedMotion) 1 else 140)),
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(30f)
            ) {
                BackHandler { showFabQuickTools = false }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.32f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { showFabQuickTools = false }
                        )
                ) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .navigationBarsPadding()
                            .padding(end = 16.dp, bottom = 88.dp)
                    ) {
                        val capsuleEnter = if (reducedMotion) {
                            fadeIn(tween(1))
                        } else {
                            fadeIn(tween(180)) + scaleIn(
                                initialScale = 0.86f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMedium
                                )
                            )
                        }
                        AnimatedVisibility(visible = showFabQuickTools, enter = capsuleEnter, exit = fadeOut(tween(100))) {
                            Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                FabQuickToolCapsule(
                                    label = "阶段拆解",
                                    icon = Icons.Filled.Timeline,
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                    testTag = "fab_quick_stage_breakdown",
                                    onClick = {
                                        showFabQuickTools = false
                                        navigateToTab(MainNavTab.ASSISTANT)
                                        openToolboxStageBreakdownTrigger += 1
                                    }
                                )
                                FabQuickToolCapsule(
                                    label = "通知提取",
                                    icon = Icons.Outlined.ContentPasteSearch,
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    testTag = "fab_quick_notice_extract",
                                    onClick = {
                                        showFabQuickTools = false
                                        editingMemoId = null
                                        openEditorWithNlp = true
                                        editorDefaultDeadline = 0L
                                        editorUseExactSlotTime = false
                                        isEditorOpen = true
                                    }
                                )
                                FabQuickToolCapsule(
                                    label = "AI 速记",
                                    icon = Icons.Outlined.AutoAwesome,
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    testTag = "fab_quick_ai_note",
                                    onClick = {
                                        showFabQuickTools = false
                                        openAiAssistant(AiAssistantMode.QUICK_ACTION)
                                    }
                                )
                            }
                        }
                    }
                }
            }

        if (isEditorOpen) {
                RichTextMemoEditorSheet(
                    initialMemo = editingMemo,
                    initialDefaultDeadlineMillis = editorDefaultDeadline,
                    useExactInitialTime = editorUseExactSlotTime,
                    defaultReminderOffsetMinutes = appPreferences.defaultReminderOffsetMinutes,
                    defaultReminderMode = appPreferences.defaultReminderMode,
                    defaultShowInCountdown = appPreferences.defaultShowInCountdown,
                    defaultDueHour = appPreferences.defaultDueHour,
                    defaultDueMinute = appPreferences.defaultDueMinute,
                    defaultCategory = appPreferences.defaultCategory,
                    openNoticeExtractInitially = openEditorWithNlp,
                    availableCategories = categories,
                    onAddCustomCategory = viewModel::addCustomCategory,
                    onDeleteCategory = viewModel::deleteCategory,
                    onDismiss = {
                        isEditorOpen = false
                        openEditorWithNlp = false
                        editorUseExactSlotTime = false
                        editingMemoId = null
                    },
                    onSave = { existingId, title, plainContent, styleSpansJson, imageUrisJson, category, isAllDay, startTimeMillis, deadlineMillis, reminderMillis, reminderOffsetMinutes, reminderMode, repeatRule, location, isCompleted, isPinnedToNotification, showInCountdown, priority, estimatedPomodoros ->
                        viewModel.saveMemo(
                            context = context,
                            existingId = existingId,
                            title = title,
                            plainContent = plainContent,
                            styleSpansJson = styleSpansJson,
                            imageUrisJson = imageUrisJson,
                            category = category,
                            isAllDay = isAllDay,
                            startTimeMillis = startTimeMillis,
                            deadlineMillis = deadlineMillis,
                            reminderMillis = reminderMillis,
                            reminderOffsetMinutes = reminderOffsetMinutes,
                            reminderMode = reminderMode,
                            repeatRule = repeatRule,
                            location = location,
                            isCompleted = isCompleted,
                            isPinnedToNotification = isPinnedToNotification,
                            showInCountdown = showInCountdown,
                            priority = priority,
                            estimatedPomodoros = estimatedPomodoros
                        )
                    }
                )
            }

            if (showSettingsSheet) {
                SettingsMenuSheet(
                    allMemos = allMemos,
                    categories = categories,
                    preferences = appPreferences,
                    currentAcademicWeekBadge = currentAcademicWeekBadge,
                    onUpdatePreferences = { updated ->
                        onUpdateAppPreferences(updated)
                    },
                    onOpenWeekCalibrate = {
                        showSettingsSheet = false
                        showWeekCalibrateDialog = true
                    },
                    onOpenPermissionGuide = {
                        showPermissionGuide = true
                    },
                    onExportBackupJson = viewModel::exportBackupJson,
                    onImportBackupJson = { rawJson ->
                        viewModel.importBackupJson(context, rawJson)
                        val reloadedPrefs = AppPreferencesState.load(
                            context.getSharedPreferences("campus_ddl_theme_prefs", Context.MODE_PRIVATE)
                        )
                        if (reloadedPrefs != appPreferences) {
                            onUpdateAppPreferences(reloadedPrefs)
                            com.example.system.MemoAlarmScheduler.scheduleNextDailyPulse(context)
                        }
                    },
                    onClearCompletedMemos = { completedList ->
                        viewModel.clearCompletedMemos(context, completedList)
                    },
                    onRestoreDefaultCategories = viewModel::restoreDefaultCategories,
                    cloudUserEmail = cloudUserEmail,
                    isCloudSyncBusy = isCloudSyncBusy,
                    onSignInCloudAccount = onSignInCloudAccount?.let { signIn ->
                        { signIn(viewModel::showMessage) }
                    },
                    onSignOutCloudAccount = onSignOutCloudAccount?.let { signOut ->
                        { signOut(viewModel::showMessage) }
                    },
                    onShowMessage = viewModel::showMessage,
                    snackbarHostState = settingsSnackbarHostState,
                    onDismiss = {
                        showSettingsSheet = false
                        aiAssistantViewModel.notifyConfigUpdated()
                        onSyncSystemBars()
                    }
                )
            }

            if (showAiAssistantSheet) {
                val aiMemoGateway = remember(viewModel, context) {
                    viewModel.createAiMemoGateway(context)
                }
                val aiExecutionDefaults = remember(
                    appPreferences.defaultCategory,
                    appPreferences.defaultReminderOffsetMinutes,
                    appPreferences.defaultReminderMode,
                    appPreferences.defaultShowInCountdown,
                    appPreferences.defaultDueHour,
                    appPreferences.defaultDueMinute,
                    categories
                ) {
                    AiExecutionDefaults(
                        defaultCategory = com.example.system.ReminderSchedulePolicy.resolveDefaultCategory(
                            savedCategory = appPreferences.defaultCategory,
                            availableCategories = categories
                        ),
                        defaultReminderOffsetMinutes = appPreferences.defaultReminderOffsetMinutes,
                        defaultReminderMode = appPreferences.defaultReminderMode,
                        defaultShowInCountdown = appPreferences.defaultShowInCountdown,
                        defaultDueHour = appPreferences.defaultDueHour,
                        defaultDueMinute = appPreferences.defaultDueMinute
                    )
                }
                AiAssistantBottomSheet(
                    assistantViewModel = aiAssistantViewModel,
                    allMemos = allMemos,
                    categories = categories,
                    focusSessions = pomodoroFocusSessions,
                    currentTimeMillis = currentTimeMillis,
                    executionDefaults = aiExecutionDefaults,
                    memoGateway = aiMemoGateway,
                    onShowMessage = viewModel::showMessage,
                    onOpenOfflineStageBreakdown = {
                        showAiAssistantSheet = false
                        navigateToTab(MainNavTab.ASSISTANT)
                        openToolboxStageBreakdownTrigger += 1
                    },
                    onOpenOfflineNoticeExtract = {
                        showAiAssistantSheet = false
                        editingMemoId = null
                        openEditorWithNlp = true
                        editorDefaultDeadline = 0L
                        editorUseExactSlotTime = false
                        isEditorOpen = true
                    },
                    onStartFocusRequested = { focusRequest ->
                        showAiAssistantSheet = false
                        navigateToTab(MainNavTab.POMODORO)
                        if (focusRequest.openFlipClock) {
                            isImmersivePomodoroOpen = true
                        }
                        onSyncSystemBars()
                    },
                    onOpenMemo = { memo ->
                        showAiAssistantSheet = false
                        editingMemoId = memo.id
                        editorDefaultDeadline = memo.deadlineMillis
                        editorUseExactSlotTime = false
                        isEditorOpen = true
                        onSyncSystemBars()
                    },
                    onFocusMemo = { memo ->
                        showAiAssistantSheet = false
                        pomodoroViewModel.bindMemoTask(memo)
                        navigateToTab(MainNavTab.POMODORO)
                        onSyncSystemBars()
                    },
                    onDismiss = {
                        showAiAssistantSheet = false
                        onSyncSystemBars()
                    }
                )
            }

            pendingExternalCapture?.let { capturePayload ->
                QuickShareDdlExtractSheet(
                    rawSharedText = capturePayload.rawText,
                    sourceLabel = capturePayload.sourceLabel,
                    availableCategories = categories,
                    defaultCategory = appPreferences.defaultCategory,
                    defaultReminderOffsetMinutes = appPreferences.defaultReminderOffsetMinutes,
                    defaultReminderMode = appPreferences.defaultReminderMode,
                    defaultShowInCountdown = appPreferences.defaultShowInCountdown,
                    defaultDueHour = appPreferences.defaultDueHour,
                    defaultDueMinute = appPreferences.defaultDueMinute,
                    onSaveMemo = { title, plainContent, category, startTimeMillis, deadlineMillis, reminderMillis, reminderOffsetMinutes, reminderMode, location, showInCountdown, priority ->
                        viewModel.saveMemo(
                            context = context,
                            existingId = null,
                            title = title,
                            plainContent = plainContent,
                            styleSpansJson = "[]",
                            imageUrisJson = "[]",
                            category = category,
                            isAllDay = false,
                            startTimeMillis = startTimeMillis,
                            deadlineMillis = deadlineMillis,
                            reminderMillis = reminderMillis,
                            reminderOffsetMinutes = reminderOffsetMinutes,
                            reminderMode = reminderMode,
                            repeatRule = "一次性日程",
                            location = location,
                            isCompleted = false,
                            isPinnedToNotification = true,
                            showInCountdown = showInCountdown,
                            priority = priority,
                            estimatedPomodoros = 0
                        )
                    },
                    onFinished = { _ ->
                        onConsumeExternalCapture(capturePayload.returnToCaller)
                        onSyncSystemBars()
                    }
                )
            }

            if (showPermissionGuide) {
                CorePermissionGuideDialog(
                    onFinish = {
                        showPermissionGuide = false
                        notificationsEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
                        if (!appPreferences.hasCompletedPermissionGuide) {
                            onUpdateAppPreferences(appPreferences.copy(hasCompletedPermissionGuide = true))
                        }
                        onSyncSystemBars()
                    }
                )
            }

            if (showPaletteDialog) {
                PalettePickerBottomSheet(
                    currentPalette = currentPalette,
                    isDarkMode = isDarkMode,
                    useDynamicColor = appPreferences.useDynamicColor,
                    customSeedColor = appPreferences.customSeedColor,
                    onSelectPalette = onSelectPalette,
                    onApplyCustomSeedColor = { seedArgb ->
                        onUpdateAppPreferences(
                            appPreferences.copy(
                                selectedPaletteId = CampusPalette.CUSTOM.id,
                                customSeedColor = seedArgb,
                                useDynamicColor = false
                            )
                        )
                    },
                    onToggleDynamicColor = { enabled ->
                        onUpdateAppPreferences(appPreferences.copy(useDynamicColor = enabled))
                    },
                    onToggleDarkMode = onToggleDarkMode,
                    onDismiss = { showPaletteDialog = false }
                )
            }

            if (showWeekCalibrateDialog) {
                val currentWeekNum = com.example.system.CampusAcademicHelper.getAcademicWeekNumber(context, currentTimeMillis)
                AtelierDialog(
                    onDismissRequest = { showWeekCalibrateDialog = false },
                    eyebrow = "第 $currentWeekNum 周",
                    title = "校准当前教学周次",
                    actions = {
                        TextButton(
                            onClick = { showWeekCalibrateDialog = false },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("关闭", style = EmphasizedTypography.labelLarge)
                        }
                    }
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = "当前教学周",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                AnimatedContent(
                                    targetState = currentWeekNum,
                                    transitionSpec = {
                                        if (reducedMotion) {
                                            fadeIn(tween(1)) togetherWith fadeOut(tween(1))
                                        } else {
                                            val dir = if (targetState >= initialState) 1 else -1
                                            (slideInVertically(tween(180)) { dir * it / 2 } + fadeIn(tween(180))) togetherWith
                                                (slideOutVertically(tween(150)) { -dir * it / 2 } + fadeOut(tween(150)))
                                        }
                                    },
                                    label = "week_calibrate_odometer"
                                ) { weekValue ->
                                    Text(
                                        text = "第 $weekValue 周",
                                        style = EmphasizedTypography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                        Text(
                            text = "选择本周对应的学校教学周次，日历与新建备忘将自动换算所有日期的教学周：",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            (1..20).chunked(4).forEach { rowWeeks ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    rowWeeks.forEach { week ->
                                        val selected = week == currentWeekNum
                                        Surface(
                                            shape = MaterialTheme.shapes.small,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                CampusDepth.editorialCardContainer()
                                            },
                                            border = if (selected) {
                                                null
                                            } else {
                                                CampusDepth.hairlineBorder()
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .clip(MaterialTheme.shapes.small)
                                                .clickable {
                                                    com.example.system.CampusAcademicHelper.setCurrentAcademicWeek(
                                                        context = context,
                                                        currentWeekNumber = week,
                                                        nowMillis = currentTimeMillis
                                                    )
                                                    academicWeekVersion++
                                                    DDLAppWidgetProvider.requestWidgetUpdate(context)
                                                    showWeekCalibrateDialog = false
                                                }
                                                .testTag("calibrate_week_$week")
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = "W$week",
                                                    style = ChronoTypography.telemetryPill,
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                    color = if (selected) {
                                                        MaterialTheme.colorScheme.onPrimary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurface
                                                    },
                                                    maxLines = 1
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
        }

        // Isolated Pomodoro Overlays & Dialogs (prevents 1Hz timer ticks from recomposing MainScreen/Tabs)
        val reducedMotionOverlay = com.example.ui.theme.LocalReducedMotion.current
        PomodoroOverlaysHost(
            allMemos = allMemos,
            viewModel = viewModel,
            pomodoroViewModel = pomodoroViewModel,
            context = context,
            showFocusAnalytics = showFocusAnalytics,
            isImmersivePomodoroOpen = isImmersivePomodoroOpen,
            reducedMotion = reducedMotionOverlay,
            onDismissFocusAnalytics = { showFocusAnalytics = false },
            onExitImmersiveClock = { isImmersivePomodoroOpen = false }
        )

        // WeChat-style Top Floating Message Pop-up Banner Overlay
        AnimatedVisibility(
            visible = activeWeChatBanner != null,
            enter = slideInVertically(
                animationSpec = tween(
                    com.example.ui.theme.CampusMotion.duration(com.example.ui.theme.CampusMotion.Panel, reducedMotionOverlay),
                    easing = com.example.ui.theme.CampusMotion.EaseOutCubic
                ),
                initialOffsetY = { -it }
            ) + fadeIn(tween(com.example.ui.theme.CampusMotion.duration(com.example.ui.theme.CampusMotion.Standard, reducedMotionOverlay))),
            exit = slideOutVertically(
                animationSpec = tween(
                    com.example.ui.theme.CampusMotion.duration(com.example.ui.theme.CampusMotion.Standard, reducedMotionOverlay),
                    easing = com.example.ui.theme.CampusMotion.EaseInQuick
                ),
                targetOffsetY = { -it }
            ) + fadeOut(tween(com.example.ui.theme.CampusMotion.duration(com.example.ui.theme.CampusMotion.Micro, reducedMotionOverlay))),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(atelierTopBarWindowInsets())
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            activeWeChatBanner?.let { banner ->
                WeChatStyleMessagePopupBanner(
                    banner = banner,
                    onClick = {
                        val matched = allMemos.firstOrNull { it.id == banner.id }
                        activeWeChatBanner = null
                        if (matched != null) {
                            editingMemoId = matched.id
                            editorDefaultDeadline = matched.deadlineMillis
                            isEditorOpen = true
                        }
                    },
                    onDismiss = { activeWeChatBanner = null }
                )
            }
        }
        }
    }
}

@Composable
private fun WeChatStyleMessagePopupBanner(
    banner: WeChatBannerMessage,
    onClick: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = CampusDepth.hairlineBorder(emphasis = true),
        shadowElevation = CampusDepth.floatingShadowElevation(),
        tonalElevation = 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 560.dp)
            .testTag("wechat_style_popup_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = CampusDepth.hairlineBorder(
                    highlightColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                ),
                modifier = Modifier.size(42.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_launcher_foreground_art),
                    contentDescription = stringResource(id = R.string.app_name),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(2.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = banner.title,
                    style = EmphasizedTypography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = banner.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "关闭弹窗",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

/**
 * Chrono-Paper Atelier floating SnackbarHost with crisp hairline rim, high-contrast paper card face,
 * and 48.dp pill action button for instant "撤销" undo affordances.
 */
@Composable
internal fun AtelierSnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier
) {
    val isDark = CampusDepth.isDarkTheme()
    SnackbarHost(
        hostState = hostState,
        modifier = modifier
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .widthIn(max = 520.dp)
    ) { snackbarData ->
        Surface(
            shape = CampusShapeTokens.largeIncreased,
            color = if (isDark) {
                MaterialTheme.colorScheme.surfaceContainerHighest
            } else {
                MaterialTheme.colorScheme.inverseSurface
            },
            contentColor = if (isDark) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.inverseOnSurface
            },
            border = if (isDark) {
                BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f))
            } else {
                null
            },
            shadowElevation = CampusDepth.floatingShadowElevation(),
            tonalElevation = 0.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("atelier_snackbar")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = 16.dp,
                        end = if (snackbarData.visuals.actionLabel != null) 8.dp else 16.dp,
                        top = 10.dp,
                        bottom = 10.dp
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = snackbarData.visuals.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isDark) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.inverseOnSurface
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                snackbarData.visuals.actionLabel?.let { actionLabel ->
                    Spacer(modifier = Modifier.width(10.dp))
                    TextButton(
                        onClick = { snackbarData.performAction() },
                        shape = CampusShapeTokens.pill,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("atelier_snackbar_action_btn")
                    ) {
                        Text(
                            text = actionLabel,
                            style = EmphasizedTypography.labelLarge,
                            color = if (isDark) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.inversePrimary
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FabQuickToolCapsule(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    containerColor: Color,
    contentColor: Color,
    testTag: String,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
        shadowElevation = 3.dp,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .atelierPressScale(interactionSource = interactionSource, pressedScale = 0.96f)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.foundation.LocalIndication.current,
                onClick = onClick
            )
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = EmphasizedTypography.labelLarge,
                color = contentColor
            )
        }
    }
}

