package com.nihongo.app.data.content

import com.nihongo.app.data.db.ExampleEntity
import com.nihongo.app.data.db.ItemEntity
import com.nihongo.app.data.db.LessonEntity
import com.nihongo.app.data.db.UnitEntity
import com.nihongo.app.domain.model.ItemType
import com.nihongo.app.domain.model.LessonKind
import com.nihongo.app.domain.model.LessonPayload
import com.nihongo.app.domain.model.Stage

/** Результат преобразования JSON-контента в строки БД. Чистая логика — покрыта юнит-тестами. */
data class MappedContent(
    val units: List<UnitEntity>,
    val lessons: List<LessonEntity>,
    val items: List<ItemEntity>,
    val examples: List<ExampleEntity>,
)

class ContentValidationException(message: String) : IllegalStateException(message)

object ContentMapper {

    fun map(stages: List<StageDto>): MappedContent {
        val units = mutableListOf<UnitEntity>()
        val lessons = mutableListOf<LessonEntity>()
        val items = mutableListOf<ItemEntity>()
        val examples = mutableListOf<ExampleEntity>()
        val seenIds = HashSet<String>()
        var unitOrder = 0
        var globalOrder = 0

        stages.sortedBy { Stage.fromId(it.stage).ordinal }.forEach { stageDto ->
            val stage = Stage.entries.firstOrNull { it.name == stageDto.stage }
                ?: throw ContentValidationException("Неизвестный блок: ${stageDto.stage}")

            stageDto.units.forEach { unit ->
                checkUnique(seenIds, "unit:${unit.id}")
                units += UnitEntity(unit.id, stage.name, unitOrder++, unit.title, unit.description)

                unit.lessons.forEachIndexed { lessonIndex, lesson ->
                    checkUnique(seenIds, "lesson:${lesson.id}")
                    val kind = LessonKind.entries.firstOrNull { it.name == lesson.kind }
                        ?: throw ContentValidationException("Неизвестный тип урока ${lesson.kind} в ${lesson.id}")
                    lessons += LessonEntity(
                        id = lesson.id,
                        unitId = unit.id,
                        stage = stage.name,
                        orderIndex = lessonIndex,
                        globalOrder = globalOrder++,
                        kind = kind.name,
                        title = lesson.title,
                        explanation = lesson.explanation,
                        itemCount = lesson.items.size + lesson.reviewOf.size +
                            (lesson.reading?.questions?.size ?: 0) + (if (kind == LessonKind.EXAM) 1 else 0),
                        payloadJson = LessonPayload(lesson.reading, lesson.exam, lesson.reviewOf)
                            .takeIf { it.reading != null || it.exam != null || it.reviewOf.isNotEmpty() }
                            ?.let { ContentJson.encodeToString(LessonPayload.serializer(), it) },
                    )

                    lesson.items.forEachIndexed { itemIndex, item ->
                        checkUnique(seenIds, "item:${item.id}")
                        val type = ItemType.entries.firstOrNull { it.name == item.type }
                            ?: throw ContentValidationException("Неизвестный тип элемента ${item.type} в ${item.id}")
                        items += ItemEntity(
                            id = item.id,
                            type = type.name,
                            stage = stage.name,
                            lessonId = lesson.id,
                            orderIndex = itemIndex,
                            japanese = item.japanese,
                            reading = item.reading,
                            romaji = item.romaji,
                            meaning = item.meaning,
                            extraJson = item.extra?.toString(),
                            searchText = buildSearchText(item),
                        )
                        item.examples.forEachIndexed { exIndex, ex ->
                            examples += ExampleEntity(
                                itemId = item.id,
                                orderIndex = exIndex,
                                japanese = ex.ja,
                                furigana = ex.furigana,
                                translation = ex.ru,
                            )
                        }
                    }
                }
            }
        }

        // Ссылки reviewOf должны указывать на существующие элементы.
        val itemIds = items.mapTo(HashSet()) { it.id }
        stages.flatMap { it.units }.flatMap { it.lessons }.forEach { lesson ->
            lesson.reviewOf.forEach { ref ->
                if (ref !in itemIds) throw ContentValidationException("Урок ${lesson.id} ссылается на неизвестный элемент $ref")
            }
        }
        return MappedContent(units, lessons, items, examples)
    }

    fun buildSearchText(item: ItemDto): String =
        listOf(item.japanese, item.reading, item.romaji, item.meaning)
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .lowercase()

    private fun checkUnique(seen: MutableSet<String>, key: String) {
        if (!seen.add(key)) throw ContentValidationException("Повторяющийся идентификатор: $key")
    }
}
