package com.theodoipin.app.domain.model

import java.util.Locale

/**
 * Supported in-app display languages.
 */
enum class AppLanguage(val tag: String) {
    VIETNAMESE("vi"),
    ENGLISH("en");

    fun toLocale(): Locale = Locale.forLanguageTag(tag)

    companion object {
        fun fromTag(tag: String?): AppLanguage {
            if (tag.isNullOrBlank()) return VIETNAMESE
            val normalized = tag.trim().lowercase(Locale.ROOT)
            return when {
                normalized.startsWith("en") -> ENGLISH
                normalized.startsWith("vi") -> VIETNAMESE
                else -> VIETNAMESE
            }
        }
    }
}
