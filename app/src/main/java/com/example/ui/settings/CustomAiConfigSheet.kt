package com.example.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.system.AiProviderPreset
import com.example.system.CustomAiClient
import com.example.system.CustomAiConfig
import com.example.system.atelierImeNavigationPadding
import com.example.ui.components.AtelierOutlinedButton
import com.example.ui.components.AtelierPrimaryButton
import com.example.ui.components.AtelierTextField
import com.example.ui.components.MinimalistToggleSwitch
import com.example.ui.components.horizontalFadingEdge
import com.example.ui.theme.AtelierDimens
import com.example.ui.theme.CampusShapeTokens
import com.example.ui.theme.EmphasizedTypography
import com.example.ui.theme.LocalExtendedColors
import com.example.ui.theme.solidMutedTextOnSurface
import kotlinx.coroutines.launch

/**
 * BYOK OpenAI-compatible AI model configuration sheet accessible from Settings and Stage Breakdown.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomAiConfigSheet(
    initialConfig: CustomAiConfig,
    onConfigSaved: (CustomAiConfig) -> Unit,
    onShowMessage: (String) -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val coroutineScope = rememberCoroutineScope()

    var enabled by rememberSaveable { mutableStateOf(initialConfig.enabled) }
    var selectedPresetId by rememberSaveable { mutableStateOf(initialConfig.presetId) }
    var baseUrl by rememberSaveable { mutableStateOf(initialConfig.baseUrl) }
    var apiKey by rememberSaveable { mutableStateOf(initialConfig.apiKey) }
    var modelName by rememberSaveable { mutableStateOf(initialConfig.modelName) }
    var showApiKey by rememberSaveable { mutableStateOf(false) }

    var hasManualBaseUrl by rememberSaveable {
        mutableStateOf(!AiProviderPreset.isPresetDefaultBaseUrl(initialConfig.baseUrl))
    }
    var hasManualModel by rememberSaveable {
        mutableStateOf(!AiProviderPreset.isPresetDefaultModel(initialConfig.modelName))
    }

    var isTesting by remember { mutableStateOf(false) }
    var testResultSuccess by remember { mutableStateOf<Boolean?>(null) }
    var testResultMessage by remember { mutableStateOf<String?>(null) }

    // Manual on-demand model list fetching & picker state (never auto-fires while typing)
    var isFetchingModels by remember { mutableStateOf(false) }
    var fetchedModels by remember { mutableStateOf<List<String>>(emptyList()) }
    var showModelPickerSheet by remember { mutableStateOf(false) }

    val selectedPreset = remember(selectedPresetId) { AiProviderPreset.fromId(selectedPresetId) }

    fun invalidateModelCache() {
        fetchedModels = emptyList()
    }

    fun buildDraftConfig(): CustomAiConfig = CustomAiConfig(
        enabled = enabled,
        presetId = selectedPresetId,
        baseUrl = baseUrl.trim(),
        apiKey = apiKey.trim(),
        modelName = modelName.trim()
    )

    fun triggerFetchModels(forceRefresh: Boolean = false) {
        if (isFetchingModels) return
        if (!forceRefresh && fetchedModels.isNotEmpty()) {
            showModelPickerSheet = true
            return
        }
        val currentUrl = baseUrl.trim()
        val currentKey = apiKey.trim()
        if (currentUrl.isEmpty()) {
            testResultSuccess = false
            testResultMessage = "请先填写 Base URL 再拉取模型"
            return
        }
        if (currentKey.isEmpty()) {
            testResultSuccess = false
            testResultMessage = "请先填写 API Key 再拉取模型"
            return
        }
        isFetchingModels = true
        testResultMessage = null
        testResultSuccess = null
        coroutineScope.launch {
            val res = CustomAiClient.fetchAvailableModels(currentUrl, currentKey)
            isFetchingModels = false
            res.onSuccess { list ->
                fetchedModels = list
                showModelPickerSheet = true
            }.onFailure { err ->
                testResultSuccess = false
                testResultMessage = err.message ?: "拉取模型失败，可手动输入模型名称"
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = CampusShapeTokens.extraLargeTop,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        dragHandle = { SettingsSheetDragBar() }
    ) {
        com.example.system.SyncDialogImmersiveSystemBars()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .atelierImeNavigationPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AtelierDimens.SheetHorizontalPadding)
                .padding(bottom = 28.dp)
                .testTag("custom_ai_config_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "AI 模型与 API 配置",
                        style = EmphasizedTypography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "兼容 OpenAI /chat/completions 协议，自带 Key 直连",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "关闭 AI 配置",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Enable toggle card
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = CampusShapeTokens.largeIncreased,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CampusShapeTokens.small)
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "启用自带大模型引擎",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "用于日程负荷感知拆解与群通知深度提取",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    MinimalistToggleSwitch(
                        checked = enabled,
                        onCheckedChange = { enabled = it },
                        modifier = Modifier.testTag("custom_ai_enabled_switch")
                    )
                }
            }

            // Provider preset capsules (5 core presets)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "常用服务商预设",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalFadingEdge()
                        .horizontalScroll(rememberScrollState())
                        .padding(end = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AiProviderPreset.entries.forEach { preset ->
                        val isSelected = selectedPreset == preset
                        Surface(
                            shape = CampusShapeTokens.pill,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(CampusShapeTokens.pill)
                                .clickable(role = Role.RadioButton) {
                                    if (selectedPresetId != preset.id) {
                                        invalidateModelCache()
                                    }
                                    selectedPresetId = preset.id
                                    testResultMessage = null
                                    testResultSuccess = null
                                    if (preset != AiProviderPreset.CUSTOM) {
                                        if (!hasManualBaseUrl || baseUrl.isBlank()) {
                                            baseUrl = preset.defaultBaseUrl
                                        }
                                        if (!hasManualModel || modelName.isBlank()) {
                                            modelName = preset.defaultModel
                                        }
                                    }
                                }
                                .testTag("ai_preset_${preset.id}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = preset.displayName,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
                Text(
                    text = selectedPreset.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Base URL input
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Base URL（HTTPS）",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                AtelierTextField(
                    value = baseUrl,
                    onValueChange = {
                        baseUrl = it
                        hasManualBaseUrl = !AiProviderPreset.isPresetDefaultBaseUrl(it)
                        testResultMessage = null
                        invalidateModelCache()
                    },
                    placeholder = selectedPreset.defaultBaseUrl.ifEmpty { "https://api.openai.com/v1" },
                    singleLine = true,
                    modifier = Modifier.testTag("ai_config_base_url_input")
                )
            }

            // API Key input with visibility toggle
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "API Key",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                AtelierTextField(
                    value = apiKey,
                    onValueChange = {
                        apiKey = it
                        testResultMessage = null
                        invalidateModelCache()
                    },
                    placeholder = "sk-...",
                    singleLine = true,
                    visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(
                            onClick = { showApiKey = !showApiKey },
                            modifier = Modifier.testTag("ai_config_toggle_key_visibility")
                        ) {
                            Icon(
                                imageVector = if (showApiKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = if (showApiKey) "隐藏 API Key" else "显示 API Key",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    modifier = Modifier.testTag("ai_config_api_key_input")
                )
            }

            // Model name input + on-demand Fetch Models pill
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "模型名称（Model）",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = CircleShape,
                        color = if (isFetchingModels) {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(CircleShape)
                            .clickable(
                                enabled = !isFetchingModels,
                                role = Role.Button,
                                onClick = { triggerFetchModels(forceRefresh = false) }
                            )
                            .testTag("ai_config_fetch_models_btn")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            if (isFetchingModels) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.CloudDownload,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = if (isFetchingModels) {
                                    "拉取中…"
                                } else if (fetchedModels.isNotEmpty()) {
                                    "选择模型（${fetchedModels.size}）"
                                } else {
                                    "拉取模型"
                                },
                                style = EmphasizedTypography.labelMedium,
                                color = if (isFetchingModels) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                },
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
                AtelierTextField(
                    value = modelName,
                    onValueChange = {
                        modelName = it
                        hasManualModel = !AiProviderPreset.isPresetDefaultModel(it)
                        testResultMessage = null
                    },
                    placeholder = selectedPreset.defaultModel.ifEmpty { "deepseek-chat / qwen-plus / gemini-2.5-flash" },
                    singleLine = true,
                    modifier = Modifier.testTag("ai_config_model_input")
                )
            }

            // Privacy statement
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.solidMutedTextOnSurface(0.65f),
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "API Key 仅保存在本机，直接请求所选接口，不经任何第三方中转",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.solidMutedTextOnSurface(0.68f)
                )
            }

            // Connection test / fetch status feedback
            if (!testResultMessage.isNullOrBlank()) {
                val isOk = testResultSuccess == true
                val extendedColors = LocalExtendedColors.current
                val bgColor = if (isOk) {
                    extendedColors.successContainer
                } else {
                    MaterialTheme.colorScheme.errorContainer
                }
                val fgColor = if (isOk) {
                    extendedColors.onSuccessContainer
                } else {
                    MaterialTheme.colorScheme.onErrorContainer
                }
                Surface(
                    shape = CampusShapeTokens.medium,
                    color = bgColor,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (isOk) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
                            contentDescription = null,
                            tint = fgColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = testResultMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = fgColor
                        )
                    }
                }
            }

            // Bottom action buttons: Test Connection + Save Config
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isTesting) {
                    Surface(
                        shape = CampusShapeTokens.pill,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("ai_config_test_btn")
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "测试中…",
                                style = EmphasizedTypography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                } else {
                    AtelierOutlinedButton(
                        text = "测试连接",
                        enabled = baseUrl.isNotBlank() && apiKey.isNotBlank() && modelName.isNotBlank(),
                        onClick = {
                            val draft = buildDraftConfig()
                            isTesting = true
                            testResultMessage = null
                            testResultSuccess = null
                            coroutineScope.launch {
                                val res = CustomAiClient.testConnection(draft)
                                isTesting = false
                                res.onSuccess { msg ->
                                    testResultSuccess = true
                                    testResultMessage = msg
                                }.onFailure { err ->
                                    testResultSuccess = false
                                    testResultMessage = err.message ?: "连接测试失败"
                                }
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ai_config_test_btn")
                    )
                }

                AtelierPrimaryButton(
                    text = "保存配置",
                    onClick = {
                        val draft = buildDraftConfig()
                        if (draft.baseUrl.isNotBlank() && !draft.baseUrl.startsWith("https://", ignoreCase = true)) {
                            testResultSuccess = false
                            testResultMessage = "出于安全限制，接口地址仅支持 HTTPS 协议（请以 https:// 开头）"
                            return@AtelierPrimaryButton
                        }
                        CustomAiConfig.save(context, draft)
                        onConfigSaved(draft)
                        onShowMessage(
                            if (draft.isConfigured) {
                                "已保存 ${draft.preset.displayName} 模型配置"
                            } else {
                                "已保存 AI 配置"
                            }
                        )
                        onDismiss()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ai_config_save_btn")
                )
            }
        }
    }

    if (showModelPickerSheet) {
        AiModelPickerBottomSheet(
            models = fetchedModels,
            currentModel = modelName.trim(),
            preset = selectedPreset,
            isRefreshing = isFetchingModels,
            onRefresh = { triggerFetchModels(forceRefresh = true) },
            onSelectModel = { picked ->
                modelName = picked
                hasManualModel = !AiProviderPreset.isPresetDefaultModel(picked)
                testResultMessage = null
                showModelPickerSheet = false
            },
            onDismiss = { showModelPickerSheet = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AiModelPickerBottomSheet(
    models: List<String>,
    currentModel: String,
    preset: AiProviderPreset,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onSelectModel: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var searchQuery by remember { mutableStateOf("") }
    var chatOnlyFilter by remember { mutableStateOf(true) }

    val sortedFilteredModels = remember(models, searchQuery, chatOnlyFilter, preset) {
        val base = if (chatOnlyFilter) {
            models.filter { CustomAiClient.isLikelyChatModel(it) }
        } else {
            models
        }
        val query = searchQuery.trim()
        val matched = if (query.isEmpty()) {
            base
        } else {
            base.filter { it.contains(query, ignoreCase = true) }
        }
        CustomAiClient.sortModelsForProvider(matched, preset)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = CampusShapeTokens.extraLargeTop,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        dragHandle = { SettingsSheetDragBar() }
    ) {
        com.example.system.SyncDialogImmersiveSystemBars()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .atelierImeNavigationPadding()
                .padding(horizontal = AtelierDimens.SheetHorizontalPadding)
                .padding(bottom = 20.dp)
                .testTag("ai_model_picker_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "选择模型",
                        style = EmphasizedTypography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "共获取 ${models.size} 个模型 · 点击即可填入",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onRefresh,
                    enabled = !isRefreshing,
                    modifier = Modifier.testTag("ai_model_picker_refresh_btn")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = "重新拉取模型列表",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "关闭模型选择",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            AtelierTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = "搜索模型名称（如 deepseek / qwen / gemini / gpt）",
                singleLine = true,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                },
                modifier = Modifier.testTag("ai_model_picker_search_input")
            )

            Surface(
                shape = CampusShapeTokens.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "仅看对话模型",
                            style = EmphasizedTypography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "自动过滤向量、语音合成、图像与审核专用模型",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    MinimalistToggleSwitch(
                        checked = chatOnlyFilter,
                        onCheckedChange = { chatOnlyFilter = it },
                        modifier = Modifier.testTag("ai_model_picker_chat_only_switch")
                    )
                }
            }

            if (sortedFilteredModels.isEmpty()) {
                Surface(
                    shape = CampusShapeTokens.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (searchQuery.isNotBlank()) {
                            "未找到包含「$searchQuery」的模型，可清空搜索词或关闭“仅看对话模型”查看全部。"
                        } else {
                            "当前筛选条件下暂无对话模型，可关闭“仅看对话模型”或返回手动输入。"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    contentPadding = PaddingValues(vertical = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(items = sortedFilteredModels, key = { it }) { modelId ->
                        val isSelected = modelId.equals(currentModel, ignoreCase = true)
                        Surface(
                            shape = CampusShapeTokens.medium,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .clip(CampusShapeTokens.medium)
                                .clickable(role = Role.RadioButton) { onSelectModel(modelId) }
                                .testTag("ai_model_option_$modelId")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = modelId,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                    ),
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isSelected) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = "已选中",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}
