package com.anztdree.anztdroid.about

import com.anztdree.anztdroid.R
import com.anztdree.anztdroid.i18n.tr
import java.net.URLEncoder

object AnztdroidLinks {
    const val REPO = "https://github.com/anztdree/anztdroid"
    const val REPO_LABEL = "github.com/anztdree/anztdroid"
    const val README = "$REPO#readme"
    const val RELEASES = "$REPO/releases"
    const val NEW_ISSUE = "$REPO/issues/new"
    const val X = "https://github.com/anztdree"
    const val X_HANDLE = "@anztdree"
    const val LATEST_RELEASE_API = "https://api.github.com/repos/anztdree/anztdroid/releases/latest"

    data class Device(
        val manufacturer: String,
        val model: String,
        val androidRelease: String,
        val sdk: Int,
        val versionName: String,
        val build: String,
    )

    fun issueBody(d: Device): String {
        val model = if (d.model.startsWith(d.manufacturer, ignoreCase = true)) d.model else "${d.manufacturer} ${d.model}"
        return buildString {
            append(tr(R.string.issue_body, model.trim(), d.androidRelease, d.sdk, d.versionName, d.build))
        }
    }

    fun issueUrl(d: Device): String = "$NEW_ISSUE?title=&body=${encode(issueBody(d))}"

    private fun encode(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
}
