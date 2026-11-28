package com.nihongo.app.domain.exercise

import com.nihongo.app.domain.model.Furigana
import com.nihongo.app.util.RomajiConverter

/** Проверка ответов с нормализацией: регистр, пробелы, катакана ≡ хирагана, ромадзи → кана. */
object AnswerChecker {

    fun normalize(input: String): String {
        var s = input.trim().lowercase()
            .replace(Regex("[\\s　・、。．.,!！?？~～]"), "")
        if (s.any { it in 'a'..'z' }) s = RomajiConverter.toHiragana(s)
        s = RomajiConverter.katakanaToHiragana(s)
        // Знак долготы ー приравниваем к повтору гласной: こーひー ≡ こおひい
        val sb = StringBuilder()
        for (ch in s) {
            if (ch == 'ー') sb.append(vowelOf(sb.lastOrNull()) ?: ch) else sb.append(ch)
        }
        return sb.toString()
    }

    private val vowels = listOf(
        'あ' to "あかさたなはまやらわがざだばぱゃぁ",
        'い' to "いきしちにひみりぎじぢびぴぃ",
        'う' to "うくすつぬふむゆるぐずづぶぷゅぅゔ",
        'え' to "えけせてねへめれげぜでべぺぇ",
        'お' to "おこそとのほもよろをごぞどぼぽょぉ",
    )

    private fun vowelOf(ch: Char?): Char? = ch?.let { c -> vowels.firstOrNull { c in it.second }?.first }

    fun checkInput(input: String, accepted: List<String>): Boolean {
        val n = normalize(input)
        if (n.isEmpty()) return false
        return accepted.any { normalize(Furigana.plain(it)) == n || normalize(Furigana.reading(it)) == n }
    }

    fun checkAssembly(order: List<Int>, chunks: List<String>): Boolean {
        if (order.size != chunks.size) return false
        val user = order.joinToString("") { Furigana.plain(chunks[it]) }
        return user == chunks.joinToString("") { Furigana.plain(it) }
    }
}
