package com.anztdree.anztdroid.voice.ui

import android.content.Context
import android.content.res.Configuration
import com.anztdree.anztdroid.R
import com.anztdree.anztdroid.i18n.AppLanguage
import com.anztdree.anztdroid.i18n.tr
import java.util.Locale

internal fun hasUiTranslation(locale: Locale): Boolean {
    val code = AppLanguage.modernCode(locale.language)
    return code.isNotEmpty() && AppLanguage.entries.any { it.language == code }
}

/**
 */
internal fun voiceSample(context: Context, voiceLocale: Locale? = null): String {
    val locale = voiceLocale?.takeIf(::hasUiTranslation) ?: return tr(R.string.voice_try_sample)
    val config = Configuration(context.resources.configuration).apply { setLocale(locale) }
    return context.createConfigurationContext(config).getString(R.string.voice_try_sample)
}
