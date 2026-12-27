package org.balmitr.app.data

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

object Language {
    fun current(context: Context): String =
        context.getSharedPreferences("interface", Context.MODE_PRIVATE).getString("language", null)
            ?: if (context.resources.configuration.locales[0].language == "hi") "hi" else "en"

    fun localized(context: Context): Context = context.createConfigurationContext(
        Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag(current(context))) })

    fun select(context: Context, language: String) {
        require(language == "en" || language == "hi")
        context.getSharedPreferences("interface", Context.MODE_PRIVATE).edit().putString("language", language).apply()
    }
}
