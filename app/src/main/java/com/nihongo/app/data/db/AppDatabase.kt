package com.nihongo.app.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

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
    version = 1,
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
    }
}
