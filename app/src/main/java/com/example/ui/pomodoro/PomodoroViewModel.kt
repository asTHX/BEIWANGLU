package com.example.ui.pomodoro

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import com.example.data.model.MemoItem
import com.example.system.AmbientSoundPreset
import com.example.system.PomodoroEngineState
import com.example.system.PomodoroPhase
import com.example.system.PomodoroTimerEngine
import com.example.system.PomodoroTimerMode
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * MVVM ViewModel facade backed by the process-wide [PomodoroTimerEngine], keeping UI state
 * synchronized with [com.example.system.PomodoroForegroundService] and [com.example.system.PomodoroAmbientAudioController].
 */
class PomodoroViewModel : ViewModel() {

    val uiState: StateFlow<PomodoroEngineState> = PomodoroTimerEngine.state
    val events: SharedFlow<String> = PomodoroTimerEngine.events
    val memoFocusAccumulated: SharedFlow<Pair<String, Int>> = PomodoroTimerEngine.memoFocusAccumulated

    fun loadStatsIfNeeded(context: Context) {
        PomodoroTimerEngine.loadStatsIfNeeded(context)
    }

    fun applyPreferredFocusMinutes(minutes: Int) {
        PomodoroTimerEngine.applyPreferredFocusMinutes(minutes)
    }

    fun setTimerMode(context: Context, mode: PomodoroTimerMode) {
        PomodoroTimerEngine.setTimerMode(context, mode)
    }

    fun selectPhase(context: Context, phase: PomodoroPhase) {
        PomodoroTimerEngine.selectPhase(context, phase)
    }

    fun setCustomFocusMinutes(context: Context, minutes: Int) {
        PomodoroTimerEngine.setCustomFocusMinutes(context, minutes)
    }

    fun setAutoStartBreak(context: Context, enabled: Boolean) {
        PomodoroTimerEngine.setAutoStartBreak(context, enabled)
    }

    fun setStrictMode(context: Context, enabled: Boolean) {
        PomodoroTimerEngine.setStrictMode(context, enabled)
    }

    fun setAmbientEnabled(context: Context, enabled: Boolean) {
        PomodoroTimerEngine.setAmbientEnabled(context, enabled)
    }

    fun selectAmbientPreset(context: Context, preset: AmbientSoundPreset, autoPlay: Boolean = true) {
        PomodoroTimerEngine.selectAmbientPreset(context, preset, autoPlay)
    }

    fun importLocalAudioTrack(context: Context, uri: Uri) {
        PomodoroTimerEngine.importLocalAudioTrack(context, uri)
    }

    fun selectLocalAudioTrack(context: Context, trackId: String, autoPlay: Boolean = true) {
        PomodoroTimerEngine.selectLocalAudioTrack(context, trackId, autoPlay)
    }

    fun renameLocalAudioTrack(context: Context, trackId: String, newTitle: String) {
        PomodoroTimerEngine.renameLocalAudioTrack(context, trackId, newTitle)
    }

    fun deleteLocalAudioTrack(context: Context, trackId: String) {
        PomodoroTimerEngine.deleteLocalAudioTrack(context, trackId)
    }

    fun setSyncAmbientWithTimer(context: Context, enabled: Boolean) {
        PomodoroTimerEngine.setSyncAmbientWithTimer(context, enabled)
    }

    fun setAmbientVolume(context: Context, volume: Float) {
        PomodoroTimerEngine.setAmbientVolume(context, volume)
    }

    fun bindMemoTask(memo: MemoItem?) {
        PomodoroTimerEngine.bindMemoTask(memo)
    }

    fun syncBoundMemoFromList(allMemos: List<MemoItem>) {
        PomodoroTimerEngine.syncBoundMemoFromList(allMemos)
    }

    fun toggleStartPause(context: Context) {
        PomodoroTimerEngine.toggleStartPause(context)
    }

    fun resetTimer(context: Context) {
        PomodoroTimerEngine.resetTimer(context)
    }

    fun abandonFocusWithReason(context: Context, reason: String) {
        PomodoroTimerEngine.abandonFocusWithReason(context, reason)
    }

    fun addFiveMinutes(context: Context) {
        PomodoroTimerEngine.addFiveMinutes(context)
    }

    fun skipBreak(context: Context) {
        PomodoroTimerEngine.skipBreak(context)
    }

    fun finishCurrentFocusEarly(context: Context) {
        PomodoroTimerEngine.finishCurrentFocusEarly(context)
    }

    fun startNextFocusRound(context: Context) {
        PomodoroTimerEngine.startNextFocusRound(context)
    }

    fun startQuick25mFocus(context: Context, memo: MemoItem?) {
        PomodoroTimerEngine.startQuick25mFocus(context, memo)
    }

    fun saveSessionReflection(context: Context, recordId: String, reflectionNote: String) {
        PomodoroTimerEngine.saveSessionReflection(context, recordId, reflectionNote)
    }

    fun dismissSessionSummary() {
        PomodoroTimerEngine.dismissSessionSummary()
    }

    fun dismissDistractionAlert() {
        PomodoroTimerEngine.dismissDistractionAlert()
    }

    fun onAppBackgrounded(context: Context) {
        PomodoroTimerEngine.onAppBackgrounded(context)
    }

    fun onAppForegrounded(context: Context) {
        PomodoroTimerEngine.onAppForegrounded(context)
    }

    fun addOfflineFocusSession(
        context: Context,
        taskTitle: String,
        category: String,
        memoId: String,
        startTimeMillis: Long,
        durationMinutes: Int,
        reflectionNote: String
    ) {
        PomodoroTimerEngine.addOfflineFocusSession(
            context = context,
            taskTitle = taskTitle,
            category = category,
            memoId = memoId,
            startTimeMillis = startTimeMillis,
            durationMinutes = durationMinutes,
            reflectionNote = reflectionNote
        )
    }

    fun deleteFocusSession(context: Context, sessionId: String) {
        PomodoroTimerEngine.deleteFocusSession(context, sessionId)
    }

    override fun onCleared() {
        if (!PomodoroTimerEngine.state.value.isRunning) {
            com.example.system.PomodoroAmbientAudioController.releaseAllImmediate()
        }
        super.onCleared()
    }
}
