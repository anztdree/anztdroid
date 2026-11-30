package com.anztdree.anztdroid.core.learn.teach

import com.anztdree.anztdroid.core.learn.skills.PersonalSkill

/**
 */
object TeachPending {
    fun find(drafts: Map<String, PersonalSkill>, traceId: String): Pair<String, PersonalSkill>? {
        val marker = TeachSkill.PREFIX + traceId
        return drafts.entries.firstOrNull { it.value.learnedFrom == marker }?.toPair()
    }
}
