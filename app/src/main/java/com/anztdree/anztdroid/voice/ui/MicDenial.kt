package com.anztdree.anztdroid.voice.ui

import android.Manifest
import android.content.Context
import androidx.core.app.ActivityCompat
import com.anztdree.anztdroid.browser.ui.findActivity

/**
 */
internal class MicDenial private constructor(private val prefs: String) {
    fun denied(context: Context): Boolean =
        context.getSharedPreferences(prefs, Context.MODE_PRIVATE).getBoolean(KEY, false)

    fun record(context: Context, denied: Boolean) =
        context.getSharedPreferences(prefs, Context.MODE_PRIVATE).edit().putBoolean(KEY, denied).apply()

    fun blocked(context: Context): Boolean {
        val activity = context.findActivity()
        return denied(context) && activity != null &&
            !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.RECORD_AUDIO)
    }

    companion object {
        private const val KEY = "mic_denied"
        val InputBar = MicDenial("voice_input")
        val Call = MicDenial("voice_call")
    }
}
