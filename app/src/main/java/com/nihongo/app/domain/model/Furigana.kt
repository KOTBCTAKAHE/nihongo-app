package com.nihongo.app.domain.model

/** Разметка фуриганы: «{漢字|かんじ}を書く». */
object Furigana {

    data class Segment(val base: String, val ruby: String?)

    private val pattern = Regex("""\{([^{}|]+)\|([^{}]+)\}""")

    fun parse(markup: String): List<Segment> {
        val out = mutableListOf<Segment>()
        var last = 0
        for (m in pattern.findAll(markup)) {
            if (m.range.first > last) out += Segment(markup.substring(last, m.range.first), null)
            out += Segment(m.groupValues[1], m.groupValues[2])
            last = m.range.last + 1
        }
        if (last < markup.length) out += Segment(markup.substring(last), null)
        return out
    }

    /** Текст без фуриганы: 漢字を書く. */
    fun plain(markup: String): String = pattern.replace(markup) { it.groupValues[1] }

    /** Чтение каной: かんじを書く → для TTS и проверки. */
    fun reading(markup: String): String = pattern.replace(markup) { it.groupValues[2] }
}
