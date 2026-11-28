package com.nihongo.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RomajiConverterTest {

    private fun h(s: String) = RomajiConverter.toHiragana(s)

    @Test fun vowels() = assertEquals("あいうえお", h("aiueo"))
    @Test fun hepburn() = assertEquals("しちつふじ", h("shichitsufuji"))
    @Test fun kunrei() = assertEquals("しちつふじ", h("sitituhuzi"))
    @Test fun yoon() = assertEquals("きょうしゃちゃじゃ", h("kyoushachaja"))
    @Test fun doubleConsonant() = assertEquals("きって", h("kitte"))
    @Test fun gakkou() = assertEquals("がっこう", h("gakkou"))
    @Test fun matcha() = assertEquals("まっちゃ", h("maccha"))
    @Test fun matchaTch() = assertEquals("まっちゃ", h("matcha"))
    @Test fun nBeforeConsonant() = assertEquals("せんせい", h("sensei"))
    @Test fun nApostrophe() = assertEquals("きんえん", h("kin'en"))
    @Test fun konnichiwa() = assertEquals("こんにちわ", h("konnichiwa"))
    @Test fun onna() = assertEquals("おんな", h("onna"))
    @Test fun trailingN() = assertEquals("ほん", h("hon"))
    @Test fun trailingNKeptWhileTyping() = assertEquals("ほn", RomajiConverter.toHiragana("hon", finalN = false))
    @Test fun nya() = assertEquals("こんにゃく", h("konnyaku"))
    @Test fun uppercase() = assertEquals("すし", h("SUSHI"))
    @Test fun smallKana() = assertEquals("ぁっ", h("xaltu"))

    @Test fun katakana() = assertEquals("コーヒー", RomajiConverter.toKatakana("ko-hi-"))
    @Test fun loanSounds() = assertEquals("パーティー", RomajiConverter.toKatakana("pa-thi-"))
    @Test fun kataToHira() = assertEquals("こーひー", RomajiConverter.katakanaToHiragana("コーヒー"))

    @Test fun isAllKana() {
        assertTrue(RomajiConverter.isAllKana("ねこ"))
        assertTrue(RomajiConverter.isAllKana("カメラ"))
        assertFalse(RomajiConverter.isAllKana("neko"))
        assertFalse(RomajiConverter.isAllKana(""))
    }
}
