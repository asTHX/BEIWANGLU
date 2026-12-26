package com.example.data.local.room

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.CategoryTag
import com.example.data.model.MemoItem
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "memos")
data class MemoEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val title: String,
    val plainContent: String,
    val styleSpansJson: String,
    val imageUrisJson: String,
    val category: String,
    val isAllDay: Boolean,
    val startTimeMillis: Long,
    val deadlineMillis: Long,
    val reminderMillis: Long,
    val reminderOffsetMinutes: Int,
    val reminderMode: String,
    val repeatRule: String,
    val location: String,
    val isCompleted: Boolean,
    val isPinnedToNotification: Boolean,
    val priority: Long,
    val showInCountdown: Boolean = true,
    val focusedMinutes: Int = 0,
    val estimatedPomodoros: Int = 0,
    val projectId: String = "",
    val projectTitle: String = "",
    val lastNotifiedStageMillis: Long = 0L,
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    fun toDomain(): MemoItem = MemoItem(
        id = id,
        userId = userId,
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

fun MemoItem.toEntity(
    lastNotifiedStageMillis: Long = 0L,
    updatedAtMillis: Long = System.currentTimeMillis()
): MemoEntity = MemoEntity(
    id = id,
    userId = userId,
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
    priority = priority,
    showInCountdown = showInCountdown,
    focusedMinutes = focusedMinutes,
    estimatedPomodoros = estimatedPomodoros,
    projectId = projectId,
    projectTitle = projectTitle,
    lastNotifiedStageMillis = lastNotifiedStageMillis,
    updatedAtMillis = updatedAtMillis
)

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val name: String,
    val colorHex: String,
    val sortOrder: Int = 0
) {
    fun toDomain(): CategoryTag = CategoryTag(
        id = id,
        userId = userId,
        name = name,
        colorHex = colorHex
    )
}

fun CategoryTag.toEntity(sortOrder: Int = 0): CategoryEntity = CategoryEntity(
    id = id,
    userId = userId,
    name = name,
    colorHex = colorHex,
    sortOrder = sortOrder
)

@Entity(tableName = "focus_sessions")
data class FocusSessionEntity(
    @PrimaryKey val id: String,
    val memoId: String = "",
    val taskTitle: String,
    val category: String,
    val timerMode: String,
    val plannedMinutes: Int,
    val actualMinutes: Int,
    val startTimeMillis: Long,
    val endTimeMillis: Long,
    val status: String,
    val abandonReason: String = "",
    val reflectionNote: String = "",
    val distractionCount: Int = 0
)

@Dao
interface CampusDdlDao {
    @Query(
        """
        SELECT * FROM memos
        ORDER BY isCompleted ASC,
                 CASE WHEN deadlineMillis > 0 THEN deadlineMillis ELSE 9223372036854775807 END ASC,
                 priority DESC
        """
    )
    fun observeAllMemos(): Flow<List<MemoEntity>>

    @Query(
        """
        SELECT * FROM memos
        ORDER BY isCompleted ASC,
                 CASE WHEN deadlineMillis > 0 THEN deadlineMillis ELSE 9223372036854775807 END ASC,
                 priority DESC
        """
    )
    suspend fun getAllMemosSnapshot(): List<MemoEntity>

    @Query("SELECT * FROM memos WHERE id = :memoId LIMIT 1")
    suspend fun getMemoById(memoId: String): MemoEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMemo(entity: MemoEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMemos(entities: List<MemoEntity>)

    @Query("UPDATE memos SET isCompleted = :isCompleted, updatedAtMillis = :updatedAtMillis WHERE id = :memoId")
    suspend fun updateCompletion(memoId: String, isCompleted: Boolean, updatedAtMillis: Long = System.currentTimeMillis())

    @Query("UPDATE memos SET isPinnedToNotification = :isPinned, updatedAtMillis = :updatedAtMillis WHERE id = :memoId")
    suspend fun updatePin(memoId: String, isPinned: Boolean, updatedAtMillis: Long = System.currentTimeMillis())

    @Query("UPDATE memos SET lastNotifiedStageMillis = :notifiedMillis WHERE id = :memoId")
    suspend fun updateLastNotifiedStage(memoId: String, notifiedMillis: Long)

    @Query("UPDATE memos SET focusedMinutes = focusedMinutes + :deltaMinutes, updatedAtMillis = :updatedAtMillis WHERE id = :memoId")
    suspend fun addFocusedMinutes(memoId: String, deltaMinutes: Int, updatedAtMillis: Long = System.currentTimeMillis())

    @Query("DELETE FROM memos WHERE id = :memoId")
    suspend fun deleteMemoById(memoId: String)

    @Query("SELECT * FROM categories ORDER BY sortOrder ASC, name ASC")
    fun observeAllCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY sortOrder ASC, name ASC")
    suspend fun getAllCategoriesSnapshot(): List<CategoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategory(entity: CategoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategories(entities: List<CategoryEntity>)

    @Query("DELETE FROM categories WHERE id = :target OR name = :target")
    suspend fun deleteCategoryByIdOrName(target: String)

    @Query("SELECT * FROM focus_sessions ORDER BY endTimeMillis DESC")
    fun observeAllFocusSessions(): Flow<List<FocusSessionEntity>>

    @Query("SELECT * FROM focus_sessions ORDER BY endTimeMillis DESC")
    suspend fun getAllFocusSessionsSnapshot(): List<FocusSessionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFocusSession(entity: FocusSessionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFocusSessions(entities: List<FocusSessionEntity>)

    @Query("UPDATE focus_sessions SET reflectionNote = :reflectionNote WHERE id = :sessionId")
    suspend fun updateFocusReflection(sessionId: String, reflectionNote: String)

    @Query("DELETE FROM focus_sessions WHERE id = :sessionId")
    suspend fun deleteFocusSessionById(sessionId: String)
}

@Database(
    entities = [MemoEntity::class, CategoryEntity::class, FocusSessionEntity::class],
    version = 6,
    exportSchema = false
)
abstract class CampusDdlDatabase : RoomDatabase() {
    abstract fun campusDdlDao(): CampusDdlDao

    companion object {
        private const val DB_NAME = "campus_ddl_room_v1.db"

        /**
         * Explicit forward migration scripts (strictly avoiding fallbackToDestructiveMigration
         * so user data is never lost across schema upgrades).
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE memos ADD COLUMN showInCountdown INTEGER NOT NULL DEFAULT 1"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE memos ADD COLUMN focusedMinutes INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `focus_sessions` (
                        `id` TEXT NOT NULL,
                        `memoId` TEXT NOT NULL,
                        `taskTitle` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `timerMode` TEXT NOT NULL,
                        `plannedMinutes` INTEGER NOT NULL,
                        `actualMinutes` INTEGER NOT NULL,
                        `startTimeMillis` INTEGER NOT NULL,
                        `endTimeMillis` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `abandonReason` TEXT NOT NULL,
                        `reflectionNote` TEXT NOT NULL,
                        `distractionCount` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE memos ADD COLUMN projectId TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "ALTER TABLE memos ADD COLUMN projectTitle TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        const val MIGRATION_5_6_SQL =
            "ALTER TABLE memos ADD COLUMN estimatedPomodoros INTEGER NOT NULL DEFAULT 0"

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(MIGRATION_5_6_SQL)
            }
        }

        @Volatile
        private var INSTANCE: CampusDdlDatabase? = null

        fun getInstance(context: Context): CampusDdlDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    CampusDdlDatabase::class.java,
                    DB_NAME
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6
                    )
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
