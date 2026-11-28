package com.nihongo.app.data.repository

import com.nihongo.app.data.content.ContentJson
import com.nihongo.app.data.db.ExampleEntity
import com.nihongo.app.data.db.ItemEntity
import com.nihongo.app.data.db.LessonEntity
import com.nihongo.app.data.db.ReviewCardEntity
import com.nihongo.app.domain.model.Example
import com.nihongo.app.domain.model.ItemExtra
import com.nihongo.app.domain.model.ItemType
import com.nihongo.app.domain.model.Lesson
import com.nihongo.app.domain.model.LessonKind
import com.nihongo.app.domain.model.LessonPayload
import com.nihongo.app.domain.model.Stage
import com.nihongo.app.domain.model.StudyItem
import com.nihongo.app.domain.srs.CardState
import com.nihongo.app.domain.srs.SrsCard

internal fun LessonEntity.toDomain() = Lesson(
    id = id,
    unitId = unitId,
    stage = Stage.fromId(stage),
    orderIndex = orderIndex,
    globalOrder = globalOrder,
    kind = LessonKind.entries.firstOrNull { it.name == kind } ?: LessonKind.LESSON,
    title = title,
    explanation = explanation,
    itemCount = itemCount,
    payload = payloadJson?.let {
        runCatching { ContentJson.decodeFromString(LessonPayload.serializer(), it) }.getOrNull()
    } ?: LessonPayload(),
)

internal fun ItemEntity.toDomain(learned: Boolean = false, examples: List<ExampleEntity> = emptyList()) = StudyItem(
    id = id,
    type = ItemType.entries.firstOrNull { it.name == type } ?: ItemType.WORD,
    stage = Stage.fromId(stage),
    lessonId = lessonId,
    japanese = japanese,
    reading = reading,
    romaji = romaji,
    meaning = meaning,
    learned = learned,
    extra = extraJson?.let {
        runCatching { ContentJson.decodeFromString(ItemExtra.serializer(), it) }.getOrNull()
    } ?: ItemExtra(),
    examples = examples.map { Example(it.japanese, it.furigana, it.translation) },
)

internal fun ReviewCardEntity.toDomain() = SrsCard(
    itemId = itemId,
    state = CardState.fromValue(state),
    due = due,
    stability = stability,
    difficulty = difficulty,
    reps = reps,
    lapses = lapses,
    lastReview = lastReview,
    scheduledDays = scheduledDays,
)

internal fun SrsCard.toEntity() = ReviewCardEntity(
    itemId = itemId,
    state = state.value,
    due = due,
    stability = stability,
    difficulty = difficulty,
    reps = reps,
    lapses = lapses,
    lastReview = lastReview,
    scheduledDays = scheduledDays,
)
