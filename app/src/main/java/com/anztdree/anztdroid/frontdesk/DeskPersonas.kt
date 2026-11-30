package com.anztdree.anztdroid.frontdesk

import com.anztdree.anztdroid.AnztdroidApp
import com.anztdree.anztdroid.core.frontdesk.DeskPersona
import com.anztdree.anztdroid.core.prompt.PersonaPrompt
import com.anztdree.anztdroid.settings.FeatureFlags

/**
 */
fun deskPersona(app: AnztdroidApp): DeskPersona {
    val persona = if (FeatureFlags.get(app).persona()) app.personas.active() else null
    val assistant = PersonaPrompt.nickname(persona?.nickname)
    return DeskPersona(assistant, persona?.let { PersonaPrompt.layer(it.name, it.prompt, it.style, assistant) })
}
