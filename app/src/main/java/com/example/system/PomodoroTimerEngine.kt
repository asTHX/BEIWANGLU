package com.example.system

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.os.SystemClock
import android.provider.OpenableColumns
import androidx.compose.runtime.Immutable
import com.example.data.local.room.CampusDdlDatabase
import com.example.data.local.room.FocusSessionEntity
import com.example.data.model.MemoItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class PomodoroTimerMode(val label: String) {
    COUNTDOWN("倒计时"),
    STOPWATCH("正计时 · 心流")
}

enum class PomodoroPhase(
    val label: String,
    val shortLabel: String,
    val defaultSeconds: Int,
    val isBreak: Boolean
) {
    FOCUS_25("标准专注 25m", "25m", 25 * 60, false),
    DEEP_45("深度自习 45m", "45m", 45 * 60, false),
    CUSTOM("自定义专注", "自定义", 25 * 60, false),
    SHORT_BREAK("短休息 5m", "短休息 5m", 5 * 60, true),
    LONG_BREAK("长休息 15m", "长休息 15m", 15 * 60, true)
}

@Immutable
data class FocusSessionRecord(
    val id: String = UUID.randomUUID().toString(),
    val taskTitle: String,
    val category: String,
    val durationMinutes: Int,
    val completedTimeStr: String,
    val modeLabel: String = "番茄倒计时",
    val isAbandoned: Boolean = false,
    val abandonReason: String = "",
    val reflectionNote: String = "",
    val distractionCount: Int = 0,
    val boundMemoId: String = "",
    val startTimeMillis: Long = 0L,
    val endTimeMillis: Long = 0L
)

@Immutable
data class DistractionAlert(
    val awaySeconds: Int,
    val totalSessionDistractions: Int
)

@Immutable
data class CompletedSessionSummary(
    val recordId: String,
    val focusedMinutes: Int,
    val modeLabel: String,
    val boundMemo: MemoItem?,
    val updatedMemoTotalMinutes: Int,
    val distractionCount: Int,
    val autoBreakStarted: Boolean,
    val nextBreakLabel: String?
)

@Immutable
data class PomodoroEngineState(
    val timerMode: PomodoroTimerMode = PomodoroTimerMode.COUNTDOWN,
    val currentPhase: PomodoroPhase = PomodoroPhase.FOCUS_25,
    val customFocusMinutes: Int = 25,
    val totalSeconds: Int = PomodoroPhase.FOCUS_25.defaultSeconds,
    val remainingSeconds: Int = PomodoroPhase.FOCUS_25.defaultSeconds,
    val elapsedSeconds: Int = 0,
    val isRunning: Boolean = false,
    val isSessionActive: Boolean = false,
    val autoStartBreak: Boolean = true,
    val strictModeEnabled: Boolean = false,
    val currentSessionDistractions: Int = 0,
    val pendingDistractionAlert: DistractionAlert? = null,
    val pendingSessionSummary: CompletedSessionSummary? = null,
    val ambientEnabled: Boolean = false,
    val ambientPreset: AmbientSoundPreset = AmbientSoundPreset.WARM_DEEP_RAIN,
    val ambientVolume: Float = 0.65f,
    val importedAudioTracks: List<ImportedAmbientTrack> = emptyList(),
    val selectedLocalAudioId: String? = null,
    val syncAmbientWithTimer: Boolean = true,
    val cycleCompletedCount: Int = 0,
    val cyclesPerLongBreak: Int = 4,
    val boundMemo: MemoItem? = null,
    val completedPomodoros: Int = 0,
    val totalFocusMinutes: Int = 0,
    val sessionHistory: List<FocusSessionRecord> = emptyList(),
    val allFocusSessions: List<FocusSessionEntity> = emptyList()
) {
    val isBreakActive: Boolean
        get() = timerMode == PomodoroTimerMode.COUNTDOWN && currentPhase.isBreak

    val displaySeconds: Int
        get() = if (timerMode == PomodoroTimerMode.COUNTDOWN) remainingSeconds else elapsedSeconds

    val selectedLocalTrack: ImportedAmbientTrack?
        get() = selectedLocalAudioId?.let { id -> importedAudioTracks.firstOrNull { it.id == id } }

    val selectedAmbience: String
        get() = selectedLocalTrack?.title ?: ambientPreset.label

    val hasElapsedFocusProgress: Boolean
        get() {
            if (isBreakActive || !isSessionActive) return false
            return if (timerMode == PomodoroTimerMode.COUNTDOWN) {
                isRunning || remainingSeconds < totalSeconds
            } else {
                isRunning || elapsedSeconds > 0
            }
        }

    fun formattedDisplayTime(): String {
        val secs = displaySeconds.coerceAtLeast(0)
        return if (timerMode == PomodoroTimerMode.STOPWATCH && secs >= 3600) {
            val h = secs / 3600
            val m = (secs % 3600) / 60
            val s = secs % 60
            "%02d:%02d:%02d".format(h, m, s)
        } else {
            val m = secs / 60
            val s = secs % 60
            "%02d:%02d".format(m, s)
        }
    }
}

/**
 * Process-wide single-source-of-truth Pomodoro & Flow timer kernel backed by Room (`focus_sessions`).
 *
 * Uses [SystemClock.elapsedRealtime] exclusively for all elapsed/remaining deltas so
 * switching to the background, locking the screen, or Doze throttling never causes timer drift.
 */
object PomodoroTimerEngine {
    const val STATUS_COMPLETED = "COMPLETED"
    const val STATUS_EARLY_FINISHED = "EARLY_FINISHED"
    const val STATUS_ABANDONED = "ABANDONED"
    const val MODE_COUNTDOWN = "COUNTDOWN"
    const val MODE_STOPWATCH = "STOPWATCH"
    const val MODE_MANUAL = "MANUAL"

    private const val PREFS_NAME = "campus_ddl_pomodoro_stats"
    private const val KEY_STATS_DATE = "stats_date"
    private const val KEY_CYCLE_COUNT = "cycle_completed_count"
    private const val KEY_AUTO_START_BREAK = "pref_auto_start_break"
    private const val KEY_STRICT_MODE = "pref_strict_mode"
    private const val KEY_CUSTOM_MINUTES = "pref_custom_focus_minutes"
    private const val KEY_AMBIENT_PRESET = "pref_ambient_preset"
    private const val KEY_AMBIENT_VOLUME = "pref_ambient_volume"
    private const val KEY_LOCAL_AUDIO_TRACKS_JSON = "pref_local_audio_tracks_json"
    private const val KEY_SELECTED_LOCAL_AUDIO_ID = "pref_selected_local_audio_id"
    private const val KEY_SYNC_AMBIENT_WITH_TIMER = "pref_sync_ambient_with_timer"
    private const val KEY_LEGACY_HISTORY_JSON = "today_session_history_json"
    private const val KEY_ROOM_FOCUS_MIGRATED = "room_focus_sessions_migrated_v1"

    private const val MIN_CUSTOM_MINUTES = 5
    private const val MAX_CUSTOM_MINUTES = 120
    private const val CYCLES_PER_LONG_BREAK = 4
    private const val STRICT_MODE_THRESHOLD_MS = 5_000L

    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(PomodoroEngineState())
    val state: StateFlow<PomodoroEngineState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private val _memoFocusAccumulated = MutableSharedFlow<Pair<String, Int>>(extraBufferCapacity = 8)
    val memoFocusAccumulated: SharedFlow<Pair<String, Int>> = _memoFocusAccumulated.asSharedFlow()

    private var tickerJob: Job? = null
    private var roomObserverJob: Job? = null
    private var statsLoaded = false
    private var preferredFocusMinutes: Int = 25
    private var lastSelectedFocusPhase: PomodoroPhase = PomodoroPhase.FOCUS_25

    // Anti-drift monotonic anchors via SystemClock.elapsedRealtime()
    private var countdownTargetElapsedRealtimeMs: Long = 0L
    private var pausedCountdownRemainingMs: Long = PomodoroPhase.FOCUS_25.defaultSeconds * 1000L
    private var stopwatchStartElapsedRealtimeMs: Long = 0L
    private var pausedStopwatchElapsedMs: Long = 0L

    // Wall-clock start timestamp for Room session logging
    private var currentSessionStartWallMillis: Long = 0L

    // Strict mode background exit tracker
    private var strictBackgroundedAtElapsedMs: Long = 0L

    // Remembers whether ambient sound was paused automatically when the Pomodoro timer paused
    private var pausedAmbientByTimer: Boolean = false

    fun loadStatsIfNeeded(context: Context) {
        if (statsLoaded) return
        statsLoaded = true
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).format(Date())
        val savedDay = prefs.getString(KEY_STATS_DATE, "")

        val savedAutoBreak = prefs.getBoolean(KEY_AUTO_START_BREAK, true)
        val savedStrictMode = prefs.getBoolean(KEY_STRICT_MODE, false)
        val savedCustomMins = prefs.getInt(KEY_CUSTOM_MINUTES, 25)
            .coerceIn(MIN_CUSTOM_MINUTES, MAX_CUSTOM_MINUTES)
        val savedPreset = AmbientSoundPreset.fromId(prefs.getString(KEY_AMBIENT_PRESET, null))
        val savedVolume = prefs.getFloat(KEY_AMBIENT_VOLUME, 0.65f).coerceIn(0f, 1f)
        val savedTracks = parseLocalTracksJson(prefs.getString(KEY_LOCAL_AUDIO_TRACKS_JSON, "[]").orEmpty())
        val rawSelectedLocalId = prefs.getString(KEY_SELECTED_LOCAL_AUDIO_ID, null)
        val validLocalId = rawSelectedLocalId?.takeIf { id -> savedTracks.any { it.id == id } }
        val savedSyncWithTimer = prefs.getBoolean(KEY_SYNC_AMBIENT_WITH_TIMER, true)
        val cycleCount = if (savedDay == todayKey) {
            prefs.getInt(KEY_CYCLE_COUNT, 0).coerceIn(0, CYCLES_PER_LONG_BREAK)
        } else {
            prefs.edit()
                .putString(KEY_STATS_DATE, todayKey)
                .putInt(KEY_CYCLE_COUNT, 0)
                .apply()
            0
        }

        AmbientNoiseSynthesizer.setPreset(savedPreset)
        PomodoroAmbientAudioController.setVolume(savedVolume)

        _state.update {
            it.copy(
                autoStartBreak = savedAutoBreak,
                strictModeEnabled = savedStrictMode,
                customFocusMinutes = savedCustomMins,
                ambientPreset = savedPreset,
                ambientVolume = savedVolume,
                importedAudioTracks = savedTracks,
                selectedLocalAudioId = validLocalId,
                syncAmbientWithTimer = savedSyncWithTimer,
                ambientEnabled = PomodoroAmbientAudioController.isPlaying(),
                cycleCompletedCount = cycleCount
            )
        }

        startObservingRoomFocusSessions(appContext, prefs)
    }

    private fun startObservingRoomFocusSessions(appContext: Context, prefs: android.content.SharedPreferences) {
        if (roomObserverJob?.isActive == true) return
        val dao = CampusDdlDatabase.getInstance(appContext).campusDdlDao()

        roomObserverJob = engineScope.launch {
            // One-time lossless migration from legacy SharedPreferences session list into Room
            if (!prefs.getBoolean(KEY_ROOM_FOCUS_MIGRATED, false)) {
                launch(Dispatchers.IO) {
                    val legacyRaw = prefs.getString(KEY_LEGACY_HISTORY_JSON, "[]").orEmpty()
                    val legacyEntities = parseLegacyPrefsToEntities(legacyRaw)
                    if (legacyEntities.isNotEmpty()) {
                        val existingIds = dao.getAllFocusSessionsSnapshot().map { it.id }.toSet()
                        val toInsert = legacyEntities.filterNot { it.id in existingIds }
                        if (toInsert.isNotEmpty()) {
                            dao.upsertFocusSessions(toInsert)
                        }
                    }
                    prefs.edit().putBoolean(KEY_ROOM_FOCUS_MIGRATED, true).apply()
                }
            }

            dao.observeAllFocusSessions().collect { allEntities ->
                val (todayStart, todayEnd) = dayRangeMillis(System.currentTimeMillis())
                val todayEntities = allEntities.filter { it.endTimeMillis in todayStart until todayEnd }
                val todayFullCompleted = todayEntities.filter {
                    it.status == STATUS_COMPLETED && (it.plannedMinutes <= 0 || it.actualMinutes >= it.plannedMinutes)
                }
                val todayEffectiveFocus = todayEntities.filter {
                    it.status == STATUS_COMPLETED || it.status == STATUS_EARLY_FINISHED
                }

                _state.update {
                    it.copy(
                        allFocusSessions = allEntities,
                        completedPomodoros = todayFullCompleted.size,
                        totalFocusMinutes = todayEffectiveFocus.sumOf { s -> s.actualMinutes.coerceAtLeast(0) },
                        sessionHistory = todayEntities.map { entity -> entity.toRecord() }
                    )
                }
            }
        }
    }

    fun applyPreferredFocusMinutes(minutes: Int) {
        val safeMinutes = minutes.coerceIn(MIN_CUSTOM_MINUTES, MAX_CUSTOM_MINUTES)
        preferredFocusMinutes = safeMinutes
        val current = _state.value
        if (current.isRunning || current.isSessionActive || current.isBreakActive) return
        if (current.timerMode == PomodoroTimerMode.COUNTDOWN && current.currentPhase == PomodoroPhase.FOCUS_25) {
            val resolvedPhase = when (safeMinutes) {
                25 -> PomodoroPhase.FOCUS_25
                45 -> PomodoroPhase.DEEP_45
                else -> PomodoroPhase.CUSTOM
            }
            lastSelectedFocusPhase = resolvedPhase
            val secs = safeMinutes * 60
            pausedCountdownRemainingMs = secs * 1000L
            _state.update {
                it.copy(
                    currentPhase = resolvedPhase,
                    customFocusMinutes = safeMinutes,
                    totalSeconds = secs,
                    remainingSeconds = secs
                )
            }
        }
    }

    fun setTimerMode(context: Context, mode: PomodoroTimerMode) {
        val current = _state.value
        if (current.timerMode == mode) return
        if (current.isSessionActive) {
            _events.tryEmit("请先结束或放弃当前计时后再切换模式")
            return
        }
        val appContext = context.applicationContext
        stopInternal(appContext, stopService = true)
        strictBackgroundedAtElapsedMs = 0L
        currentSessionStartWallMillis = 0L

        if (mode == PomodoroTimerMode.STOPWATCH) {
            pausedStopwatchElapsedMs = 0L
            _state.update {
                it.copy(
                    timerMode = PomodoroTimerMode.STOPWATCH,
                    currentPhase = lastSelectedFocusPhase,
                    elapsedSeconds = 0,
                    isRunning = false,
                    isSessionActive = false,
                    currentSessionDistractions = 0
                )
            }
        } else {
            val focusPhase = lastSelectedFocusPhase
            val secs = resolvePhaseSeconds(focusPhase, _state.value.customFocusMinutes)
            pausedCountdownRemainingMs = secs * 1000L
            _state.update {
                it.copy(
                    timerMode = PomodoroTimerMode.COUNTDOWN,
                    currentPhase = focusPhase,
                    totalSeconds = secs,
                    remainingSeconds = secs,
                    elapsedSeconds = 0,
                    isRunning = false,
                    isSessionActive = false,
                    currentSessionDistractions = 0
                )
            }
        }
    }

    fun selectPhase(context: Context, phase: PomodoroPhase) {
        val appContext = context.applicationContext
        stopInternal(appContext, stopService = true)
        strictBackgroundedAtElapsedMs = 0L
        currentSessionStartWallMillis = 0L

        if (!phase.isBreak) {
            lastSelectedFocusPhase = phase
        }
        val customMins = when (phase) {
            PomodoroPhase.FOCUS_25 -> 25
            PomodoroPhase.DEEP_45 -> 45
            PomodoroPhase.CUSTOM -> _state.value.customFocusMinutes
            else -> _state.value.customFocusMinutes
        }
        val secs = resolvePhaseSeconds(phase, customMins)
        pausedCountdownRemainingMs = secs * 1000L
        _state.update {
            it.copy(
                timerMode = PomodoroTimerMode.COUNTDOWN,
                currentPhase = phase,
                customFocusMinutes = customMins,
                totalSeconds = secs,
                remainingSeconds = secs,
                elapsedSeconds = 0,
                isRunning = false,
                isSessionActive = false,
                currentSessionDistractions = 0
            )
        }
    }

    fun setCustomFocusMinutes(context: Context, minutes: Int) {
        val safeMins = minutes.coerceIn(MIN_CUSTOM_MINUTES, MAX_CUSTOM_MINUTES)
        val appContext = context.applicationContext
        stopInternal(appContext, stopService = true)
        strictBackgroundedAtElapsedMs = 0L
        currentSessionStartWallMillis = 0L

        val resolvedPhase = when (safeMins) {
            25 -> PomodoroPhase.FOCUS_25
            45 -> PomodoroPhase.DEEP_45
            else -> PomodoroPhase.CUSTOM
        }
        lastSelectedFocusPhase = resolvedPhase
        val secs = safeMins * 60
        pausedCountdownRemainingMs = secs * 1000L

        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_CUSTOM_MINUTES, safeMins)
            .apply()

        _state.update {
            it.copy(
                timerMode = PomodoroTimerMode.COUNTDOWN,
                currentPhase = resolvedPhase,
                customFocusMinutes = safeMins,
                totalSeconds = secs,
                remainingSeconds = secs,
                elapsedSeconds = 0,
                isRunning = false,
                isSessionActive = false,
                currentSessionDistractions = 0
            )
        }
    }

    fun setAutoStartBreak(context: Context, enabled: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUTO_START_BREAK, enabled)
            .apply()
        _state.update { it.copy(autoStartBreak = enabled) }
    }

    fun setStrictMode(context: Context, enabled: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_STRICT_MODE, enabled)
            .apply()
        if (!enabled) {
            strictBackgroundedAtElapsedMs = 0L
        }
        _state.update { it.copy(strictModeEnabled = enabled) }
    }

    fun setAmbientEnabled(context: Context, enabled: Boolean) {
        val appContext = context.applicationContext
        val current = _state.value
        if (enabled) {
            pausedAmbientByTimer = false
            startActiveAmbientSelection(appContext, current)
        } else {
            pausedAmbientByTimer = false
            PomodoroAmbientAudioController.stopAll()
            _state.update { it.copy(ambientEnabled = false) }
        }
    }

    fun selectAmbientPreset(context: Context, preset: AmbientSoundPreset, autoPlay: Boolean = true) {
        val appContext = context.applicationContext
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_AMBIENT_PRESET, preset.id)
            .remove(KEY_SELECTED_LOCAL_AUDIO_ID)
            .apply()

        pausedAmbientByTimer = false
        val shouldPlay = autoPlay || _state.value.ambientEnabled
        _state.update {
            it.copy(
                ambientPreset = preset,
                selectedLocalAudioId = null,
                ambientEnabled = shouldPlay
            )
        }
        if (shouldPlay) {
            PomodoroAmbientAudioController.startBuiltIn(appContext, preset, _state.value.ambientVolume)
        } else {
            AmbientNoiseSynthesizer.setPreset(preset)
        }
    }

    fun importLocalAudioTrack(context: Context, uri: Uri) {
        val appContext = context.applicationContext
        runCatching {
            appContext.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }

        val uriStr = uri.toString()
        val existing = _state.value.importedAudioTracks.firstOrNull { it.uriString == uriStr }
        if (existing != null) {
            selectLocalAudioTrack(appContext, existing.id, autoPlay = true)
            _events.tryEmit("已切换至「${existing.title}」")
            return
        }

        val displayTitle = resolveAudioDisplayName(appContext, uri)
        val newTrack = ImportedAmbientTrack(
            id = UUID.randomUUID().toString(),
            uriString = uriStr,
            title = displayTitle,
            addedAtMillis = System.currentTimeMillis()
        )

        val updatedList = listOf(newTrack) + _state.value.importedAudioTracks
        persistLocalTracks(appContext, updatedList, newTrack.id)
        pausedAmbientByTimer = false

        _state.update {
            it.copy(
                importedAudioTracks = updatedList,
                selectedLocalAudioId = newTrack.id,
                ambientEnabled = true
            )
        }
        startLocalTrackPlayback(appContext, newTrack, _state.value.ambientVolume)
        _events.tryEmit("已导入本地音频「${newTrack.title}」")
    }

    fun selectLocalAudioTrack(context: Context, trackId: String, autoPlay: Boolean = true) {
        val appContext = context.applicationContext
        val track = _state.value.importedAudioTracks.firstOrNull { it.id == trackId } ?: return
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SELECTED_LOCAL_AUDIO_ID, track.id)
            .apply()

        pausedAmbientByTimer = false
        val shouldPlay = autoPlay || _state.value.ambientEnabled
        _state.update {
            it.copy(
                selectedLocalAudioId = track.id,
                ambientEnabled = shouldPlay
            )
        }
        if (shouldPlay) {
            startLocalTrackPlayback(appContext, track, _state.value.ambientVolume)
        }
    }

    fun renameLocalAudioTrack(context: Context, trackId: String, newTitle: String) {
        val cleanTitle = newTitle.trim().take(48)
        if (cleanTitle.isEmpty()) return
        val appContext = context.applicationContext
        val updatedList = _state.value.importedAudioTracks.map {
            if (it.id == trackId) it.copy(title = cleanTitle) else it
        }
        persistLocalTracks(appContext, updatedList, _state.value.selectedLocalAudioId)
        _state.update { it.copy(importedAudioTracks = updatedList) }
        _events.tryEmit("已重命名为「$cleanTitle」")
    }

    fun deleteLocalAudioTrack(context: Context, trackId: String) {
        val appContext = context.applicationContext
        val current = _state.value
        val removed = current.importedAudioTracks.firstOrNull { it.id == trackId } ?: return
        val updatedList = current.importedAudioTracks.filterNot { it.id == trackId }
        val wasSelected = current.selectedLocalAudioId == trackId
        val nextSelectedLocalId = if (wasSelected) null else current.selectedLocalAudioId

        if (wasSelected && current.ambientEnabled) {
            PomodoroAmbientAudioController.stopAll()
            pausedAmbientByTimer = false
        }
        runCatching {
            appContext.contentResolver.releasePersistableUriPermission(
                Uri.parse(removed.uriString),
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }

        persistLocalTracks(appContext, updatedList, nextSelectedLocalId)
        _state.update {
            it.copy(
                importedAudioTracks = updatedList,
                selectedLocalAudioId = nextSelectedLocalId,
                ambientEnabled = if (wasSelected) false else it.ambientEnabled
            )
        }
        _events.tryEmit("已移除「${removed.title}」")
    }

    fun setSyncAmbientWithTimer(context: Context, enabled: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SYNC_AMBIENT_WITH_TIMER, enabled)
            .apply()
        if (!enabled) {
            pausedAmbientByTimer = false
        }
        _state.update { it.copy(syncAmbientWithTimer = enabled) }
    }

    fun setAmbientVolume(context: Context, volume: Float) {
        val safe = volume.coerceIn(0f, 1f)
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putFloat(KEY_AMBIENT_VOLUME, safe)
            .apply()
        PomodoroAmbientAudioController.setVolume(safe)
        _state.update { it.copy(ambientVolume = safe) }
    }

    private fun startActiveAmbientSelection(appContext: Context, stateSnapshot: PomodoroEngineState) {
        val localTrack = stateSnapshot.selectedLocalTrack
        if (localTrack != null) {
            _state.update { it.copy(ambientEnabled = true) }
            startLocalTrackPlayback(appContext, localTrack, stateSnapshot.ambientVolume)
        } else {
            _state.update { it.copy(ambientEnabled = true) }
            PomodoroAmbientAudioController.startBuiltIn(appContext, stateSnapshot.ambientPreset, stateSnapshot.ambientVolume)
        }
    }

    private fun startLocalTrackPlayback(
        appContext: Context,
        track: ImportedAmbientTrack,
        volume: Float
    ) {
        PomodoroAmbientAudioController.startLocalAudio(
            context = appContext,
            uriString = track.uriString,
            volume = volume,
            onError = { msg ->
                _state.update { it.copy(ambientEnabled = false) }
                _events.tryEmit(msg)
            }
        )
    }

    fun bindMemoTask(memo: MemoItem?) {
        _state.update { it.copy(boundMemo = memo) }
    }

    fun syncBoundMemoFromList(allMemos: List<MemoItem>) {
        val currentBound = _state.value.boundMemo ?: return
        val refreshed = allMemos.firstOrNull { it.id == currentBound.id }
        if (refreshed != null && refreshed != currentBound) {
            _state.update { it.copy(boundMemo = refreshed) }
        }
    }

    fun toggleStartPause(context: Context) {
        val appContext = context.applicationContext
        if (_state.value.isRunning) {
            pauseTimer(appContext)
        } else {
            startOrResumeTimer(appContext)
        }
    }

    fun startOrResumeTimer(context: Context) {
        val appContext = context.applicationContext
        val current = _state.value
        if (current.isRunning) return

        val nowElapsed = SystemClock.elapsedRealtime()
        val isFreshSession = !current.isSessionActive
        if (isFreshSession || currentSessionStartWallMillis <= 0L) {
            currentSessionStartWallMillis = System.currentTimeMillis()
        }

        if (current.timerMode == PomodoroTimerMode.COUNTDOWN) {
            if (pausedCountdownRemainingMs <= 0L) {
                pausedCountdownRemainingMs = current.totalSeconds * 1000L
            }
            countdownTargetElapsedRealtimeMs = nowElapsed + pausedCountdownRemainingMs
            val remainingSecs = ((pausedCountdownRemainingMs + 999L) / 1000L).toInt()
            _state.update {
                it.copy(
                    remainingSeconds = remainingSecs,
                    isRunning = true,
                    isSessionActive = true,
                    currentSessionDistractions = if (isFreshSession) 0 else it.currentSessionDistractions
                )
            }
        } else {
            stopwatchStartElapsedRealtimeMs = nowElapsed - pausedStopwatchElapsedMs
            val elapsedSecs = (pausedStopwatchElapsedMs / 1000L).toInt()
            _state.update {
                it.copy(
                    elapsedSeconds = elapsedSecs,
                    isRunning = true,
                    isSessionActive = true,
                    currentSessionDistractions = if (isFreshSession) 0 else it.currentSessionDistractions
                )
            }
        }

        PomodoroForegroundService.startOrUpdate(appContext)
        startTickerLoop(appContext)

        // Sync ambient audio playback when resuming or starting focus
        if (!current.isBreakActive && current.syncAmbientWithTimer && pausedAmbientByTimer) {
            pausedAmbientByTimer = false
            startActiveAmbientSelection(appContext, _state.value)
        }
    }

    fun pauseTimer(context: Context) {
        val appContext = context.applicationContext
        val current = _state.value
        if (!current.isRunning) return

        val nowElapsed = SystemClock.elapsedRealtime()
        tickerJob?.cancel()
        tickerJob = null
        strictBackgroundedAtElapsedMs = 0L

        if (current.timerMode == PomodoroTimerMode.COUNTDOWN) {
            pausedCountdownRemainingMs = (countdownTargetElapsedRealtimeMs - nowElapsed).coerceAtLeast(0L)
            val remainingSecs = ((pausedCountdownRemainingMs + 999L) / 1000L).toInt()
            _state.update {
                it.copy(
                    remainingSeconds = remainingSecs,
                    isRunning = false,
                    isSessionActive = true
                )
            }
        } else {
            pausedStopwatchElapsedMs = (nowElapsed - stopwatchStartElapsedRealtimeMs).coerceAtLeast(0L)
            val elapsedSecs = (pausedStopwatchElapsedMs / 1000L).toInt()
            _state.update {
                it.copy(
                    elapsedSeconds = elapsedSecs,
                    isRunning = false,
                    isSessionActive = true
                )
            }
        }

        if (current.syncAmbientWithTimer && current.ambientEnabled) {
            pausedAmbientByTimer = true
            PomodoroAmbientAudioController.stopAll()
            _state.update { it.copy(ambientEnabled = false) }
        }

        PomodoroForegroundService.startOrUpdate(appContext)
    }

    fun resetTimer(context: Context) {
        val appContext = context.applicationContext
        stopInternal(appContext, stopService = true)
        strictBackgroundedAtElapsedMs = 0L
        currentSessionStartWallMillis = 0L
        val current = _state.value
        if (current.timerMode == PomodoroTimerMode.COUNTDOWN) {
            pausedCountdownRemainingMs = current.totalSeconds * 1000L
            _state.update {
                it.copy(
                    remainingSeconds = it.totalSeconds,
                    elapsedSeconds = 0,
                    isRunning = false,
                    isSessionActive = false,
                    currentSessionDistractions = 0
                )
            }
        } else {
            pausedStopwatchElapsedMs = 0L
            _state.update {
                it.copy(
                    elapsedSeconds = 0,
                    isRunning = false,
                    isSessionActive = false,
                    currentSessionDistractions = 0
                )
            }
        }
    }

    fun abandonFocusWithReason(context: Context, reason: String) {
        val appContext = context.applicationContext
        val current = _state.value
        val cleanReason = reason.trim().take(60).ifEmpty { "主动放弃" }

        val elapsedSecs = if (current.timerMode == PomodoroTimerMode.COUNTDOWN) {
            val remainingMs = if (current.isRunning) {
                (countdownTargetElapsedRealtimeMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
            } else {
                pausedCountdownRemainingMs
            }
            (current.totalSeconds - ((remainingMs + 999L) / 1000L).toInt()).coerceAtLeast(0)
        } else {
            val elapsedMs = if (current.isRunning) {
                (SystemClock.elapsedRealtime() - stopwatchStartElapsedRealtimeMs).coerceAtLeast(0L)
            } else {
                pausedStopwatchElapsedMs
            }
            (elapsedMs / 1000L).toInt().coerceAtLeast(0)
        }

        val endWallMs = System.currentTimeMillis()
        val startWallMs = currentSessionStartWallMillis.takeIf { it in 1L..endWallMs }
            ?: (endWallMs - elapsedSecs * 1000L)
        val elapsedMins = (elapsedSecs / 60).coerceAtLeast(0)
        val plannedMins = if (current.timerMode == PomodoroTimerMode.COUNTDOWN) {
            (current.totalSeconds / 60).coerceAtLeast(1)
        } else {
            0
        }
        val memo = current.boundMemo

        val entity = FocusSessionEntity(
            id = UUID.randomUUID().toString(),
            memoId = memo?.id.orEmpty(),
            taskTitle = memo?.title ?: "自由专注自习",
            category = memo?.category ?: "自由自习",
            timerMode = if (current.timerMode == PomodoroTimerMode.STOPWATCH) MODE_STOPWATCH else MODE_COUNTDOWN,
            plannedMinutes = plannedMins,
            actualMinutes = elapsedMins,
            startTimeMillis = startWallMs,
            endTimeMillis = endWallMs,
            status = STATUS_ABANDONED,
            abandonReason = cleanReason,
            reflectionNote = "",
            distractionCount = current.currentSessionDistractions
        )
        persistSessionEntity(appContext, entity)

        stopInternal(appContext, stopService = true)
        strictBackgroundedAtElapsedMs = 0L
        currentSessionStartWallMillis = 0L
        if (current.timerMode == PomodoroTimerMode.COUNTDOWN) {
            pausedCountdownRemainingMs = current.totalSeconds * 1000L
            _state.update {
                it.copy(
                    remainingSeconds = it.totalSeconds,
                    elapsedSeconds = 0,
                    isRunning = false,
                    isSessionActive = false,
                    currentSessionDistractions = 0
                )
            }
        } else {
            pausedStopwatchElapsedMs = 0L
            _state.update {
                it.copy(
                    elapsedSeconds = 0,
                    isRunning = false,
                    isSessionActive = false,
                    currentSessionDistractions = 0
                )
            }
        }
        _events.tryEmit("已记录放弃原因：「$cleanReason」")
    }

    /**
     * Manually backfills an offline self-study session directly into Room `focus_sessions`,
     * and accumulates duration onto the linked memo if one was selected.
     */
    fun addOfflineFocusSession(
        context: Context,
        taskTitle: String,
        category: String,
        memoId: String,
        startTimeMillis: Long,
        durationMinutes: Int,
        reflectionNote: String
    ) {
        val appContext = context.applicationContext
        val safeMins = durationMinutes.coerceIn(5, 360)
        val safeStart = startTimeMillis.coerceAtLeast(1L)
        val endMs = safeStart + safeMins * 60_000L
        val entity = FocusSessionEntity(
            id = UUID.randomUUID().toString(),
            memoId = memoId,
            taskTitle = taskTitle.trim().take(120).ifEmpty { "线下专注自习" },
            category = category.trim().take(40).ifEmpty { "自由自习" },
            timerMode = MODE_MANUAL,
            plannedMinutes = safeMins,
            actualMinutes = safeMins,
            startTimeMillis = safeStart,
            endTimeMillis = endMs,
            status = STATUS_COMPLETED,
            abandonReason = "",
            reflectionNote = reflectionNote.trim().take(200),
            distractionCount = 0
        )
        persistSessionEntity(appContext, entity)
        if (memoId.isNotBlank()) {
            persistMemoFocusedMinutes(appContext, memoId, safeMins)
            _state.update { current ->
                if (current.boundMemo?.id == memoId) {
                    current.copy(
                        boundMemo = current.boundMemo.copy(
                            focusedMinutes = (current.boundMemo.focusedMinutes + safeMins).coerceAtLeast(0)
                        )
                    )
                } else {
                    current
                }
            }
        }
        _events.tryEmit("已补录线下自习 ${safeMins} 分钟")
    }

    fun deleteFocusSession(context: Context, sessionId: String) {
        val appContext = context.applicationContext
        engineScope.launch(Dispatchers.IO) {
            CampusDdlDatabase.getInstance(appContext).campusDdlDao().deleteFocusSessionById(sessionId)
        }
        _events.tryEmit("已删除该条专注记录")
    }

    fun stopFromNotification(context: Context) {
        val appContext = context.applicationContext
        val current = _state.value
        if (current.timerMode == PomodoroTimerMode.STOPWATCH && current.elapsedSeconds >= 60) {
            finishCurrentFocusEarly(appContext)
            return
        }
        resetTimer(appContext)
        _events.tryEmit("已结束当前计时会话")
    }

    fun addFiveMinutes(context: Context) {
        val current = _state.value
        if (current.timerMode != PomodoroTimerMode.COUNTDOWN) return

        val extraSecs = 5 * 60
        val extraMs = extraSecs * 1000L
        if (current.isRunning) {
            countdownTargetElapsedRealtimeMs += extraMs
            val leftMs = (countdownTargetElapsedRealtimeMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
            val nextRemaining = ((leftMs + 999L) / 1000L).toInt()
            _state.update {
                it.copy(
                    totalSeconds = it.totalSeconds + extraSecs,
                    remainingSeconds = nextRemaining
                )
            }
            PomodoroForegroundService.startOrUpdate(context.applicationContext)
        } else {
            pausedCountdownRemainingMs += extraMs
            _state.update {
                it.copy(
                    totalSeconds = it.totalSeconds + extraSecs,
                    remainingSeconds = it.remainingSeconds + extraSecs
                )
            }
        }
    }

    fun skipBreak(context: Context) {
        val appContext = context.applicationContext
        val current = _state.value
        if (!current.isBreakActive) return

        val wasLongBreak = current.currentPhase == PomodoroPhase.LONG_BREAK
        stopInternal(appContext, stopService = true)
        currentSessionStartWallMillis = 0L

        val nextCycleCount = if (wasLongBreak) 0 else current.cycleCompletedCount
        val focusPhase = lastSelectedFocusPhase
        val focusSecs = resolvePhaseSeconds(focusPhase, current.customFocusMinutes)
        pausedCountdownRemainingMs = focusSecs * 1000L

        persistCycleCount(appContext, nextCycleCount)

        _state.update {
            it.copy(
                timerMode = PomodoroTimerMode.COUNTDOWN,
                currentPhase = focusPhase,
                totalSeconds = focusSecs,
                remainingSeconds = focusSecs,
                elapsedSeconds = 0,
                isRunning = false,
                isSessionActive = false,
                cycleCompletedCount = nextCycleCount
            )
        }
        _events.tryEmit("已跳过休息，随时开启下一轮专注！")
    }

    fun finishCurrentFocusEarly(context: Context) {
        val appContext = context.applicationContext
        val current = _state.value

        if (current.timerMode == PomodoroTimerMode.STOPWATCH) {
            val nowElapsed = SystemClock.elapsedRealtime()
            val finalElapsedMs = if (current.isRunning) {
                (nowElapsed - stopwatchStartElapsedRealtimeMs).coerceAtLeast(0L)
            } else {
                pausedStopwatchElapsedMs
            }
            val finalSecs = (finalElapsedMs / 1000L).toInt()
            stopInternal(appContext, stopService = true)
            pausedStopwatchElapsedMs = 0L
            strictBackgroundedAtElapsedMs = 0L

            if (finalSecs < 10) {
                currentSessionStartWallMillis = 0L
                _state.update {
                    it.copy(
                        elapsedSeconds = 0,
                        isRunning = false,
                        isSessionActive = false,
                        currentSessionDistractions = 0
                    )
                }
                _events.tryEmit("心流计时不足 10 秒，未计入专注统计")
                return
            }

            val focusedMins = (finalSecs / 60).coerceAtLeast(1)
            val distractions = current.currentSessionDistractions
            val memo = current.boundMemo
            val endWallMs = System.currentTimeMillis()
            val startWallMs = currentSessionStartWallMillis.takeIf { it in 1L..endWallMs }
                ?: (endWallMs - finalSecs * 1000L)
            currentSessionStartWallMillis = 0L

            val (recordId, _) = recordCompletedFocusSession(
                appContext = appContext,
                timerModeKey = MODE_STOPWATCH,
                plannedMins = 0,
                actualMins = focusedMins,
                startWallMs = startWallMs,
                endWallMs = endWallMs,
                distractionCount = distractions
            )
            val updatedMemoTotal = (memo?.focusedMinutes ?: 0) + focusedMins
            if (memo != null) {
                persistMemoFocusedMinutes(appContext, memo.id, focusedMins)
            }
            _state.update {
                it.copy(
                    elapsedSeconds = 0,
                    isRunning = false,
                    isSessionActive = false,
                    currentSessionDistractions = 0,
                    boundMemo = memo?.copy(focusedMinutes = updatedMemoTotal),
                    pendingSessionSummary = CompletedSessionSummary(
                        recordId = recordId,
                        focusedMinutes = focusedMins,
                        modeLabel = "心流正计时",
                        boundMemo = memo?.copy(focusedMinutes = updatedMemoTotal),
                        updatedMemoTotalMinutes = updatedMemoTotal,
                        distractionCount = distractions,
                        autoBreakStarted = false,
                        nextBreakLabel = null
                    )
                )
            }
            PomodoroForegroundService.triggerCompletionFeedback(
                context = appContext,
                title = "✨ 心流专注完成（+${focusedMins}分钟）",
                body = memo?.let { "已完成「${it.title}」心流专注，太棒了！" }
                    ?: "本次心流正计时持续 ${focusedMins} 分钟，已计入今日专注记录！",
                category = memo?.category ?: "番茄心流"
            )
            return
        }

        if (current.currentPhase.isBreak) {
            skipBreak(appContext)
            return
        }

        val remainingMs = if (current.isRunning) {
            (countdownTargetElapsedRealtimeMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
        } else {
            pausedCountdownRemainingMs
        }
        val elapsedSecs = (current.totalSeconds - ((remainingMs + 999L) / 1000L).toInt()).coerceAtLeast(0)
        val plannedMins = (current.totalSeconds / 60).coerceAtLeast(1)
        if (elapsedSecs < 60) {
            stopInternal(appContext, stopService = true)
            strictBackgroundedAtElapsedMs = 0L
            currentSessionStartWallMillis = 0L
            pausedCountdownRemainingMs = current.totalSeconds * 1000L
            _state.update {
                it.copy(
                    remainingSeconds = it.totalSeconds,
                    elapsedSeconds = 0,
                    isRunning = false,
                    isSessionActive = false,
                    currentSessionDistractions = 0
                )
            }
            _events.tryEmit("专注不足 1 分钟，未计入专注统计")
            return
        }

        val recordedMins = (elapsedSecs / 60).coerceAtLeast(1)
        if (recordedMins >= plannedMins) {
            handleCountdownPhaseCompleted(appContext, overrideFocusedMinutes = recordedMins)
        } else {
            // Early finish before planned countdown duration: save real elapsed minutes as EARLY_FINISHED
            // (counts toward cumulative focus duration, does NOT fabricate a full 100% completed round)
            stopInternal(appContext, stopService = true)
            strictBackgroundedAtElapsedMs = 0L
            val distractions = current.currentSessionDistractions
            val memo = current.boundMemo
            val endWallMs = System.currentTimeMillis()
            val startWallMs = currentSessionStartWallMillis.takeIf { it in 1L..endWallMs }
                ?: (endWallMs - elapsedSecs * 1000L)
            currentSessionStartWallMillis = 0L

            val entity = FocusSessionEntity(
                id = UUID.randomUUID().toString(),
                memoId = memo?.id.orEmpty(),
                taskTitle = memo?.title ?: "自由专注自习",
                category = memo?.category ?: "自由自习",
                timerMode = MODE_COUNTDOWN,
                plannedMinutes = plannedMins,
                actualMinutes = recordedMins,
                startTimeMillis = startWallMs,
                endTimeMillis = endWallMs,
                status = STATUS_EARLY_FINISHED,
                abandonReason = "提前结束（完成 $recordedMins/$plannedMins 分钟）",
                reflectionNote = "",
                distractionCount = distractions
            )
            persistSessionEntity(appContext, entity)
            val updatedMemoTotal = (memo?.focusedMinutes ?: 0) + recordedMins
            if (memo != null) {
                persistMemoFocusedMinutes(appContext, memo.id, recordedMins)
            }
            pausedCountdownRemainingMs = current.totalSeconds * 1000L
            _state.update {
                it.copy(
                    remainingSeconds = it.totalSeconds,
                    elapsedSeconds = 0,
                    isRunning = false,
                    isSessionActive = false,
                    currentSessionDistractions = 0,
                    boundMemo = memo?.copy(focusedMinutes = updatedMemoTotal),
                    pendingSessionSummary = CompletedSessionSummary(
                        recordId = entity.id,
                        focusedMinutes = recordedMins,
                        modeLabel = "提前结束 ($recordedMins/${plannedMins}m)",
                        boundMemo = memo?.copy(focusedMinutes = updatedMemoTotal),
                        updatedMemoTotalMinutes = updatedMemoTotal,
                        distractionCount = distractions,
                        autoBreakStarted = false,
                        nextBreakLabel = null
                    )
                )
            }
            _events.tryEmit("已记录本次提前结束的 ${recordedMins} 分钟专注")
        }
    }

    fun startNextFocusRound(context: Context) {
        val appContext = context.applicationContext
        val current = _state.value
        dismissSessionSummary()

        if (current.timerMode == PomodoroTimerMode.STOPWATCH) {
            stopInternal(appContext, stopService = false)
            pausedStopwatchElapsedMs = 0L
            currentSessionStartWallMillis = 0L
            _state.update {
                it.copy(
                    elapsedSeconds = 0,
                    isRunning = false,
                    isSessionActive = false,
                    currentSessionDistractions = 0
                )
            }
            startOrResumeTimer(appContext)
            return
        }

        val wasLongBreak = current.currentPhase == PomodoroPhase.LONG_BREAK
        stopInternal(appContext, stopService = false)
        currentSessionStartWallMillis = 0L
        val nextCycleCount = if (wasLongBreak) 0 else current.cycleCompletedCount
        if (wasLongBreak) {
            persistCycleCount(appContext, nextCycleCount)
        }
        val focusPhase = lastSelectedFocusPhase
        val focusSecs = resolvePhaseSeconds(focusPhase, current.customFocusMinutes)
        pausedCountdownRemainingMs = focusSecs * 1000L
        _state.update {
            it.copy(
                timerMode = PomodoroTimerMode.COUNTDOWN,
                currentPhase = focusPhase,
                totalSeconds = focusSecs,
                remainingSeconds = focusSecs,
                elapsedSeconds = 0,
                isRunning = false,
                isSessionActive = false,
                currentSessionDistractions = 0,
                cycleCompletedCount = nextCycleCount
            )
        }
        startOrResumeTimer(appContext)
    }

    /**
     * Binds [memo] (or null for free focus), resets any active timer to a fresh 25-minute
     * focus countdown, and starts immediately.
     */
    fun startQuick25mFocus(context: Context, memo: MemoItem?) {
        val appContext = context.applicationContext
        dismissSessionSummary()
        stopInternal(appContext, stopService = false)
        pausedStopwatchElapsedMs = 0L
        strictBackgroundedAtElapsedMs = 0L
        currentSessionStartWallMillis = 0L

        lastSelectedFocusPhase = PomodoroPhase.FOCUS_25
        val focusSecs = PomodoroPhase.FOCUS_25.defaultSeconds
        pausedCountdownRemainingMs = focusSecs * 1000L

        _state.update {
            it.copy(
                boundMemo = memo,
                timerMode = PomodoroTimerMode.COUNTDOWN,
                currentPhase = PomodoroPhase.FOCUS_25,
                totalSeconds = focusSecs,
                remainingSeconds = focusSecs,
                elapsedSeconds = 0,
                isRunning = false,
                isSessionActive = false,
                currentSessionDistractions = 0
            )
        }
        startOrResumeTimer(appContext)
    }

    /**
     * Binds [memo] (or null for free focus), configures a countdown of [durationMinutes] (5..180),
     * optionally switches to & enables [ambientPreset], and starts the focus session immediately.
     */
    fun startFocusedCountdown(
        context: Context,
        memo: MemoItem?,
        durationMinutes: Int,
        ambientPreset: AmbientSoundPreset? = null
    ) {
        val appContext = context.applicationContext
        val safeMinutes = durationMinutes.coerceIn(5, 180)
        val targetPhase = when (safeMinutes) {
            25 -> PomodoroPhase.FOCUS_25
            45 -> PomodoroPhase.DEEP_45
            else -> PomodoroPhase.CUSTOM
        }
        val focusSecs = safeMinutes * 60

        dismissSessionSummary()
        stopInternal(appContext, stopService = false)
        pausedStopwatchElapsedMs = 0L
        strictBackgroundedAtElapsedMs = 0L
        currentSessionStartWallMillis = 0L

        if (targetPhase == PomodoroPhase.CUSTOM) {
            appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putInt(KEY_CUSTOM_MINUTES, safeMinutes)
                .apply()
        }

        lastSelectedFocusPhase = targetPhase
        pausedCountdownRemainingMs = focusSecs * 1000L

        _state.update {
            it.copy(
                boundMemo = memo,
                timerMode = PomodoroTimerMode.COUNTDOWN,
                currentPhase = targetPhase,
                customFocusMinutes = if (targetPhase == PomodoroPhase.CUSTOM) safeMinutes else it.customFocusMinutes,
                totalSeconds = focusSecs,
                remainingSeconds = focusSecs,
                elapsedSeconds = 0,
                isRunning = false,
                isSessionActive = false,
                currentSessionDistractions = 0
            )
        }

        if (ambientPreset != null) {
            selectAmbientPreset(appContext, ambientPreset, autoPlay = true)
        }
        startOrResumeTimer(appContext)
    }

    fun saveSessionReflection(context: Context, recordId: String, reflectionNote: String) {
        val cleanNote = reflectionNote.trim().take(200)
        if (cleanNote.isNotEmpty()) {
            val appContext = context.applicationContext
            engineScope.launch(Dispatchers.IO) {
                CampusDdlDatabase.getInstance(appContext)
                    .campusDdlDao()
                    .updateFocusReflection(recordId, cleanNote)
            }
            _state.update { it.copy(pendingSessionSummary = null) }
            _events.tryEmit("已保存专注复盘笔记")
        } else {
            dismissSessionSummary()
        }
    }

    fun dismissSessionSummary() {
        _state.update { it.copy(pendingSessionSummary = null) }
    }

    fun dismissDistractionAlert() {
        _state.update { it.copy(pendingDistractionAlert = null) }
    }

    fun onAppBackgrounded(context: Context) {
        val current = _state.value
        if (!current.strictModeEnabled || !current.isRunning || current.isBreakActive) {
            strictBackgroundedAtElapsedMs = 0L
            return
        }
        val pm = context.applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val isScreenInteractive = pm?.isInteractive ?: true
        if (isScreenInteractive) {
            strictBackgroundedAtElapsedMs = SystemClock.elapsedRealtime()
        } else {
            strictBackgroundedAtElapsedMs = 0L
        }
    }

    fun onAppForegrounded(context: Context) {
        val appContext = context.applicationContext
        forceRefreshTick(appContext)

        val leftAt = strictBackgroundedAtElapsedMs
        strictBackgroundedAtElapsedMs = 0L
        val current = _state.value
        if (leftAt > 0L && current.strictModeEnabled && current.isRunning && !current.isBreakActive) {
            val awayMs = (SystemClock.elapsedRealtime() - leftAt).coerceAtLeast(0L)
            if (awayMs >= STRICT_MODE_THRESHOLD_MS) {
                val awaySeconds = (awayMs / 1000L).toInt().coerceAtLeast(5)
                val nextCount = current.currentSessionDistractions + 1
                _state.update {
                    it.copy(
                        currentSessionDistractions = nextCount,
                        pendingDistractionAlert = DistractionAlert(
                            awaySeconds = awaySeconds,
                            totalSessionDistractions = nextCount
                        )
                    )
                }
            }
        }
    }

    fun forceRefreshTick(context: Context) {
        if (!_state.value.isRunning) return
        evaluateTick(context.applicationContext)
    }

    private fun startTickerLoop(appContext: Context) {
        tickerJob?.cancel()
        tickerJob = engineScope.launch {
            while (_state.value.isRunning) {
                evaluateTick(appContext)
                if (!_state.value.isRunning) break
                delay(250L)
            }
        }
    }

    private fun evaluateTick(appContext: Context) {
        val current = _state.value
        if (!current.isRunning) return
        val nowElapsed = SystemClock.elapsedRealtime()

        if (current.timerMode == PomodoroTimerMode.COUNTDOWN) {
            val leftMs = (countdownTargetElapsedRealtimeMs - nowElapsed).coerceAtLeast(0L)
            val nextRemainingSecs = ((leftMs + 999L) / 1000L).toInt()
            if (leftMs <= 0L) {
                handleCountdownPhaseCompleted(appContext, overrideFocusedMinutes = null)
            } else if (nextRemainingSecs != current.remainingSeconds) {
                _state.update { it.copy(remainingSeconds = nextRemainingSecs) }
            }
        } else {
            val elapsedMs = (nowElapsed - stopwatchStartElapsedRealtimeMs).coerceAtLeast(0L)
            val nextElapsedSecs = (elapsedMs / 1000L).toInt()
            if (nextElapsedSecs != current.elapsedSeconds) {
                _state.update { it.copy(elapsedSeconds = nextElapsedSecs) }
            }
        }
    }

    private fun handleCountdownPhaseCompleted(
        appContext: Context,
        overrideFocusedMinutes: Int?
    ) {
        tickerJob?.cancel()
        tickerJob = null
        strictBackgroundedAtElapsedMs = 0L

        val current = _state.value
        val phase = current.currentPhase
        val memo = current.boundMemo

        if (!phase.isBreak) {
            if (current.syncAmbientWithTimer) {
                pausedAmbientByTimer = false
                if (current.ambientEnabled) {
                    PomodoroAmbientAudioController.stopAll()
                    _state.update { it.copy(ambientEnabled = false) }
                }
            }
            val plannedMins = (current.totalSeconds / 60).coerceAtLeast(1)
            val focusedMins = (overrideFocusedMinutes ?: plannedMins).coerceAtLeast(1)
            val distractions = current.currentSessionDistractions
            val endWallMs = System.currentTimeMillis()
            val startWallMs = currentSessionStartWallMillis.takeIf { it in 1L..endWallMs }
                ?: (endWallMs - focusedMins * 60_000L)
            currentSessionStartWallMillis = 0L

            val (recordId, nextCycleCount) = recordCompletedFocusSession(
                appContext = appContext,
                timerModeKey = MODE_COUNTDOWN,
                plannedMins = plannedMins,
                actualMins = focusedMins,
                startWallMs = startWallMs,
                endWallMs = endWallMs,
                distractionCount = distractions
            )

            val updatedMemoTotal = (memo?.focusedMinutes ?: 0) + focusedMins
            if (memo != null) {
                persistMemoFocusedMinutes(appContext, memo.id, focusedMins)
            }

            val triggerLongBreak = nextCycleCount >= CYCLES_PER_LONG_BREAK
            val nextBreak = if (triggerLongBreak) PomodoroPhase.LONG_BREAK else PomodoroPhase.SHORT_BREAK
            val breakSecs = nextBreak.defaultSeconds
            pausedCountdownRemainingMs = breakSecs * 1000L

            val notifTitle = if (triggerLongBreak) {
                "🍅 完成 4 轮番茄！开启 15 分钟长休息"
            } else {
                "🍅 番茄专注完成（+${focusedMins}分钟）"
            }
            val notifBody = if (memo != null) {
                "已完成「${memo.title}」第 $nextCycleCount/4 轮专注，${if (current.autoStartBreak) "已自动进入${nextBreak.label}" else "请点击开始${nextBreak.label}"}！"
            } else {
                "本轮 ${focusedMins} 分钟专注圆满完成（$nextCycleCount/4 轮），${if (current.autoStartBreak) "已自动进入${nextBreak.label}" else "建议进入${nextBreak.label}放松眼睛"}！"
            }

            PomodoroForegroundService.triggerCompletionFeedback(
                context = appContext,
                title = notifTitle,
                body = notifBody,
                category = memo?.category ?: "番茄专注"
            )

            val summary = CompletedSessionSummary(
                recordId = recordId,
                focusedMinutes = focusedMins,
                modeLabel = "番茄倒计时",
                boundMemo = memo?.copy(focusedMinutes = updatedMemoTotal),
                updatedMemoTotalMinutes = updatedMemoTotal,
                distractionCount = distractions,
                autoBreakStarted = current.autoStartBreak,
                nextBreakLabel = nextBreak.label
            )

            if (current.autoStartBreak) {
                countdownTargetElapsedRealtimeMs = SystemClock.elapsedRealtime() + breakSecs * 1000L
                _state.update {
                    it.copy(
                        currentPhase = nextBreak,
                        totalSeconds = breakSecs,
                        remainingSeconds = breakSecs,
                        isRunning = true,
                        isSessionActive = true,
                        currentSessionDistractions = 0,
                        boundMemo = memo?.copy(focusedMinutes = updatedMemoTotal),
                        pendingSessionSummary = summary
                    )
                }
                PomodoroForegroundService.startOrUpdate(appContext)
                startTickerLoop(appContext)
            } else {
                _state.update {
                    it.copy(
                        currentPhase = nextBreak,
                        totalSeconds = breakSecs,
                        remainingSeconds = breakSecs,
                        isRunning = false,
                        isSessionActive = false,
                        currentSessionDistractions = 0,
                        boundMemo = memo?.copy(focusedMinutes = updatedMemoTotal),
                        pendingSessionSummary = summary
                    )
                }
                PomodoroForegroundService.stop(appContext)
            }
        } else {
            val wasLongBreak = phase == PomodoroPhase.LONG_BREAK
            val nextCycleCount = if (wasLongBreak) 0 else current.cycleCompletedCount
            persistCycleCount(appContext, nextCycleCount)
            currentSessionStartWallMillis = 0L

            val focusPhase = lastSelectedFocusPhase
            val focusSecs = resolvePhaseSeconds(focusPhase, current.customFocusMinutes)
            pausedCountdownRemainingMs = focusSecs * 1000L

            PomodoroForegroundService.triggerCompletionFeedback(
                context = appContext,
                title = if (wasLongBreak) "☀️ 长休息结束，开启全新番茄循环" else "🌿 短休息结束，准备下一轮专注",
                body = "休息时间到，继续高效推进今日待办事项吧！",
                category = "番茄专注"
            )

            _state.update {
                it.copy(
                    currentPhase = focusPhase,
                    totalSeconds = focusSecs,
                    remainingSeconds = focusSecs,
                    isRunning = false,
                    isSessionActive = false,
                    cycleCompletedCount = nextCycleCount
                )
            }
            PomodoroForegroundService.stop(appContext)
            _events.tryEmit(
                if (wasLongBreak) {
                    "☀️ 15 分钟长休息结束，已重置 4 轮循环，准备开启新专注！"
                } else {
                    "🌿 休息结束，已为你准备好下一轮 ${focusSecs / 60} 分钟专注。"
                }
            )
        }
    }

    private fun recordCompletedFocusSession(
        appContext: Context,
        timerModeKey: String,
        plannedMins: Int,
        actualMins: Int,
        startWallMs: Long,
        endWallMs: Long,
        distractionCount: Int
    ): Pair<String, Int> {
        val current = _state.value
        val memo = current.boundMemo
        val nextCycleCount = if (current.cycleCompletedCount >= CYCLES_PER_LONG_BREAK) {
            1
        } else {
            current.cycleCompletedCount + 1
        }

        val entity = FocusSessionEntity(
            id = UUID.randomUUID().toString(),
            memoId = memo?.id.orEmpty(),
            taskTitle = memo?.title ?: "自由专注自习",
            category = memo?.category ?: "自由自习",
            timerMode = timerModeKey,
            plannedMinutes = plannedMins,
            actualMinutes = actualMins,
            startTimeMillis = startWallMs,
            endTimeMillis = endWallMs,
            status = STATUS_COMPLETED,
            abandonReason = "",
            reflectionNote = "",
            distractionCount = distractionCount
        )
        persistSessionEntity(appContext, entity)
        persistCycleCount(appContext, nextCycleCount)

        _state.update { it.copy(cycleCompletedCount = nextCycleCount) }
        return entity.id to nextCycleCount
    }

    private fun persistSessionEntity(appContext: Context, entity: FocusSessionEntity) {
        engineScope.launch(Dispatchers.IO) {
            CampusDdlDatabase.getInstance(appContext).campusDdlDao().upsertFocusSession(entity)
        }
    }

    private fun persistMemoFocusedMinutes(appContext: Context, memoId: String, deltaMinutes: Int) {
        if (memoId.isBlank() || deltaMinutes <= 0) return
        engineScope.launch(Dispatchers.IO) {
            CampusDdlDatabase.getInstance(appContext)
                .campusDdlDao()
                .addFocusedMinutes(memoId, deltaMinutes)
        }
        _memoFocusAccumulated.tryEmit(memoId to deltaMinutes)
    }

    private fun persistCycleCount(appContext: Context, cycleCount: Int) {
        val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).format(Date())
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_STATS_DATE, todayKey)
            .putInt(KEY_CYCLE_COUNT, cycleCount)
            .apply()
    }

    private fun stopInternal(appContext: Context, stopService: Boolean) {
        tickerJob?.cancel()
        tickerJob = null
        if (stopService) {
            PomodoroForegroundService.stop(appContext)
            if (_state.value.syncAmbientWithTimer) {
                pausedAmbientByTimer = false
                if (_state.value.ambientEnabled) {
                    PomodoroAmbientAudioController.stopAll()
                    _state.update { it.copy(ambientEnabled = false) }
                }
            }
        }
    }

    private fun resolvePhaseSeconds(phase: PomodoroPhase, customMins: Int): Int {
        return when (phase) {
            PomodoroPhase.FOCUS_25 -> preferredFocusMinutes.takeIf { customMins == preferredFocusMinutes }?.times(60)
                ?: PomodoroPhase.FOCUS_25.defaultSeconds
            PomodoroPhase.DEEP_45 -> PomodoroPhase.DEEP_45.defaultSeconds
            PomodoroPhase.CUSTOM -> customMins.coerceIn(MIN_CUSTOM_MINUTES, MAX_CUSTOM_MINUTES) * 60
            PomodoroPhase.SHORT_BREAK -> PomodoroPhase.SHORT_BREAK.defaultSeconds
            PomodoroPhase.LONG_BREAK -> PomodoroPhase.LONG_BREAK.defaultSeconds
        }
    }

    private fun dayRangeMillis(anchorMillis: Long): Pair<Long, Long> {
        val cal = Calendar.getInstance().apply {
            timeInMillis = anchorMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val start = cal.timeInMillis
        cal.add(Calendar.DAY_OF_YEAR, 1)
        return start to cal.timeInMillis
    }

    private fun FocusSessionEntity.toRecord(): FocusSessionRecord {
        val timeFmt = SimpleDateFormat("HH:mm", Locale.CHINA)
        val modeDisplay = when (timerMode) {
            MODE_STOPWATCH -> "心流正计时"
            MODE_MANUAL -> "线下补录"
            else -> "番茄倒计时"
        }
        return FocusSessionRecord(
            id = id,
            taskTitle = taskTitle,
            category = category,
            durationMinutes = actualMinutes,
            completedTimeStr = timeFmt.format(Date(endTimeMillis)),
            modeLabel = modeDisplay,
            isAbandoned = status == STATUS_ABANDONED,
            abandonReason = abandonReason,
            reflectionNote = reflectionNote,
            distractionCount = distractionCount,
            boundMemoId = memoId,
            startTimeMillis = startTimeMillis,
            endTimeMillis = endTimeMillis
        )
    }

    private fun parseLegacyPrefsToEntities(raw: String): List<FocusSessionEntity> {
        if (raw.isBlank() || raw == "[]") return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            val now = System.currentTimeMillis()
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val mins = obj.optInt("durationMinutes", 25).coerceAtLeast(0)
                    val endMs = now - i * 60_000L
                    val startMs = endMs - mins.coerceAtLeast(1) * 60_000L
                    val isAbandoned = obj.optBoolean("isAbandoned", false)
                    val modeLabel = obj.optString("modeLabel", "番茄倒计时")
                    add(
                        FocusSessionEntity(
                            id = obj.optString("id", UUID.randomUUID().toString())
                                .ifBlank { UUID.randomUUID().toString() },
                            memoId = obj.optString("boundMemoId", ""),
                            taskTitle = obj.optString("taskTitle", "自由专注自习"),
                            category = obj.optString("category", "自由自习"),
                            timerMode = if (modeLabel.contains("心流")) MODE_STOPWATCH else MODE_COUNTDOWN,
                            plannedMinutes = mins.coerceAtLeast(1),
                            actualMinutes = mins,
                            startTimeMillis = startMs,
                            endTimeMillis = endMs,
                            status = if (isAbandoned) STATUS_ABANDONED else STATUS_COMPLETED,
                            abandonReason = obj.optString("abandonReason", ""),
                            reflectionNote = obj.optString("reflectionNote", ""),
                            distractionCount = obj.optInt("distractionCount", 0)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun resolveAudioDisplayName(appContext: Context, uri: Uri): String {
        val queried = runCatching {
            appContext.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else {
                    null
                }
            }
        }.getOrNull()

        val rawName = queried?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: "本地音频"

        val dotIdx = rawName.lastIndexOf('.')
        val cleaned = if (dotIdx > 0 && rawName.length - dotIdx <= 6) {
            rawName.substring(0, dotIdx)
        } else {
            rawName
        }
        return cleaned.trim().take(48).ifEmpty { "本地音频" }
    }

    private fun persistLocalTracks(
        appContext: Context,
        tracks: List<ImportedAmbientTrack>,
        selectedLocalId: String?
    ) {
        val arr = JSONArray()
        tracks.forEach { t ->
            arr.put(
                JSONObject().apply {
                    put("id", t.id)
                    put("uriString", t.uriString)
                    put("title", t.title)
                    put("addedAtMillis", t.addedAtMillis)
                }
            )
        }
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LOCAL_AUDIO_TRACKS_JSON, arr.toString())
            .apply {
                if (selectedLocalId != null) {
                    putString(KEY_SELECTED_LOCAL_AUDIO_ID, selectedLocalId)
                } else {
                    remove(KEY_SELECTED_LOCAL_AUDIO_ID)
                }
            }
            .apply()
    }

    private fun parseLocalTracksJson(raw: String): List<ImportedAmbientTrack> {
        if (raw.isBlank() || raw == "[]") return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id", "").trim()
                    val uri = obj.optString("uriString", "").trim()
                    val title = obj.optString("title", "").trim()
                    if (id.isNotEmpty() && uri.isNotEmpty()) {
                        add(
                            ImportedAmbientTrack(
                                id = id,
                                uriString = uri,
                                title = title.ifEmpty { "本地音频" },
                                addedAtMillis = obj.optLong("addedAtMillis", 0L)
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }
}
