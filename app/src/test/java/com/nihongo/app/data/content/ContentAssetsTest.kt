package com.nihongo.app.data.content

import com.nihongo.app.domain.model.Stage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Проверяет реальные JSON-файлы из assets: парсинг, уникальность id, порядок, размеры уроков. */
class ContentAssetsTest {

    private val dir = listOf("src/main/assets/content", "app/src/main/assets/content")
        .map(::File).first { it.isDirectory }

    private fun loadAll(): Pair<ContentIndexDto, List<StageDto>> {
        val index = ContentJson.decodeFromString(ContentIndexDto.serializer(), File(dir, "index.json").readText())
        val stages = index.stages.map { ContentJson.decodeFromString(StageDto.serializer(), File(dir, it).readText()) }
        return index to stages
    }

    @Test
    fun `all stages are present in order`() {
        val (_, stages) = loadAll()
        assertEquals(Stage.entries.map { it.name }, stages.map { it.stage })
    }

    @Test
    fun `content maps without validation errors`() {
        val (_, stages) = loadAll()
        val mapped = ContentMapper.map(stages)
        assertTrue(mapped.lessons.isNotEmpty())
        // globalOrder строго возрастает
        assertEquals(mapped.lessons.indices.toList(), mapped.lessons.map { it.globalOrder })
        assertTrue(mapped.items.count { it.stage == "HIRAGANA" } >= 46 + 25 + 33)
        assertTrue(mapped.items.count { it.stage == "KATAKANA" } >= 46 + 25 + 33)
    }

    @Test
    fun `regular lessons have at most 10 new items`() {
        val (_, stages) = loadAll()
        stages.flatMap { it.units }.flatMap { it.lessons }.filter { it.kind == "LESSON" }.forEach {
            assertTrue("${it.id}: ${it.items.size}", it.items.size <= 10)
        }
    }

    @Test
    fun `search text is lowercase and contains all fields`() {
        val item = ItemDto(id = "x", type = "WORD", japanese = "水", reading = "みず", romaji = "Mizu", meaning = "Вода")
        assertEquals("水 みず mizu вода", ContentMapper.buildSearchText(item))
    }

    @Test(expected = ContentValidationException::class)
    fun `duplicate ids are rejected`() {
        val lesson = LessonDto(id = "l", title = "t", items = listOf(
            ItemDto(id = "a", type = "KANA", japanese = "あ"),
            ItemDto(id = "a", type = "KANA", japanese = "あ"),
        ))
        ContentMapper.map(listOf(StageDto("HIRAGANA", listOf(UnitDto("u", "U", lessons = listOf(lesson))))))
    }

    @Test(expected = ContentValidationException::class)
    fun `dangling reviewOf is rejected`() {
        val lesson = LessonDto(id = "l", title = "t", kind = "REVIEW", reviewOf = listOf("missing"))
        ContentMapper.map(listOf(StageDto("HIRAGANA", listOf(UnitDto("u", "U", lessons = listOf(lesson))))))
    }
}
