package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.local.LocalMemoStore
import com.example.data.model.CategoryTag
import com.example.data.model.MemoItem
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class MemoRepository(
    private val db: FirebaseFirestore? = null,
    private val localStore: LocalMemoStore? = null
) {

    constructor(context: Context) : this(
        db = if (com.google.firebase.FirebaseApp.getApps(context.applicationContext).isNotEmpty()) {
            FirebaseFirestore.getInstance(
                context.applicationContext.getString(R.string.firestore_database_id)
            )
        } else {
            null
        },
        localStore = LocalMemoStore(context.applicationContext)
    )

    private fun currentAuthUid(): String? = runCatching {
        Firebase.auth.currentUser?.uid
    }.getOrNull()

    private fun isLocalMode(userId: String? = null): Boolean {
        return localStore != null && (db == null || userId == LocalMemoStore.LOCAL_USER_ID || currentAuthUid() == null)
    }

    private fun requireUserId(): String {
        if (localStore != null && db == null) {
            return LocalMemoStore.LOCAL_USER_ID
        }
        return currentAuthUid()
            ?: if (localStore != null) {
                LocalMemoStore.LOCAL_USER_ID
            } else {
                throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
            }
    }

    private fun requireDb(): FirebaseFirestore =
        checkNotNull(db) { "FirebaseFirestore is not initialized." }

    fun observeMemos(userId: String = requireUserId()): Flow<List<MemoItem>> = flow {
        if (isLocalMode(userId)) {
            emitAll(checkNotNull(localStore).observeMemos())
            return@flow
        }
        val path = "users/$userId/memos"
        emitAll(
            requireDb().collection("users").document(userId).collection("memos")
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        doc.toObject(MemoItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }.sortedWith(
                        compareBy<MemoItem> { it.isCompleted }
                            .thenBy { if (it.deadlineMillis > 0L) it.deadlineMillis else Long.MAX_VALUE }
                            .thenByDescending { it.priority }
                    )
                }
                .catch { error ->
                    if (error is Exception) {
                        handleFirestoreError(error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeCustomCategories(userId: String = requireUserId()): Flow<List<CategoryTag>> = flow {
        if (isLocalMode(userId)) {
            emitAll(checkNotNull(localStore).observeCustomCategories())
            return@flow
        }
        val path = "users/$userId/categories"
        emitAll(
            requireDb().collection("users").document(userId).collection("categories")
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        doc.toObject(CategoryTag::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
                }
                .catch { error ->
                    if (error is Exception) {
                        handleFirestoreError(error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun getUserMemos(userId: String = requireUserId()): Result<List<MemoItem>> = runCatching {
        if (isLocalMode(userId)) {
            return@runCatching checkNotNull(localStore).getMemosSnapshot()
        }
        val path = "users/$userId/memos"
        try {
            val snapshot = requireDb().collection("users").document(userId).collection("memos")
                .get()
                .await()
            snapshot.documents.mapNotNull { doc ->
                doc.toObject(MemoItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            throw e
        }
    }

    suspend fun getMemoById(targetUserId: String, memoId: String): Result<MemoItem?> = runCatching {
        if (isLocalMode(targetUserId)) {
            return@runCatching checkNotNull(localStore).getMemoById(memoId)
        }
        val docRef = requireDb().collection("users").document(targetUserId).collection("memos").document(memoId)
        try {
            val snapshot = docRef.get().await()
            snapshot.toObject(MemoItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docRef.path)
            throw e
        }
    }

    suspend fun createMemo(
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
    ): Result<String> = runCatching {
        val uid = requireUserId()
        if (isLocalMode(uid)) {
            return@runCatching checkNotNull(localStore).createMemo(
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
                focusedMinutes = focusedMinutes,
                estimatedPomodoros = estimatedPomodoros,
                projectId = projectId,
                projectTitle = projectTitle
            )
        }
        val memoId = UUID.randomUUID().toString()
        val docRef = requireDb().collection("users").document(uid).collection("memos").document(memoId)
        val payload = mapOf(
            "userId" to uid,
            "title" to title.trim().take(200).ifEmpty { "未命名备忘" },
            "plainContent" to plainContent.take(10000),
            "styleSpansJson" to styleSpansJson.take(20000),
            "imageUrisJson" to imageUrisJson.take(50000),
            "category" to category.take(50).ifEmpty { "课程作业" },
            "deadlineMillis" to deadlineMillis.coerceAtLeast(0L),
            "reminderMillis" to reminderMillis.coerceAtLeast(0L),
            "isCompleted" to isCompleted,
            "isPinnedToNotification" to isPinnedToNotification,
            "showInCountdown" to showInCountdown,
            "priority" to priority.coerceIn(0L, 3L),
            "focusedMinutes" to focusedMinutes.coerceAtLeast(0),
            "estimatedPomodoros" to estimatedPomodoros.coerceIn(0, 12),
            "projectId" to projectId.trim().take(100),
            "projectTitle" to projectTitle.trim().take(120),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        try {
            docRef.set(payload).await()
            memoId
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            throw e
        }
    }

    suspend fun updateMemo(memo: MemoItem): Result<Unit> = runCatching {
        val uid = requireUserId()
        require(memo.id.isNotBlank()) { "Memo ID must not be blank for update" }
        if (isLocalMode(uid)) {
            checkNotNull(localStore).updateMemo(memo)
            return@runCatching
        }
        val docRef = requireDb().collection("users").document(uid).collection("memos").document(memo.id)
        val updates = mapOf(
            "title" to memo.title.trim().take(200).ifEmpty { "未命名备忘" },
            "plainContent" to memo.plainContent.take(10000),
            "styleSpansJson" to memo.styleSpansJson.take(20000),
            "imageUrisJson" to memo.imageUrisJson.take(50000),
            "category" to memo.category.take(50).ifEmpty { "课程作业" },
            "deadlineMillis" to memo.deadlineMillis.coerceAtLeast(0L),
            "reminderMillis" to memo.reminderMillis.coerceAtLeast(0L),
            "isCompleted" to memo.isCompleted,
            "isPinnedToNotification" to memo.isPinnedToNotification,
            "priority" to memo.priority.coerceIn(0L, 3L),
            "focusedMinutes" to memo.focusedMinutes.coerceAtLeast(0),
            "estimatedPomodoros" to memo.estimatedPomodoros.coerceIn(0, 12),
            "projectId" to memo.projectId.trim().take(100),
            "projectTitle" to memo.projectTitle.trim().take(120),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        try {
            docRef.update(updates).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            throw e
        }
    }

    suspend fun toggleMemoCompletion(memoId: String, isCompleted: Boolean): Result<Unit> = runCatching {
        val uid = requireUserId()
        if (isLocalMode(uid)) {
            checkNotNull(localStore).toggleMemoCompletion(memoId, isCompleted)
            return@runCatching
        }
        val docRef = requireDb().collection("users").document(uid).collection("memos").document(memoId)
        try {
            docRef.update(
                mapOf(
                    "isCompleted" to isCompleted,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            throw e
        }
    }

    suspend fun toggleMemoPin(memoId: String, isPinned: Boolean): Result<Unit> = runCatching {
        val uid = requireUserId()
        if (isLocalMode(uid)) {
            checkNotNull(localStore).toggleMemoPin(memoId, isPinned)
            return@runCatching
        }
        val docRef = requireDb().collection("users").document(uid).collection("memos").document(memoId)
        try {
            docRef.update(
                mapOf(
                    "isPinnedToNotification" to isPinned,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            throw e
        }
    }

    suspend fun addFocusedMinutes(memoId: String, deltaMinutes: Int): Result<Unit> = runCatching {
        if (deltaMinutes <= 0) return@runCatching
        val uid = requireUserId()
        if (isLocalMode(uid)) {
            checkNotNull(localStore).addFocusedMinutes(memoId, deltaMinutes)
            return@runCatching
        }
        val docRef = requireDb().collection("users").document(uid).collection("memos").document(memoId)
        try {
            docRef.update(
                mapOf(
                    "focusedMinutes" to FieldValue.increment(deltaMinutes.toLong()),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            throw e
        }
    }

    suspend fun syncFocusedMinutesFromEngine(memoId: String, deltaMinutes: Int): Result<Unit> = runCatching {
        if (memoId.isBlank() || deltaMinutes <= 0) return@runCatching
        val uid = requireUserId()
        if (isLocalMode(uid)) {
            checkNotNull(localStore).applyFocusedMinutesInMemory(memoId, deltaMinutes)
            return@runCatching
        }
        val docRef = requireDb().collection("users").document(uid).collection("memos").document(memoId)
        try {
            docRef.update(
                mapOf(
                    "focusedMinutes" to FieldValue.increment(deltaMinutes.toLong()),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            throw e
        }
    }

    suspend fun deleteMemo(memoId: String): Result<Unit> = runCatching {
        val uid = requireUserId()
        if (isLocalMode(uid)) {
            checkNotNull(localStore).deleteMemo(memoId)
            return@runCatching
        }
        val docRef = requireDb().collection("users").document(uid).collection("memos").document(memoId)
        try {
            docRef.delete().await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            throw e
        }
    }

    suspend fun createCategory(name: String, colorHex: String): Result<String> = runCatching {
        val uid = requireUserId()
        if (isLocalMode(uid)) {
            return@runCatching checkNotNull(localStore).createCategory(name, colorHex)
        }
        val categoryId = UUID.randomUUID().toString()
        val docRef = requireDb().collection("users").document(uid).collection("categories").document(categoryId)
        val payload = mapOf(
            "userId" to uid,
            "name" to name.trim().take(30).ifEmpty { "自定义" },
            "colorHex" to colorHex.take(12).ifEmpty { "#2B3D34" },
            "createdAt" to FieldValue.serverTimestamp()
        )
        try {
            docRef.set(payload).await()
            categoryId
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            throw e
        }
    }

    suspend fun deleteCategory(categoryId: String): Result<Unit> = runCatching {
        val uid = requireUserId()
        if (isLocalMode(uid)) {
            checkNotNull(localStore).deleteCategory(categoryId)
            return@runCatching
        }
        val docRef = requireDb().collection("users").document(uid).collection("categories").document(categoryId)
        try {
            docRef.delete().await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            throw e
        }
    }

    suspend fun restoreDefaultCategories(): Result<Int> = runCatching {
        checkNotNull(localStore) { "本地存储未初始化" }.restoreDefaultCategories()
    }

    fun exportBackupJson(): String {
        return localStore?.exportBackupJson()
            ?: """{"schemaVersion":3,"memos":[],"categories":[],"focusSessions":[]}"""
    }

    suspend fun importBackupJson(rawJson: String): Result<Triple<Int, Int, Int>> = runCatching {
        checkNotNull(localStore) { "本地存储未初始化" }.importBackupJson(rawJson)
    }
}
