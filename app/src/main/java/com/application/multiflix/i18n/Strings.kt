package com.application.multiflix.i18n

import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Languages offered by the app. Add new entries here and in the texts wrapped with [l]. */
enum class AppLanguage(val code: String, val label: String) {
    PT("pt", "Português"),
    EN("en", "English");

    companion object {
        fun fromCode(code: String?): AppLanguage = entries.firstOrNull { it.code == code } ?: PT
    }
}

object AppStrings {
    /** Current language, backed by Compose state so texts recompose when it changes. */
    var language: AppLanguage by mutableStateOf(AppLanguage.PT)

    /**
     * Copy of the language that is safe to read from any thread. Compose snapshot state
     * (including [language]) must only be read on the main thread; reading it from a
     * background thread can throw "Reading a state that was created after the snapshot
     * was taken or in a snapshot that has not yet been applied".
     */
    @Volatile
    private var latestLanguage: AppLanguage = AppLanguage.PT

    /** Sets the language from the UI/main thread and updates the thread-safe copy. */
    fun updateLanguage(value: AppLanguage) {
        latestLanguage = value
        if (language != value) language = value
    }

    /** Returns the active language; safe to call from any thread. */
    fun current(): AppLanguage {
        val mainThread = try {
            Looper.myLooper() == Looper.getMainLooper()
        } catch (_: Throwable) {
            // JVM unit tests have no Looper: read the Compose state directly.
            true
        }
        return if (mainThread) language else latestLanguage
    }
}

/** Returns the Portuguese text (default) or the English text for the current language. */
fun l(pt: String, en: String): String = if (AppStrings.current() == AppLanguage.EN) en else pt
