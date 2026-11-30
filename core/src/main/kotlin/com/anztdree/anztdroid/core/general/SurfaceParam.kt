package com.anztdree.anztdroid.core.general

import com.anztdree.anztdroid.core.tool.AgentTool
import com.anztdree.anztdroid.core.tool.ArgError
import com.anztdree.anztdroid.core.tool.Args
import com.anztdree.anztdroid.core.tool.ToolContext
import com.anztdree.anztdroid.core.tool.ToolDef
import com.anztdree.anztdroid.core.tool.argStr
import com.anztdree.anztdroid.core.tool.str
import kotlinx.serialization.json.JsonObject
import com.anztdree.anztdroid.core.screen.uistate.focus

private const val SURFACE = "surface"

/**
 */
internal interface SurfaceAware : AgentTool {
    override fun def(ctx: ToolContext): ToolDef {
        val ids = ctx.focus.surfaces.map { it.id }
        if (ids.size < 2) return def
        return ToolDef(def.name, def.description, def.props + (SURFACE to str(SURFACE_NOTE, ids)), def.required)
    }

    override fun aimAt(o: JsonObject): String? = o.argStr(SURFACE)

    fun checkSurface(a: Args, ctx: ToolContext) {
        val id = a.str(SURFACE) ?: return
        if (ctx.focus[id] == null) throw ArgError(SURFACE, "must be one of ${ctx.focus.surfaces.joinToString("|") { it.id }}")
    }

    companion object {
        const val SURFACE_NOTE = "Which screen this is about. Default: the screen your latest screen tool acted on."
    }
}
