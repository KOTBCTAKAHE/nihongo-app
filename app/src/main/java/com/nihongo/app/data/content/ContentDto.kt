package com.nihongo.app.data.content

import com.nihongo.app.domain.model.ReadingPassage
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/** assets/content/index.json */
@Serializable
data class ContentIndexDto(
    val version: Int,
    /** Файлы блоков в порядке прохождения. */
    val stages: List<String>,
)

/** assets/content/<stage>.json — один блок учебного пути. */
@Serializable
data class StageDto(
    val stage: String,
    val units: List<UnitDto>,
)

@Serializable
data class UnitDto(
    val id: String,
    val title: String,
    val description: String = "",
    val lessons: List<LessonDto> = emptyList(),
)

@Serializable
data class LessonDto(
    val id: String,
    val title: String,
    val kind: String = "LESSON",
    val explanation: String = "",
    val items: List<ItemDto> = emptyList(),
    /** Ссылки на элементы из других уроков (для уроков-повторений и экзаменов). */
    val reviewOf: List<String> = emptyList(),
    /** Текст с вопросами для урока чтения. */
    val reading: ReadingPassage? = null,
    /** Уровень пробного теста (N5/N4) для урока-экзамена. */
    val exam: String? = null,
)

@Serializable
data class ItemDto(
    val id: String,
    val type: String,
    val japanese: String,
    val reading: String = "",
    val romaji: String = "",
    val meaning: String = "",
    val extra: JsonObject? = null,
    val examples: List<ExampleDto> = emptyList(),
)

@Serializable
data class ExampleDto(
    val ja: String,
    val furigana: String = "",
    val ru: String,
)

val ContentJson = Json {
    ignoreUnknownKeys = true
    isLenient = false
    encodeDefaults = false
    explicitNulls = false
}
