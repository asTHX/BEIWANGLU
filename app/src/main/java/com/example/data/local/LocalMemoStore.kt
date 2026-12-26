package com.example.data.local

import android.content.Context
import com.example.data.local.room.CampusDdlDatabase
import com.example.data.local.room.FocusSessionEntity
import com.example.data.local.room.toEntity
import com.example.data.model.CategoryTag
import com.example.data.model.MemoItem
import com.example.data.model.PresetCategories
import com.example.system.MemoTimeEngine
import com.example.ui.theme.CustomSeedColorEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Local device-first storage backed by Room SQLite Database with automatic
 * lossless migration from legacy SharedPreferences JSON records.
 */
class LocalMemoStore(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val roomDao = CampusDdlDatabase.getInstance(appContext).campusDdlDao()
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _memosFlow = MutableStateFlow<List<MemoItem>>(emptyList())
    private val _categoriesFlow = MutableStateFlow<List<CategoryTag>>(emptyList())
    private val _focusSessionsFlow = MutableStateFlow<List<FocusSessionEntity>>(emptyList())

    init {
        ensureSeededAndLoad()
        observeRoomStreams()
    }

    private fun observeRoomStreams() {
        ioScope.launch {
            migrateLegacyPrefsToRoomIfNeeded()
            launch {
                roomDao.observeAllMemos().collect { entities ->
                    val domainList = sortMemos(entities.map { it.toDomain() })
                    _memosFlow.value = domainList
                    writeMemosSnapshotToPrefs(domainList)
                }
            }
            launch {
                roomDao.observeAllCategories().collect { entities ->
                    val domainTags = entities.map { it.toDomain() }
                    if (domainTags.isNotEmpty() || prefs.getBoolean(KEY_CATEGORIES_INITIALIZED, false)) {
                        _categoriesFlow.value = domainTags
                        writeCategoriesSnapshotToPrefs(domainTags)
                    }
                }
            }
            launch {
                roomDao.observeAllFocusSessions().collect { sessions ->
                    _focusSessionsFlow.value = sessions
                }
            }
        }
    }

    private suspend fun migrateLegacyPrefsToRoomIfNeeded() = withContext(Dispatchers.IO) {
        if (prefs.getBoolean(KEY_ROOM_MIGRATED_V1, false)) return@withContext
        val legacyMemos = readMemosFromPrefs().filterNot { it.id.startsWith("seed_") }
        val existingRoomMemos = roomDao.getAllMemosSnapshot()
        if (existingRoomMemos.isEmpty() && legacyMemos.isNotEmpty()) {
            roomDao.upsertMemos(legacyMemos.map { it.toEntity() })
        }
        val existingRoomCats = roomDao.getAllCategoriesSnapshot()
        if (existingRoomCats.isEmpty()) {
            val legacyCats = readCategoriesFromPrefs().ifEmpty { PresetCategories.DEFAULT_LIST }
            roomDao.upsertCategories(
                legacyCats.mapIndexed { index, tag -> tag.toEntity(sortOrder = index) }
            )
        }
        prefs.edit().putBoolean(KEY_ROOM_MIGRATED_V1, true).apply()
    }

    fun observeMemos(): Flow<List<MemoItem>> = _memosFlow.asStateFlow().onStart {
        refreshFromPrefsOrRoom()
    }

    fun observeCustomCategories(): Flow<List<CategoryTag>> = _categoriesFlow.asStateFlow()

    fun getMemosSnapshot(): List<MemoItem> {
        val current = _memosFlow.value
        return if (current.isNotEmpty()) {
            current
        } else {
            sortMemos(readMemosFromPrefs().filterNot { it.id.startsWith("seed_") })
        }
    }

    suspend fun getMemosSnapshotAsync(): List<MemoItem> = withContext(Dispatchers.IO) {
        migrateLegacyPrefsToRoomIfNeeded()
        val entities = roomDao.getAllMemosSnapshot()
        if (entities.isNotEmpty()) {
            sortMemos(entities.map { it.toDomain() })
        } else {
            getMemosSnapshot()
        }
    }

    fun getMemoById(memoId: String): MemoItem? {
        return getMemosSnapshot().firstOrNull { it.id == memoId }
    }

    fun createMemo(
        title: String,
        plainContent: String = "",
        styleSpansJson: String = "[]",
        imageUrisJson: String = "[]",
        category: String = "个人",
        isAllDay: Boolean = false,
        startTimeMillis: Long = 0L,
        deadlineMillis: Long = 0L,
        reminderMillis: Long = 0L,
        reminderOffsetMinutes: Int = 5,
        reminderMode: String = "NOTIFICATION",
        repeatRule: String = "一次性日程",
        location: String = "",
        isCompleted: Boolean = false,
        isPinnedToNotification: Boolean = false,
        showInCountdown: Boolean = true,
        priority: Long = 1L,
        focusedMinutes: Int = 0,
        estimatedPomodoros: Int = 0,
        projectId: String = "",
        projectTitle: String = ""
    ): String {
        val memoId = UUID.randomUUID().toString()
        val rawItem = MemoItem(
            id = memoId,
            userId = LOCAL_USER_ID,
            title = title.trim().take(200).ifEmpty { "未命名备忘" },
            plainContent = plainContent.take(10000),
            styleSpansJson = styleSpansJson.take(20000),
            imageUrisJson = imageUrisJson.take(50000),
            category = category.take(50).ifEmpty { "个人" },
            isAllDay = isAllDay,
            startTimeMillis = startTimeMillis.coerceAtLeast(0L),
            deadlineMillis = deadlineMillis.coerceAtLeast(0L),
            reminderMillis = reminderMillis.coerceAtLeast(0L),
            reminderOffsetMinutes = reminderOffsetMinutes,
            reminderMode = reminderMode,
            repeatRule = repeatRule,
            location = location.trim().take(200),
            isCompleted = isCompleted,
            isPinnedToNotification = isPinnedToNotification,
            showInCountdown = showInCountdown,
            priority = priority.coerceIn(0L, 3L),
            focusedMinutes = focusedMinutes.coerceAtLeast(0),
            estimatedPomodoros = estimatedPomodoros.coerceIn(0, 12),
            projectId = projectId.trim().take(100),
            projectTitle = projectTitle.trim().take(120)
        )
        val newItem = MemoTimeEngine.normalizeMemoBounds(rawItem)
        val updated = sortMemos(_memosFlow.value + newItem)
        saveMemosInternal(updated)
        ioScope.launch {
            roomDao.upsertMemo(newItem.toEntity())
        }
        return memoId
    }

    fun updateMemo(memo: MemoItem) {
        val current = _memosFlow.value.toMutableList()
        val index = current.indexOfFirst { it.id == memo.id }
        val normalized = MemoTimeEngine.normalizeMemoBounds(
            memo.copy(
                userId = LOCAL_USER_ID,
                title = memo.title.trim().take(200).ifEmpty { "未命名备忘" },
                plainContent = memo.plainContent.take(10000),
                styleSpansJson = memo.styleSpansJson.take(20000),
                imageUrisJson = memo.imageUrisJson.take(50000),
                category = memo.category.take(50).ifEmpty { "个人" },
                startTimeMillis = memo.startTimeMillis.coerceAtLeast(0L),
                deadlineMillis = memo.deadlineMillis.coerceAtLeast(0L),
                reminderMillis = memo.reminderMillis.coerceAtLeast(0L),
                location = memo.location.trim().take(200),
                priority = memo.priority.coerceIn(0L, 3L),
                focusedMinutes = memo.focusedMinutes.coerceAtLeast(0),
                estimatedPomodoros = memo.estimatedPomodoros.coerceIn(0, 12),
                projectId = memo.projectId.trim().take(100),
                projectTitle = memo.projectTitle.trim().take(120)
            )
        )
        if (index >= 0) {
            current[index] = normalized
        } else {
            current.add(normalized)
        }
        saveMemosInternal(sortMemos(current))
        ioScope.launch {
            roomDao.upsertMemo(normalized.toEntity())
        }
    }

    fun toggleMemoCompletion(memoId: String, isCompleted: Boolean) {
        val baseList = getMemosSnapshot()
        val updated = baseList.map { item ->
            if (item.id == memoId) item.copy(isCompleted = isCompleted) else item
        }
        saveMemosInternal(sortMemos(updated))
        ioScope.launch {
            roomDao.updateCompletion(memoId, isCompleted)
        }
    }

    fun toggleMemoPin(memoId: String, isPinned: Boolean) {
        val baseList = getMemosSnapshot()
        val updated = baseList.map { item ->
            if (item.id == memoId) item.copy(isPinnedToNotification = isPinned) else item
        }
        saveMemosInternal(sortMemos(updated))
        ioScope.launch {
            roomDao.updatePin(memoId, isPinned)
        }
    }

    fun addFocusedMinutes(memoId: String, deltaMinutes: Int) {
        if (deltaMinutes <= 0) return
        applyFocusedMinutesInMemory(memoId, deltaMinutes)
        ioScope.launch {
            roomDao.addFocusedMinutes(memoId, deltaMinutes)
        }
    }

    /**
     * Immediately reflects a Room-persisted focusedMinutes increment inside the in-memory StateFlow
     * (used when PomodoroTimerEngine has already persisted to Room so Home cards update instantly
     * without double-incrementing SQLite).
     */
    fun applyFocusedMinutesInMemory(memoId: String, deltaMinutes: Int) {
        if (memoId.isBlank() || deltaMinutes <= 0) return
        val baseList = getMemosSnapshot()
        var changed = false
        val updated = baseList.map { item ->
            if (item.id == memoId) {
                changed = true
                item.copy(focusedMinutes = (item.focusedMinutes + deltaMinutes).coerceAtLeast(0))
            } else {
                item
            }
        }
        if (changed) {
            saveMemosInternal(sortMemos(updated))
        }
    }

    fun deleteMemo(memoId: String) {
        val updated = getMemosSnapshot().filterNot { it.id == memoId }
        saveMemosInternal(sortMemos(updated))
        ioScope.launch {
            roomDao.deleteMemoById(memoId)
        }
    }

    fun createCategory(name: String, colorHex: String): String {
        val categoryId = UUID.randomUUID().toString()
        val tag = CategoryTag(
            id = categoryId,
            userId = LOCAL_USER_ID,
            name = name.trim().take(30).ifEmpty { "自定义" },
            colorHex = colorHex.take(12).ifEmpty { "#F3F9F5" }
        )
        val updated = _categoriesFlow.value.filterNot { it.name == tag.name } + tag
        saveCategoriesInternal(updated)
        ioScope.launch {
            roomDao.upsertCategory(tag.toEntity(sortOrder = updated.size))
        }
        return categoryId
    }

    fun deleteCategory(categoryIdOrName: String) {
        val updated = _categoriesFlow.value.filterNot {
            it.id == categoryIdOrName || it.name == categoryIdOrName
        }
        saveCategoriesInternal(updated)
        ioScope.launch {
            roomDao.deleteCategoryByIdOrName(categoryIdOrName)
        }
    }

    fun restoreDefaultCategories(): Int {
        val existingNames = _categoriesFlow.value.map { it.name }.toSet()
        val missingPresets = PresetCategories.DEFAULT_LIST.filter { it.name !in existingNames }
        val merged = (PresetCategories.DEFAULT_LIST + _categoriesFlow.value.filter {
            it.name !in PresetCategories.DEFAULT_LIST.map { p -> p.name }
        }).distinctBy { it.name }
        saveCategoriesInternal(merged)
        ioScope.launch {
            roomDao.upsertCategories(
                merged.mapIndexed { idx, tag -> tag.toEntity(sortOrder = idx) }
            )
        }
        return missingPresets.size
    }

    fun exportBackupJson(): String {
        val memos = getMemosSnapshot()
        val categories = _categoriesFlow.value.ifEmpty {
            readCategoriesFromPrefs().ifEmpty { PresetCategories.DEFAULT_LIST }
        }
        val focusSessions = _focusSessionsFlow.value
        val root = JSONObject()
        root.put("schemaVersion", 5)
        root.put("exportedAtMillis", System.currentTimeMillis())

        val memosArray = JSONArray()
        memos.forEach { item ->
            memosArray.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("userId", item.userId)
                    put("title", item.title)
                    put("plainContent", item.plainContent)
                    put("styleSpansJson", item.styleSpansJson)
                    put("imageUrisJson", item.imageUrisJson)
                    put("category", item.category)
                    put("isAllDay", item.isAllDay)
                    put("startTimeMillis", item.startTimeMillis)
                    put("deadlineMillis", item.deadlineMillis)
                    put("reminderMillis", item.reminderMillis)
                    put("reminderOffsetMinutes", item.reminderOffsetMinutes)
                    put("reminderMode", item.reminderMode)
                    put("repeatRule", item.repeatRule)
                    put("location", item.location)
                    put("isCompleted", item.isCompleted)
                    put("isPinnedToNotification", item.isPinnedToNotification)
                    put("showInCountdown", item.showInCountdown)
                    put("priority", item.priority)
                    put("focusedMinutes", item.focusedMinutes)
                    put("estimatedPomodoros", item.estimatedPomodoros)
                    put("projectId", item.projectId)
                    put("projectTitle", item.projectTitle)
                }
            )
        }
        root.put("memos", memosArray)

        val catsArray = JSONArray()
        categories.forEach { tag ->
            catsArray.put(
                JSONObject().apply {
                    put("id", tag.id)
                    put("userId", tag.userId)
                    put("name", tag.name)
                    put("colorHex", tag.colorHex)
                }
            )
        }
        root.put("categories", catsArray)

        val focusArray = JSONArray()
        focusSessions.forEach { session ->
            focusArray.put(
                JSONObject().apply {
                    put("id", session.id)
                    put("memoId", session.memoId)
                    put("taskTitle", session.taskTitle)
                    put("category", session.category)
                    put("timerMode", session.timerMode)
                    put("plannedMinutes", session.plannedMinutes)
                    put("actualMinutes", session.actualMinutes)
                    put("startTimeMillis", session.startTimeMillis)
                    put("endTimeMillis", session.endTimeMillis)
                    put("status", session.status)
                    put("abandonReason", session.abandonReason)
                    put("reflectionNote", session.reflectionNote)
                    put("distractionCount", session.distractionCount)
                }
            )
        }
        root.put("focusSessions", focusArray)
        runCatching {
            val themePrefs = appContext.getSharedPreferences(THEME_PREFS_NAME, Context.MODE_PRIVATE)
            val appPrefs = com.example.ui.settings.AppPreferencesState.load(themePrefs)
            if (themePrefs.contains("custom_seed_color")) {
                val seedArgb = themePrefs.getInt("custom_seed_color", CustomSeedColorEngine.DEFAULT_SEED_ARGB)
                root.put("custom_seed_color", CustomSeedColorEngine.formatHex(seedArgb))
            }
            root.put("preferences", com.example.ui.settings.AppPreferencesState.toPreferencesJson(appPrefs))
        }
        return root.toString(2)
    }

    fun importBackupJson(rawJson: String): Triple<Int, Int, Int> {
        val trimmed = rawJson.trim()
        require(trimmed.isNotEmpty()) { "备份内容不能为空" }

        val importedMemos = mutableListOf<MemoItem>()
        val importedCategories = mutableListOf<CategoryTag>()
        val importedFocusSessions = mutableListOf<FocusSessionEntity>()

        if (trimmed.startsWith("[")) {
            val array = JSONArray(trimmed)
            for (i in 0 until array.length()) {
                importedMemos.add(parseMemoJsonObject(array.getJSONObject(i)))
            }
        } else {
            val root = JSONObject(trimmed)
            val memosArray = root.optJSONArray("memos") ?: JSONArray()
            for (i in 0 until memosArray.length()) {
                importedMemos.add(parseMemoJsonObject(memosArray.getJSONObject(i)))
            }
            val catsArray = root.optJSONArray("categories") ?: JSONArray()
            for (i in 0 until catsArray.length()) {
                val obj = catsArray.getJSONObject(i)
                importedCategories.add(
                    CategoryTag(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        userId = LOCAL_USER_ID,
                        name = obj.optString("name", "自定义").trim().take(30).ifEmpty { "自定义" },
                        colorHex = obj.optString("colorHex", "#F3F9F5").take(12).ifEmpty { "#F3F9F5" }
                    )
                )
            }
            val focusArray = root.optJSONArray("focusSessions") ?: JSONArray()
            for (i in 0 until focusArray.length()) {
                val obj = focusArray.optJSONObject(i) ?: continue
                val endMs = obj.optLong("endTimeMillis", System.currentTimeMillis())
                val actualMins = obj.optInt("actualMinutes", 25).coerceAtLeast(0)
                val startMs = obj.optLong(
                    "startTimeMillis",
                    (endMs - actualMins.coerceAtLeast(1) * 60_000L).coerceAtLeast(0L)
                )
                importedFocusSessions.add(
                    FocusSessionEntity(
                        id = obj.optString("id", UUID.randomUUID().toString())
                            .ifBlank { UUID.randomUUID().toString() },
                        memoId = obj.optString("memoId", ""),
                        taskTitle = obj.optString("taskTitle", "自由专注自习").take(200).ifBlank { "自由专注自习" },
                        category = obj.optString("category", "自由自习").take(50).ifBlank { "自由自习" },
                        timerMode = obj.optString("timerMode", "COUNTDOWN").ifBlank { "COUNTDOWN" },
                        plannedMinutes = obj.optInt("plannedMinutes", actualMins.coerceAtLeast(1)).coerceAtLeast(0),
                        actualMinutes = actualMins,
                        startTimeMillis = startMs,
                        endTimeMillis = endMs,
                        status = obj.optString("status", "COMPLETED").ifBlank { "COMPLETED" },
                        abandonReason = obj.optString("abandonReason", "").take(100),
                        reflectionNote = obj.optString("reflectionNote", "").take(300),
                        distractionCount = obj.optInt("distractionCount", 0).coerceAtLeast(0)
                    )
                )
            }
            // Optional theme custom_seed_color & Round 7 customization preferences
            // (safely ignored if absent in legacy backups or malformed)
            runCatching {
                val themePrefs = appContext.getSharedPreferences(THEME_PREFS_NAME, Context.MODE_PRIVATE)
                var currentPrefs = com.example.ui.settings.AppPreferencesState.load(themePrefs)
                var changed = false

                if (root.has("custom_seed_color") && !root.isNull("custom_seed_color")) {
                    val rawVal = root.opt("custom_seed_color")
                    val parsedArgb = when (rawVal) {
                        is String -> CustomSeedColorEngine.parseHexOrNull(rawVal)
                        is Number -> (0xFF shl 24) or (rawVal.toInt() and 0xFFFFFF)
                        else -> null
                    }
                    if (parsedArgb != null) {
                        currentPrefs = currentPrefs.copy(customSeedColor = parsedArgb)
                        changed = true
                    }
                }

                val prefsObj = root.optJSONObject("preferences")
                if (prefsObj != null) {
                    currentPrefs = com.example.ui.settings.AppPreferencesState.mergeFromPreferencesJson(
                        current = currentPrefs,
                        obj = prefsObj
                    )
                    changed = true
                }

                if (changed) {
                    com.example.ui.settings.AppPreferencesState.save(themePrefs, currentPrefs)
                }
            }
        }

        val mergedMemosMap = getMemosSnapshot().associateBy { it.id }.toMutableMap()
        importedMemos.forEach { item ->
            mergedMemosMap[item.id] = item
        }
        val finalMemos = sortMemos(mergedMemosMap.values.toList())
        saveMemosInternal(finalMemos)

        val currentCats = _categoriesFlow.value.ifEmpty { PresetCategories.DEFAULT_LIST }
        val mergedCats = (currentCats + importedCategories).distinctBy { it.name }
        saveCategoriesInternal(mergedCats)

        ioScope.launch {
            if (finalMemos.isNotEmpty()) {
                roomDao.upsertMemos(finalMemos.map { it.toEntity() })
            }
            if (mergedCats.isNotEmpty()) {
                roomDao.upsertCategories(
                    mergedCats.mapIndexed { idx, tag -> tag.toEntity(sortOrder = idx) }
                )
            }
            if (importedFocusSessions.isNotEmpty()) {
                roomDao.upsertFocusSessions(importedFocusSessions)
            }
        }
        return Triple(importedMemos.size, importedCategories.size, importedFocusSessions.size)
    }

    private fun parseMemoJsonObject(obj: JSONObject): MemoItem {
        val deadline = obj.optLong("deadlineMillis", 0L)
        return MemoItem(
            id = obj.optString("id", UUID.randomUUID().toString()).ifBlank { UUID.randomUUID().toString() },
            userId = LOCAL_USER_ID,
            title = obj.optString("title", "未命名备忘").trim().take(200).ifEmpty { "未命名备忘" },
            plainContent = obj.optString("plainContent", "").take(10000),
            styleSpansJson = obj.optString("styleSpansJson", "[]").take(20000),
            imageUrisJson = obj.optString("imageUrisJson", "[]").take(50000),
            category = obj.optString("category", "个人").take(50).ifEmpty { "个人" },
            isAllDay = obj.optBoolean("isAllDay", false),
            startTimeMillis = obj.optLong(
                "startTimeMillis",
                if (deadline > 3600_000L) deadline - 3600_000L else 0L
            ),
            deadlineMillis = deadline,
            reminderMillis = obj.optLong("reminderMillis", 0L),
            reminderOffsetMinutes = obj.optInt("reminderOffsetMinutes", 5),
            reminderMode = obj.optString("reminderMode", "NOTIFICATION"),
            repeatRule = obj.optString("repeatRule", "一次性日程"),
            location = obj.optString("location", "").trim().take(200),
            isCompleted = obj.optBoolean("isCompleted", false),
            isPinnedToNotification = obj.optBoolean("isPinnedToNotification", false),
            showInCountdown = obj.optBoolean("showInCountdown", true),
            priority = obj.optLong("priority", 1L).coerceIn(0L, 3L),
            focusedMinutes = obj.optInt("focusedMinutes", 0).coerceAtLeast(0),
            estimatedPomodoros = obj.optInt("estimatedPomodoros", 0).coerceIn(0, 12),
            projectId = obj.optString("projectId", "").trim().take(100),
            projectTitle = obj.optString("projectTitle", "").trim().take(120)
        )
    }

    fun refreshFromPrefsOrRoom() {
        val loaded = readMemosFromPrefs().filterNot { it.id.startsWith("seed_") }
        if (loaded.isNotEmpty() || _memosFlow.value.isEmpty()) {
            _memosFlow.value = sortMemos(loaded)
        }
    }

    private fun ensureSeededAndLoad() {
        val loaded = readMemosFromPrefs()
        val userOnlyMemos = loaded.filterNot { it.id.startsWith("seed_") }
        if (userOnlyMemos.size != loaded.size) {
            saveMemosInternal(sortMemos(userOnlyMemos))
        } else {
            _memosFlow.value = sortMemos(userOnlyMemos)
        }

        val categoriesInitialized = prefs.getBoolean(KEY_CATEGORIES_INITIALIZED, false)
        val storedCategories = readCategoriesFromPrefs()
        if (!categoriesInitialized) {
            val merged = (PresetCategories.DEFAULT_LIST + storedCategories)
                .distinctBy { it.name }
            prefs.edit().putBoolean(KEY_CATEGORIES_INITIALIZED, true).apply()
            saveCategoriesInternal(merged)
        } else {
            _categoriesFlow.value = storedCategories
        }
    }

    private fun sortMemos(list: List<MemoItem>): List<MemoItem> {
        return list.map { MemoTimeEngine.normalizeMemoBounds(it) }.sortedWith(
            compareBy<MemoItem> { it.isCompleted }
                .thenBy {
                    val eff = MemoTimeEngine.effectiveDeadlineMillis(it)
                    if (eff > 0L) eff else Long.MAX_VALUE
                }
                .thenByDescending { it.priority }
        )
    }

    private fun saveMemosInternal(list: List<MemoItem>) {
        _memosFlow.value = list
        ioScope.launch {
            writeMemosSnapshotToPrefs(list)
        }
    }

    private fun writeMemosSnapshotToPrefs(list: List<MemoItem>) {
        val array = JSONArray()
        list.forEach { item ->
            val obj = JSONObject().apply {
                put("id", item.id)
                put("userId", item.userId)
                put("title", item.title)
                put("plainContent", item.plainContent)
                put("styleSpansJson", item.styleSpansJson)
                put("imageUrisJson", item.imageUrisJson)
                put("category", item.category)
                put("isAllDay", item.isAllDay)
                put("startTimeMillis", item.startTimeMillis)
                put("deadlineMillis", item.deadlineMillis)
                put("reminderMillis", item.reminderMillis)
                put("reminderOffsetMinutes", item.reminderOffsetMinutes)
                put("reminderMode", item.reminderMode)
                put("repeatRule", item.repeatRule)
                put("location", item.location)
                put("isCompleted", item.isCompleted)
                put("isPinnedToNotification", item.isPinnedToNotification)
                put("showInCountdown", item.showInCountdown)
                put("priority", item.priority)
                put("focusedMinutes", item.focusedMinutes)
                put("estimatedPomodoros", item.estimatedPomodoros)
                put("projectId", item.projectId)
                put("projectTitle", item.projectTitle)
            }
            array.put(obj)
        }
        prefs.edit().putString(KEY_MEMOS_JSON, array.toString()).apply()
    }

    private fun readMemosFromPrefs(): List<MemoItem> {
        val raw = prefs.getString(KEY_MEMOS_JSON, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            val result = mutableListOf<MemoItem>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val deadline = obj.optLong("deadlineMillis", 0L)
                result.add(
                    MemoItem(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        userId = obj.optString("userId", LOCAL_USER_ID),
                        title = obj.optString("title", "未命名备忘"),
                        plainContent = obj.optString("plainContent", ""),
                        styleSpansJson = obj.optString("styleSpansJson", "[]"),
                        imageUrisJson = obj.optString("imageUrisJson", "[]"),
                        category = obj.optString("category", "个人"),
                        isAllDay = obj.optBoolean("isAllDay", false),
                        startTimeMillis = obj.optLong("startTimeMillis", if (deadline > 3600_000L) deadline - 3600_000L else 0L),
                        deadlineMillis = deadline,
                        reminderMillis = obj.optLong("reminderMillis", 0L),
                        reminderOffsetMinutes = obj.optInt("reminderOffsetMinutes", 5),
                        reminderMode = obj.optString("reminderMode", "NOTIFICATION"),
                        repeatRule = obj.optString("repeatRule", "一次性日程"),
                        location = obj.optString("location", ""),
                        isCompleted = obj.optBoolean("isCompleted", false),
                        isPinnedToNotification = obj.optBoolean("isPinnedToNotification", false),
                        showInCountdown = obj.optBoolean("showInCountdown", true),
                        priority = obj.optLong("priority", 1L),
                        focusedMinutes = obj.optInt("focusedMinutes", 0).coerceAtLeast(0),
                        estimatedPomodoros = obj.optInt("estimatedPomodoros", 0).coerceIn(0, 12),
                        projectId = obj.optString("projectId", "").trim().take(100),
                        projectTitle = obj.optString("projectTitle", "").trim().take(120)
                    )
                )
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveCategoriesInternal(list: List<CategoryTag>) {
        _categoriesFlow.value = list
        ioScope.launch {
            writeCategoriesSnapshotToPrefs(list)
        }
    }

    private fun writeCategoriesSnapshotToPrefs(list: List<CategoryTag>) {
        val array = JSONArray()
        list.forEach { tag ->
            val obj = JSONObject().apply {
                put("id", tag.id)
                put("userId", tag.userId)
                put("name", tag.name)
                put("colorHex", tag.colorHex)
            }
            array.put(obj)
        }
        prefs.edit().putString(KEY_CATEGORIES_JSON, array.toString()).apply()
    }

    private fun readCategoriesFromPrefs(): List<CategoryTag> {
        val raw = prefs.getString(KEY_CATEGORIES_JSON, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            val result = mutableListOf<CategoryTag>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                result.add(
                    CategoryTag(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        userId = obj.optString("userId", LOCAL_USER_ID),
                        name = obj.optString("name", "自定义"),
                        colorHex = obj.optString("colorHex", "#2B3D34")
                    )
                )
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }

    companion object {
        const val LOCAL_USER_ID = "local_campus_student"
        private const val PREFS_NAME = "campus_ddl_local_store_v1"
        private const val THEME_PREFS_NAME = "campus_ddl_theme_prefs"
        private const val KEY_CATEGORIES_INITIALIZED = "categories_initialized_v2"
        private const val KEY_ROOM_MIGRATED_V1 = "migrated_to_room_v1"
        private const val KEY_MEMOS_JSON = "memos_json"
        private const val KEY_CATEGORIES_JSON = "categories_json"

        /**
         * Lightweight direct Room snapshot read for BroadcastReceivers & WorkManager workers.
         * Avoids instantiating [LocalMemoStore] and spawning long-lived Room flow collectors.
         */
        suspend fun readMemosSnapshotDirect(context: Context): List<MemoItem> = withContext(Dispatchers.IO) {
            val appCtx = context.applicationContext
            val dao = CampusDdlDatabase.getInstance(appCtx).campusDdlDao()
            val entities = dao.getAllMemosSnapshot()
            if (entities.isNotEmpty()) {
                sortMemosDirect(entities.map { it.toDomain() })
            } else {
                // Fallback to legacy prefs only if Room hasn't been populated yet
                val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val raw = prefs.getString(KEY_MEMOS_JSON, null)
                if (raw.isNullOrBlank()) emptyList() else LocalMemoStore(appCtx).getMemosSnapshotAsync()
            }
        }

        /**
         * Synchronously awaits Room upsert so BroadcastReceivers can safely call pendingResult.finish()
         * and immediately read fresh updated data without race conditions.
         */
        suspend fun updateMemoDirect(context: Context, memo: MemoItem) = withContext(Dispatchers.IO) {
            val appCtx = context.applicationContext
            val dao = CampusDdlDatabase.getInstance(appCtx).campusDdlDao()
            val normalized = MemoTimeEngine.normalizeMemoBounds(
                memo.copy(
                    userId = LOCAL_USER_ID,
                    title = memo.title.trim().take(200).ifEmpty { "未命名备忘" },
                    plainContent = memo.plainContent.take(10000),
                    styleSpansJson = memo.styleSpansJson.take(20000),
                    imageUrisJson = memo.imageUrisJson.take(50000),
                    category = memo.category.take(50).ifEmpty { "个人" },
                    startTimeMillis = memo.startTimeMillis.coerceAtLeast(0L),
                    deadlineMillis = memo.deadlineMillis.coerceAtLeast(0L),
                    reminderMillis = memo.reminderMillis.coerceAtLeast(0L),
                    location = memo.location.trim().take(200),
                    priority = memo.priority.coerceIn(0L, 3L),
                    focusedMinutes = memo.focusedMinutes.coerceAtLeast(0),
                    estimatedPomodoros = memo.estimatedPomodoros.coerceIn(0, 12),
                    projectId = memo.projectId.trim().take(100),
                    projectTitle = memo.projectTitle.trim().take(120)
                )
            )
            dao.upsertMemo(normalized.toEntity())
        }

        /**
         * Synchronously awaits Room completion toggle for notification quick actions.
         */
        suspend fun toggleMemoCompletionDirect(
            context: Context,
            memoId: String,
            isCompleted: Boolean
        ) = withContext(Dispatchers.IO) {
            val appCtx = context.applicationContext
            val dao = CampusDdlDatabase.getInstance(appCtx).campusDdlDao()
            dao.updateCompletion(memoId, isCompleted)
        }

        private fun sortMemosDirect(list: List<MemoItem>): List<MemoItem> {
            return list.sortedWith(
                compareBy<MemoItem> { it.isCompleted }
                    .thenBy {
                        val eff = MemoTimeEngine.effectiveDeadlineMillis(it)
                        if (eff > 0L) eff else Long.MAX_VALUE
                    }
                    .thenByDescending { it.priority }
            )
        }
    }
}
