package com.anztdree.anztdroid.core.learn.skills

import com.anztdree.anztdroid.core.learn.knowledge.GuideInfo

const val PLUGIN_KIND = "plugin"

interface PluginSkills {
    fun entries(): List<GuideInfo>

    fun read(info: GuideInfo, file: String): String?
}
