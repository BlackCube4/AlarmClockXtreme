// Modified by BlackCube4, 2026
package com.sysadmindoc.alarmclock.util

import org.junit.Assert.assertEquals
import org.junit.Test

class AppLanguageManagerTest {
    @Test
    fun emptyLanguageTagsUseSystemDefault() {
        assertEquals(
            AppLanguageOption.SYSTEM_DEFAULT,
            AppLanguageManager.optionForLanguageTags("")
        )
    }

    @Test
    fun englishLanguageTagsSelectEnglish() {
        assertEquals(
            AppLanguageOption.ENGLISH,
            AppLanguageManager.optionForLanguageTags("en-US,en")
        )
    }

    @Test
    fun japaneseLanguageTagsSelectJapanese() {
        assertEquals(
            AppLanguageOption.JAPANESE,
            AppLanguageManager.optionForLanguageTags("ja-JP")
        )
    }

    @Test
    fun germanLanguageTagsSelectGerman() {
        assertEquals(
            AppLanguageOption.GERMAN,
            AppLanguageManager.optionForLanguageTags("de-DE")
        )
    }

    @Test
    fun unsupportedLanguageFallsBackToSystemDefault() {
        assertEquals(
            AppLanguageOption.SYSTEM_DEFAULT,
            AppLanguageManager.optionForLanguageTags("fr")
        )
    }
}
