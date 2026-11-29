package com.nihongo.app.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        UnitEntity::class,
        LessonEntity::class,
        ItemEntity::class,
        ExampleEntity::class,
        ContentMetaEntity::class,
        LessonProgressEntity::class,
        ReviewCardEntity::class,
        ReviewLogEntity::class,
        DailyActivityEntity::class,
        MockExamResultEntity::class,
    ],
    version = 4,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun curriculumDao(): CurriculumDao
    abstract fun itemDao(): ItemDao
    abstract fun progressDao(): ProgressDao
    abstract fun reviewDao(): ReviewDao
    abstract fun activityDao(): ActivityDao
    abstract fun examDao(): ExamDao
    abstract fun metaDao(): MetaDao

    companion object {
        const val NAME = "nihongo.db"

        /** v2: payload уроков (чтение, экзамены, повторения). */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE lessons ADD COLUMN payloadJson TEXT")
            }
        }

        /** v3: очки опыта по дням. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE daily_activity ADD COLUMN xp INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** v4: счётчики для ежедневных заданий. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE daily_activity ADD COLUMN lessons INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE daily_activity ADD COLUMN perfect INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE daily_activity ADD COLUMN listening INTEGER NOT NULL DEFAULT 0")
            }
        }
    }
}
