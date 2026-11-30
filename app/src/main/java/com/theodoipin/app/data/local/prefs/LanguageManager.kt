package com.theodoipin.app.data.local.prefs

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.theodoipin.app.domain.model.AppLanguage

/**
 * Applies and reads the in-app locale via AppCompatDelegate so language switching
 * works consistently on Android 9-12 as well as Android 13+.
 */
class LanguageManager {

    fun applyLanguage(language: AppLanguage) {
        val desired = LocaleListCompat.forLanguageTags(language.tag)
        val current = AppCompatDelegate.getApplicationLocales()
        if (current.toLanguageTags() != desired.toLanguageTags()) {
            AppCompatDelegate.setApplicationLocales(desired)
        }
    }

    fun currentAppliedLanguage(): AppLanguage {
        val tags = AppCompatDelegate.getApplicationLocales().toLanguageTags()
        return AppLanguage.fromTag(tags)
    }
}
