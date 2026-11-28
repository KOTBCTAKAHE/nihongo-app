package com.nihongo.app.util

/**
 * Конвертер ромадзи → кана (система Хэпбёрна + распространённые варианты Кунрэй/IME).
 * Используется для ввода ответов и поиска в словаре.
 */
object RomajiConverter {

    private val table: Map<String, String> = buildMap {
        // Гласные
        put("a", "あ"); put("i", "い"); put("u", "う"); put("e", "え"); put("o", "お")
        // Базовые слоги
        val rows = mapOf(
            "k" to "かきくけこ", "s" to "さしすせそ", "t" to "たちつてと", "n" to "なにぬねの",
            "h" to "はひふへほ", "m" to "まみむめも", "r" to "らりるれろ",
            "g" to "がぎぐげご", "z" to "ざじずぜぞ", "d" to "だぢづでど", "b" to "ばびぶべぼ",
            "p" to "ぱぴぷぺぽ",
        )
        val vowels = "aiueo"
        rows.forEach { (c, kana) -> vowels.forEachIndexed { i, v -> put("$c$v", kana[i].toString()) } }
        put("ya", "や"); put("yu", "ゆ"); put("yo", "よ")
        put("wa", "わ"); put("wo", "を"); put("wi", "うぃ"); put("we", "うぇ")
        put("nn", "ん"); put("n'", "ん")
        // Хэпбёрн
        put("shi", "し"); put("chi", "ち"); put("tsu", "つ"); put("fu", "ふ"); put("ji", "じ")
        put("si", "し"); put("ti", "ち"); put("tu", "つ"); put("hu", "ふ"); put("zi", "じ")
        put("di", "ぢ"); put("du", "づ"); put("dzu", "づ")
        // Ёон (комбинации с малыми ゃゅょ)
        val yoonRows = mapOf(
            "ky" to "き", "gy" to "ぎ", "sy" to "し", "zy" to "じ", "ty" to "ち", "dy" to "ぢ",
            "ny" to "に", "hy" to "ひ", "by" to "び", "py" to "ぴ", "my" to "み", "ry" to "り",
        )
        yoonRows.forEach { (c, base) ->
            put("${c}a", base + "ゃ"); put("${c}u", base + "ゅ"); put("${c}o", base + "ょ")
        }
        put("sha", "しゃ"); put("shu", "しゅ"); put("sho", "しょ"); put("she", "しぇ")
        put("cha", "ちゃ"); put("chu", "ちゅ"); put("cho", "ちょ"); put("che", "ちぇ")
        put("ja", "じゃ"); put("ju", "じゅ"); put("jo", "じょ"); put("je", "じぇ")
        put("jya", "じゃ"); put("jyu", "じゅ"); put("jyo", "じょ")
        // Заимствованные сочетания (в катакане станут ファ, ティ и т.п.)
        put("fa", "ふぁ"); put("fi", "ふぃ"); put("fe", "ふぇ"); put("fo", "ふぉ")
        put("thi", "てぃ"); put("dhi", "でぃ"); put("twu", "とぅ"); put("dwu", "どぅ")
        put("tsa", "つぁ"); put("tsi", "つぃ"); put("tse", "つぇ"); put("tso", "つぉ")
        put("va", "ゔぁ"); put("vi", "ゔぃ"); put("vu", "ゔ"); put("ve", "ゔぇ"); put("vo", "ゔぉ")
        // Малые знаки
        listOf("x", "l").forEach { p ->
            put("${p}a", "ぁ"); put("${p}i", "ぃ"); put("${p}u", "ぅ"); put("${p}e", "ぇ"); put("${p}o", "ぉ")
            put("${p}ya", "ゃ"); put("${p}yu", "ゅ"); put("${p}yo", "ょ")
            put("${p}tu", "っ"); put("${p}tsu", "っ"); put("${p}wa", "ゎ")
        }
        put("-", "ー")
    }

    private val maxKeyLength = table.keys.maxOf { it.length }
    private const val CONSONANTS = "bcdfghjklmpqrstvwxyz"

    /**
     * Преобразует строку в хирагану. Нераспознанные символы остаются как есть.
     * Одиночная «n» в конце строки превращается в «ん» только при [finalN] = true
     * (при наборе по буквам её нужно оставлять, чтобы можно было дописать «na» и т.п.).
     */
    fun toHiragana(input: String, finalN: Boolean = true): String {
        val src = input.lowercase()
        val out = StringBuilder()
        var i = 0
        while (i < src.length) {
            val c = src[i]
            // Удвоенная согласная → っ (кроме n)
            if (i + 1 < src.length && c == src[i + 1] && c in CONSONANTS && c != 'n') {
                out.append('っ'); i++; continue
            }
            // «tch» → っち
            if (c == 't' && src.startsWith("tch", i)) {
                out.append('っ'); i++; continue
            }
            // «nn»: если дальше гласная или y — вторая n начинает новый слог (konnichiwa → こんにちわ)
            if (c == 'n' && i + 1 < src.length && src[i + 1] == 'n') {
                val after = src.getOrNull(i + 2)
                out.append('ん')
                i += if (after != null && (after in "aiueo" || after == 'y')) 1 else 2
                continue
            }
            // n перед согласной (кроме y и n) → ん
            if (c == 'n' && i + 1 < src.length && src[i + 1] in CONSONANTS && src[i + 1] != 'y' && src[i + 1] != 'n') {
                out.append('ん'); i++; continue
            }
            var matched = false
            for (len in minOf(maxKeyLength, src.length - i) downTo 1) {
                val kana = table[src.substring(i, i + len)] ?: continue
                out.append(kana); i += len; matched = true
                break
            }
            if (!matched) {
                if (c == 'n' && i == src.length - 1 && finalN) out.append('ん') else out.append(c)
                i++
            }
        }
        return out.toString()
    }

    fun toKatakana(input: String, finalN: Boolean = true): String = hiraganaToKatakana(toHiragana(input, finalN))

    fun hiraganaToKatakana(s: String): String = buildString(s.length) {
        s.forEach { ch -> append(if (ch in 'ぁ'..'ゖ') ch + 0x60 else ch) }
    }

    fun katakanaToHiragana(s: String): String = buildString(s.length) {
        s.forEach { ch -> append(if (ch in 'ァ'..'ヶ') ch - 0x60 else ch) }
    }

    fun isAllKana(s: String): Boolean = s.isNotEmpty() && s.all { it in '぀'..'ヿ' }
}
