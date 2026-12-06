package com.example.util

import android.content.Context
import android.content.res.Configuration
import androidx.compose.ui.unit.LayoutDirection
import com.example.model.AppLanguage
import java.util.Locale

fun Context.withAppLanguage(language: AppLanguage): Context {
    val tag = language.tag ?: return this
    val locale = Locale.forLanguageTag(tag)
    val config = Configuration(resources.configuration)
    config.setLocale(locale)
    config.setLayoutDirection(locale)
    return createConfigurationContext(config)
}

fun resolveLayoutDirection(context: Context, language: AppLanguage): LayoutDirection {
    val locale = when (language) {
        AppLanguage.ARABIC -> Locale.forLanguageTag("ar")
        AppLanguage.FRENCH -> Locale.forLanguageTag("fr")
        AppLanguage.ENGLISH -> Locale.forLanguageTag("en")
        AppLanguage.SYSTEM -> context.resources.configuration.locales[0]
    }
    return if (locale.language == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr
}
