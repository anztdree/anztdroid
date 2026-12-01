package com.anztdree.anztdroid.core.learn.skills

import com.anztdree.anztdroid.core.learn.knowledge.FrontMatter

/**
 */
object SkillImport {
    sealed interface Result {
        data class Ready(val id: String, val skill: PersonalSkill) : Result
        data class Rejected(val problem: String) : Result
    }

    private val LOCAL_FIELDS = listOf("updates", "learned_from", "source")

    fun shareable(markdown: String): String =
        LOCAL_FIELDS.fold(markdown.replace("\r\n", "\n")) { m, k -> PersonalSkills.withoutField(m, k) }

    fun prepare(
        raw: String, store: PersonalSkills, builtinNames: Set<String>,
        toolNames: Set<String>, scriptTool: String?, runnableScripts: Set<String> = emptySet(),
        id: String, now: Long,
    ): Result {
        if (raw.length > SkillDrafter.MAX_CHARS * 2) return Result.Rejected("too_long")
        val md = PersonalSkills.withField(shareable(SkillDrafter.stripFence(SkillSections.normalize(raw))), "source", PersonalSkill.SOURCE_IMPORTED)
        SkillDrafter.validate(md, toolNames, scriptTool, runnableScripts)?.let { return Result.Rejected(it) }
        val name = FrontMatter.parse(md).first["name"] as String
        if (name in builtinNames) return Result.Rejected("builtin_name")
        if (store.pending().any { it.name == name || it.replacesDraftOf == name }) return Result.Rejected("draft_pending")
        val existing = store.get(name)
        return Result.Ready(id, PersonalSkill(
            name = name, markdown = md, status = SkillStatus.pending,
            learnedFrom = null, replacesDraftOf = existing?.name,
            createdAt = now, outcomes = emptyList(),
            baseHash = existing?.let { PersonalSkills.fingerprint(it.markdown) },
            source = PersonalSkill.SOURCE_IMPORTED,
        ))
    }
}
