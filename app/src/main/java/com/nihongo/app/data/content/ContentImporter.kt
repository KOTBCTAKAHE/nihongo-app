package com.nihongo.app.data.content

import android.content.Context
import android.util.Log
import androidx.room.withTransaction
import com.nihongo.app.data.db.AppDatabase
import com.nihongo.app.data.db.ContentMetaEntity
import com.nihongo.app.domain.repository.ContentRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Импорт учебного контента из assets/content в Room.
 * Контентные таблицы пересоздаются целиком при смене версии; таблицы прогресса не трогаются,
 * т.к. ссылаются на стабильные строковые идентификаторы.
 */
@Singleton
class ContentImporter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: AppDatabase,
) : ContentRepository {

    private val mutex = Mutex()

    override suspend fun ensureContentImported() {
        mutex.withLock { withContext(Dispatchers.IO) { importIfNeeded() } }
    }

    private suspend fun importIfNeeded() {
        run {
            val index = ContentJson.decodeFromString<ContentIndexDto>(readAsset("content/index.json"))
            val stored = db.metaDao().get(KEY_VERSION)?.toIntOrNull()
            if (stored == index.version) return

            val stages = index.stages.map { file ->
                ContentJson.decodeFromString<StageDto>(readAsset("content/$file"))
            }
            val mapped = ContentMapper.map(stages)

            db.withTransaction {
                val curriculum = db.curriculumDao()
                val items = db.itemDao()
                items.clearExamples()
                items.clearItems()
                curriculum.clearLessons()
                curriculum.clearUnits()
                curriculum.upsertUnits(mapped.units)
                curriculum.upsertLessons(mapped.lessons)
                mapped.items.chunked(500).forEach { items.upsertItems(it) }
                mapped.examples.chunked(500).forEach { items.insertExamples(it) }
                db.metaDao().put(ContentMetaEntity(KEY_VERSION, index.version.toString()))
            }
            Log.i(TAG, "Контент v${index.version} импортирован: ${mapped.lessons.size} уроков, ${mapped.items.size} элементов")
        }
    }

    private fun readAsset(path: String): String =
        context.assets.open(path).bufferedReader(Charsets.UTF_8).use { it.readText() }

    private companion object {
        const val TAG = "ContentImporter"
        const val KEY_VERSION = "content_version"
    }
}
