package com.nihongo.app.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import com.nihongo.app.data.content.ContentImporter
import com.nihongo.app.data.db.AppDatabase
import com.nihongo.app.data.prefs.DataStoreGameStateRepository
import com.nihongo.app.data.prefs.DataStoreSettingsRepository
import com.nihongo.app.domain.repository.GameStateRepository
import com.nihongo.app.data.reminder.WorkManagerReminderScheduler
import com.nihongo.app.data.repository.ActivityRepositoryImpl
import com.nihongo.app.data.repository.AssetStrokeRepository
import com.nihongo.app.data.repository.BackupRepositoryImpl
import com.nihongo.app.data.repository.GameRepositoryImpl
import com.nihongo.app.domain.repository.GameRepository
import com.nihongo.app.data.repository.StudyRepositoryImpl
import com.nihongo.app.data.repository.CurriculumRepositoryImpl
import com.nihongo.app.data.repository.DictionaryRepositoryImpl
import com.nihongo.app.data.repository.ReviewRepositoryImpl
import com.nihongo.app.domain.repository.ActivityRepository
import com.nihongo.app.domain.repository.BackupRepository
import com.nihongo.app.domain.repository.ReminderScheduler
import com.nihongo.app.domain.repository.StrokeRepository
import com.nihongo.app.domain.repository.StudyRepository
import com.nihongo.app.domain.repository.ContentRepository
import com.nihongo.app.domain.repository.CurriculumRepository
import com.nihongo.app.domain.repository.DictionaryRepository
import com.nihongo.app.domain.repository.ReviewRepository
import com.nihongo.app.domain.repository.SettingsRepository
import com.nihongo.app.domain.srs.Fsrs
import com.nihongo.app.util.SystemTimeProvider
import com.nihongo.app.util.TimeProvider
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, AppDatabase.NAME)
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3, AppDatabase.MIGRATION_3_4)
            .build()

    @Provides
    @Singleton
    fun provideDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("settings") }

    @Provides
    @Singleton
    fun provideFsrs(): Fsrs = Fsrs()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class BindingsModule {
    @Binds abstract fun bindTime(impl: SystemTimeProvider): TimeProvider
    @Binds abstract fun bindContent(impl: ContentImporter): ContentRepository
    @Binds abstract fun bindCurriculum(impl: CurriculumRepositoryImpl): CurriculumRepository
    @Binds abstract fun bindReview(impl: ReviewRepositoryImpl): ReviewRepository
    @Binds abstract fun bindDictionary(impl: DictionaryRepositoryImpl): DictionaryRepository
    @Binds abstract fun bindActivity(impl: ActivityRepositoryImpl): ActivityRepository
    @Binds abstract fun bindSettings(impl: DataStoreSettingsRepository): SettingsRepository
    @Binds abstract fun bindStudy(impl: StudyRepositoryImpl): StudyRepository
    @Binds abstract fun bindBackup(impl: BackupRepositoryImpl): BackupRepository
    @Binds abstract fun bindStrokes(impl: AssetStrokeRepository): StrokeRepository
    @Binds abstract fun bindGameState(impl: DataStoreGameStateRepository): GameStateRepository
    @Binds abstract fun bindGame(impl: GameRepositoryImpl): GameRepository
    @Binds abstract fun bindReminder(impl: WorkManagerReminderScheduler): ReminderScheduler
}
