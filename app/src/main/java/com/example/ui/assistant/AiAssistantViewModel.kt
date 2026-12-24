package com.example.ui.assistant

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.room.FocusSessionEntity
import com.example.data.model.CategoryTag
import com.example.data.model.MemoItem
import com.example.system.CustomAiConfig
import com.example.system.ai.AiActionExecutor
import com.example.system.ai.AiAssistantMode
import com.example.system.ai.AiAssistantRepository
import com.example.system.ai.AiChatMessage
import com.example.system.ai.AiExecutionDefaults
import com.example.system.ai.AiExecutionResult
import com.example.system.ai.AiMemoExecutionGateway
import com.example.system.ai.AiMessageRole
import com.example.system.ai.AiProposedAction
import com.example.system.ai.AndroidAiFocusExecutionGateway
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class AiAssistantUiState(
    val mode: AiAssistantMode = AiAssistantMode.QUICK_ACTION,
    val messages: List<AiChatMessage> = emptyList(),
    val isLoading: Boolean = false,
    val executingMessageId: String? = null,
    val configRevision: Int = 0
)

/**
 * In-memory session ViewModel for the dual-mode AI Learning Assistant bottom sheet.
 * Chat history intentionally lives in memory only (zero Room schema changes) and clears on demand
 * or when the app process terminates.
 */
class AiAssistantViewModel(
    private val repository: AiAssistantRepository = AiAssistantRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(AiAssistantUiState())
    val uiState: StateFlow<AiAssistantUiState> = _uiState.asStateFlow()

    private var activeRequestJob: Job? = null

    fun setMode(mode: AiAssistantMode) {
        _uiState.update { it.copy(mode = mode) }
    }

    fun notifyConfigUpdated() {
        _uiState.update { it.copy(configRevision = it.configRevision + 1) }
    }

    fun cancelActiveRequest() {
        activeRequestJob?.cancel()
        activeRequestJob = null
        _uiState.update { it.copy(isLoading = false) }
    }

    fun clearConversation() {
        activeRequestJob?.cancel()
        activeRequestJob = null
        _uiState.update {
            it.copy(
                messages = emptyList(),
                isLoading = false,
                executingMessageId = null
            )
        }
    }

    fun sendMessage(
        context: Context,
        rawInput: String,
        allMemos: List<MemoItem>,
        categories: List<CategoryTag>,
        focusSessions: List<FocusSessionEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val cleanInput = rawInput.trim()
        if (cleanInput.isEmpty() || _uiState.value.isLoading) return

        val currentMode = _uiState.value.mode
        val priorHistory = _uiState.value.messages
        val userMessage = AiChatMessage(
            role = AiMessageRole.USER,
            text = cleanInput,
            timestamp = nowMillis
        )

        _uiState.update {
            it.copy(
                messages = it.messages + userMessage,
                isLoading = true
            )
        }

        launchAssistantCall(
            context = context.applicationContext,
            mode = currentMode,
            prompt = cleanInput,
            history = priorHistory,
            allMemos = allMemos,
            categories = categories,
            focusSessions = focusSessions,
            nowMillis = nowMillis
        )
    }

    fun retryErrorMessage(
        context: Context,
        errorMessageId: String,
        allMemos: List<MemoItem>,
        categories: List<CategoryTag>,
        focusSessions: List<FocusSessionEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        if (_uiState.value.isLoading) return
        val currentMessages = _uiState.value.messages
        val errIndex = currentMessages.indexOfFirst { it.id == errorMessageId }
        if (errIndex <= 0) return

        val userIndex = (errIndex - 1 downTo 0)
            .firstOrNull { currentMessages[it].role == AiMessageRole.USER }
            ?: return
        val prompt = currentMessages[userIndex].text
        val historyBeforeUser = currentMessages.take(userIndex)
        val trimmedMessages = currentMessages.filterNot { it.id == errorMessageId }
        val currentMode = _uiState.value.mode

        _uiState.update {
            it.copy(
                messages = trimmedMessages,
                isLoading = true
            )
        }

        launchAssistantCall(
            context = context.applicationContext,
            mode = currentMode,
            prompt = prompt,
            history = historyBeforeUser,
            allMemos = allMemos,
            categories = categories,
            focusSessions = focusSessions,
            nowMillis = nowMillis
        )
    }

    private fun launchAssistantCall(
        context: Context,
        mode: AiAssistantMode,
        prompt: String,
        history: List<AiChatMessage>,
        allMemos: List<MemoItem>,
        categories: List<CategoryTag>,
        focusSessions: List<FocusSessionEntity>,
        nowMillis: Long
    ) {
        activeRequestJob?.cancel()
        activeRequestJob = viewModelScope.launch {
            try {
                val result = repository.sendMessage(
                    context = context,
                    mode = mode,
                    userInput = prompt,
                    history = history,
                    allMemos = allMemos,
                    categories = categories,
                    focusSessions = focusSessions,
                    nowMillis = nowMillis,
                    configOverride = CustomAiConfig.load(context)
                )
                result.fold(
                    onSuccess = { response ->
                        val assistantMsg = AiChatMessage(
                            role = AiMessageRole.ASSISTANT,
                            text = response.reply,
                            actions = response.actions,
                            isError = false,
                            timestamp = System.currentTimeMillis()
                        )
                        _uiState.update {
                            it.copy(
                                messages = it.messages + assistantMsg,
                                isLoading = false
                            )
                        }
                    },
                    onFailure = { error ->
                        if (error is CancellationException) throw error
                        val errMsg = AiChatMessage(
                            role = AiMessageRole.ASSISTANT,
                            text = error.message?.takeIf { it.isNotBlank() }
                                ?: "请求未成功，请检查网络或模型配置后重试。",
                            isError = true,
                            timestamp = System.currentTimeMillis()
                        )
                        _uiState.update {
                            it.copy(
                                messages = it.messages + errMsg,
                                isLoading = false
                            )
                        }
                    }
                )
            } catch (ce: CancellationException) {
                _uiState.update { it.copy(isLoading = false) }
                throw ce
            } finally {
                activeRequestJob = null
            }
        }
    }

    fun toggleActionSelected(messageId: String, actionId: String) {
        _uiState.update { state ->
            state.copy(
                messages = state.messages.map { msg ->
                    if (msg.id != messageId) return@map msg
                    msg.copy(
                        actions = msg.actions.map { action ->
                            if (action.actionId != actionId || action.isExecuted) {
                                action
                            } else {
                                val nextSelected = !action.selected
                                if (action is AiProposedAction.CreateStagePlan) {
                                    // If re-enabling a plan whose stages were all unchecked, re-select all stages
                                    val updatedStages = if (nextSelected && action.stages.none { it.selected }) {
                                        action.stages.map { it.copy(selected = true) }
                                    } else {
                                        action.stages
                                    }
                                    action.copy(selected = nextSelected, stages = updatedStages)
                                } else {
                                    action.withSelected(nextSelected)
                                }
                            }
                        }
                    )
                }
            )
        }
    }

    fun toggleStageSelected(messageId: String, actionId: String, stageIndex: Int) {
        _uiState.update { state ->
            state.copy(
                messages = state.messages.map { msg ->
                    if (msg.id != messageId) return@map msg
                    msg.copy(
                        actions = msg.actions.map { action ->
                            if (action !is AiProposedAction.CreateStagePlan ||
                                action.actionId != actionId ||
                                action.isExecuted ||
                                stageIndex !in action.stages.indices
                            ) {
                                action
                            } else {
                                val updatedStages = action.stages.mapIndexed { idx, stage ->
                                    if (idx == stageIndex) stage.copy(selected = !stage.selected) else stage
                                }
                                val anyStageSelected = updatedStages.any { it.selected }
                                action.copy(
                                    selected = anyStageSelected,
                                    stages = updatedStages
                                )
                            }
                        }
                    )
                }
            )
        }
    }

    fun executeMessageActions(
        context: Context,
        messageId: String,
        existingMemos: List<MemoItem>,
        memoGateway: AiMemoExecutionGateway,
        defaults: AiExecutionDefaults,
        onCompleted: (AiExecutionResult) -> Unit
    ) {
        val state = _uiState.value
        if (state.executingMessageId != null) return
        val targetMsg = state.messages.firstOrNull { it.id == messageId } ?: return
        if (countExecutableActions(targetMsg.actions) <= 0) return

        val normalizedActions = targetMsg.actions.map { action ->
            if (action is AiProposedAction.CreateStagePlan && action.selected && action.stages.none { it.selected }) {
                action.copy(selected = false)
            } else {
                action
            }
        }

        _uiState.update { it.copy(executingMessageId = messageId) }
        val appContext = context.applicationContext

        viewModelScope.launch {
            val result = AiActionExecutor.executeSelectedActions(
                actions = normalizedActions,
                existingMemos = existingMemos,
                memoGateway = memoGateway,
                focusGateway = AndroidAiFocusExecutionGateway(appContext),
                defaults = defaults
            )
            _uiState.update { current ->
                current.copy(
                    executingMessageId = null,
                    messages = current.messages.map { msg ->
                        if (msg.id != messageId) {
                            msg
                        } else {
                            msg.copy(
                                actions = result.updatedActions,
                                executionSummary = result.executionSummary
                            )
                        }
                    }
                )
            }
            onCompleted(result)
        }
    }

    companion object {
        fun countExecutableActions(actions: List<AiProposedAction>): Int {
            return actions.count { action ->
                if (!action.selected || action.isExecuted) {
                    false
                } else if (action is AiProposedAction.CreateStagePlan) {
                    action.stages.any { it.selected && it.title.isNotBlank() }
                } else {
                    true
                }
            }
        }

        fun areAllActionsFinalized(actions: List<AiProposedAction>): Boolean {
            return actions.isNotEmpty() && actions.any { it.isExecuted } && countExecutableActions(actions) == 0
        }
    }
}
