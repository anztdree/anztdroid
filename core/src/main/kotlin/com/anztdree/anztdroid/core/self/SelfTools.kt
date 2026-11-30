package com.anztdree.anztdroid.core.self

import com.anztdree.anztdroid.core.prompt.Prompts
import com.anztdree.anztdroid.core.action.ActionRisk
import com.anztdree.anztdroid.core.action.Risk as ApprovalRisk
import com.anztdree.anztdroid.core.tool.AgentTool
import com.anztdree.anztdroid.core.tool.ArgError
import com.anztdree.anztdroid.core.tool.Args
import com.anztdree.anztdroid.core.tool.Concurrency
import com.anztdree.anztdroid.core.tool.Risk
import com.anztdree.anztdroid.core.tool.ToolContext
import com.anztdree.anztdroid.core.tool.ToolDef
import com.anztdree.anztdroid.core.tool.ToolExecution
import com.anztdree.anztdroid.core.tool.Verb
import com.anztdree.anztdroid.core.tool.argStr
import com.anztdree.anztdroid.core.tool.bool
import com.anztdree.anztdroid.core.tool.fail
import com.anztdree.anztdroid.core.tool.ok
import com.anztdree.anztdroid.core.tool.str
import com.anztdree.anztdroid.core.workspace.SandboxPaths
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 *
 */
internal interface SelfTool : AgentTool {
    override val offScreen: Boolean get() = true
    override fun available(ctx: ToolContext) = ctx.config.self != null
}

private fun port(ctx: ToolContext): SelfPort =
    ctx.config.self ?: error("self tools are only offered to UI tasks")

private fun operate(ctx: ToolContext): SelfPort =
    ctx.config.selfOperate ?: error("self tools are only offered when the user allows it")

internal object AnztdroidStatus : SelfTool {
    override val verb = Verb.SelfStatus
    override val label = "Lihat status diri"
    override val risk = Risk.Read
    override val offScreen = false
    override val concurrency = Concurrency.ParallelSafe
    override val def = ToolDef("mika_status", Prompts.tool("mika_status"))

    override suspend fun execute(a: Args, ctx: ToolContext): ToolExecution {
        val status = port(ctx).status()
        return ok { put("status", status.toJson()) }
    }
}

internal object AnztdroidOpenScreen : SelfTool {
    override val verb = Verb.SelfOpenScreen
    override val label = "Buka halaman anztdroid"
    override val risk = Risk.Write
    override val def = ToolDef(
        "mika_open_screen",
        Prompts.tool("mika_open_screen"),
        mapOf(
            "screen" to str("Which anztdroid screen to open.", SelfScreen.entries.map { it.wire }),
            "note" to str("Optional short reason shown to the user, in the user's language."),
        ),
        listOf("screen"),
    )

    override fun available(ctx: ToolContext) = ctx.config.selfOperate != null

    override suspend fun execute(a: Args, ctx: ToolContext): ToolExecution {
        val wire = a.str("screen")!!
        val screen = SelfScreen.of(wire) ?: throw ArgError("screen", "must be one of ${SelfScreen.entries.joinToString("|") { it.wire }}")
        val note = a.str("note", max = 200)
        return ToolExecution(operate(ctx).openScreen(screen, note).toJson())
    }
}

internal object AnztdroidOpenFile : SelfTool {
    override val verb = Verb.SelfOpenFile
    override val label = "Buka berkas"
    override val risk = Risk.Write
    override val def = ToolDef(
        "mika_open_file",
        Prompts.tool("mika_open_file"),
        mapOf(
            "path" to str("Sandbox path of a file under /workspace, e.g. /workspace/out/report.pdf."),
            "name" to str("Optional display name; defaults to the file name."),
        ),
        listOf("path"),
    )

    override fun available(ctx: ToolContext) = ctx.config.selfOperate != null

    override suspend fun execute(a: Args, ctx: ToolContext): ToolExecution {
        val path = a.str("path", max = 1000)!!
        if (!path.startsWith(SandboxPaths.WORKSPACE + "/") || path.split('/').any { it == ".." }) {
            return fail("invalid_path", "path must be a file under ${SandboxPaths.WORKSPACE}/")
        }
        val name = a.str("name", max = 200)
        return ToolExecution(operate(ctx).openFile(path, name).toJson())
    }
}

internal object AnztdroidNotify : SelfTool {
    override val verb = Verb.SelfNotify
    override val label = "Kirim notifikasi"
    override val risk = Risk.Write
    override val def = ToolDef(
        "mika_notify",
        Prompts.tool("mika_notify"),
        mapOf(
            "title" to str("Short notification title, in the user's language."),
            "body" to str("What happened, in one or two sentences, in the user's language."),
            "screen" to str("Optional anztdroid screen to open from the notification.", SelfScreen.entries.map { it.wire }),
        ),
        listOf("title", "body"),
    )

    override fun available(ctx: ToolContext) = ctx.config.selfOperate != null

    override suspend fun execute(a: Args, ctx: ToolContext): ToolExecution {
        if (ctx.selfNotifies >= MAX_NOTIFY) return fail("rate_limited", "At most $MAX_NOTIFY notifications per task.")
        val title = a.str("title", max = 120)!!
        val body = a.str("body", max = 500)!!
        val screen = a.str("screen")?.let { wire ->
            SelfScreen.of(wire) ?: throw ArgError("screen", "must be one of ${SelfScreen.entries.joinToString("|") { it.wire }}")
        }
        val result = operate(ctx).notify(title, body, screen)
        if (result.notified) ctx.selfNotifies++
        return ToolExecution(result.toJson())
    }

    private const val MAX_NOTIFY = 3
}

internal object AnztdroidCopy : SelfTool {
    override val verb = Verb.SelfCopy
    override val label = "Salin teks"
    override val risk = Risk.Write
    override val def = ToolDef(
        "mika_copy",
        Prompts.tool("mika_copy"),
        mapOf("text" to str("The text to put on the clipboard.")),
        listOf("text"),
    )

    override fun available(ctx: ToolContext) = ctx.config.selfOperate != null

    override suspend fun execute(a: Args, ctx: ToolContext): ToolExecution {
        val text = a.str("text", max = 4000)!!
        if (!operate(ctx).copy(text)) return fail("copy_failed", "The clipboard is not available.")
        return ok { put("copied", text.length) }
    }
}

internal object AnztdroidOpenInBrowser : SelfTool {
    override val verb = Verb.SelfOpenBrowser
    override val label = "Buka di browser"
    override val risk = Risk.External
    override val approvalRisk = ApprovalRisk(ActionRisk.External)
    override val logged = true
    override val def = ToolDef(
        "mika_open_in_browser",
        Prompts.tool("mika_open_in_browser"),
        mapOf(
            "url" to str("http/https URL to open in the user's browser."),
            "show" to bool("Switch to the page now (default true). Background tabs need multi-tab support."),
        ),
        listOf("url"),
    )

    override fun available(ctx: ToolContext) = ctx.config.selfOperate != null

    override suspend fun execute(a: Args, ctx: ToolContext): ToolExecution {
        val url = a.str("url", max = SelfUrlPolicy.MAX_URL)!!.trim()
        SelfUrlPolicy.check(url)?.let { return fail("invalid_url", it) }
        val show = a.bool("show", true)
        val port = operate(ctx)
        val state = port.browserState()
        if (state.loaned) return fail("page_in_use", "That page is borrowed by a task right now; do not take it over.")
        if (!show && !state.multiTab) return fail("not_supported", "Background tabs need multi-tab; open the page in the browser instead.")
        if (ctx.selfBrowserOps >= MAX_BROWSER) return fail("rate_limited", "At most $MAX_BROWSER browser actions per task.")
        val ask = ctx.ask ?: return fail("needs_user", "No one can be asked to approve opening the page; nothing was opened.")
        val consent = port.browserConsent(url, null, state.pageOpen && !state.multiTab)
        ctx.selfBrowserOps++
        val answer = ask.awaitAnswer(consent.prompt, listOf(consent.allow, consent.deny))
        if (answer != consent.allow) return fail("declined", "The user did not approve opening the page.")
        return ToolExecution(port.openInBrowser(url, show, a.str("reason", max = 200)).toJson())
    }

    override fun logTarget(o: kotlinx.serialization.json.JsonObject, r: ToolExecution, ctx: ToolContext): String? =
        o.argStr("url")?.let(SelfUrlPolicy::host) ?: o.argStr("url")
}

internal object AnztdroidSearchInBrowser : SelfTool {
    override val verb = Verb.SelfSearch
    override val label = "Cari di browser"
    override val risk = Risk.External
    override val approvalRisk = ApprovalRisk(ActionRisk.External)
    override val logged = true
    override val def = ToolDef(
        "mika_search_in_browser",
        Prompts.tool("mika_search_in_browser"),
        mapOf(
            "query" to str("What to search for, 1-200 characters."),
            "show" to bool("Switch to the results now (default true)."),
        ),
        listOf("query"),
    )

    override fun available(ctx: ToolContext) = ctx.config.selfOperate != null

    override suspend fun execute(a: Args, ctx: ToolContext): ToolExecution {
        val query = a.str("query", max = 200)!!.trim()
        if (query.isEmpty()) return fail("invalid_query", "query must not be blank")
        val show = a.bool("show", true)
        val port = operate(ctx)
        val state = port.browserState()
        if (state.loaned) return fail("page_in_use", "That page is borrowed by a task right now; do not take it over.")
        if (!show && !state.multiTab) return fail("not_supported", "Background tabs need multi-tab; open the results in the browser instead.")
        if (ctx.selfBrowserOps >= MAX_BROWSER) return fail("rate_limited", "At most $MAX_BROWSER browser actions per task.")
        val ask = ctx.ask ?: return fail("needs_user", "No one can be asked to approve the search; nothing was opened.")
        val consent = port.browserConsent("", query, state.pageOpen && !state.multiTab)
        ctx.selfBrowserOps++
        val answer = ask.awaitAnswer(consent.prompt, listOf(consent.allow, consent.deny))
        if (answer != consent.allow) return fail("declined", "The user did not approve the search.")
        return ToolExecution(port.searchInBrowser(query, show).toJson())
    }

    override fun logTarget(o: kotlinx.serialization.json.JsonObject, r: ToolExecution, ctx: ToolContext): String? = o.argStr("query")
}

internal object AnztdroidSites : SelfTool {
    override val verb = Verb.SelfSites
    override val label = "Lihat login situs"
    override val risk = Risk.Read
    override val offScreen = false
    override val concurrency = Concurrency.ParallelSafe
    override val def = ToolDef("mika_sites", Prompts.tool("mika_sites"))

    override fun available(ctx: ToolContext) = ctx.config.selfOperate != null

    override suspend fun execute(a: Args, ctx: ToolContext): ToolExecution {
        val sites = operate(ctx).sites()
        return ok {
            putJsonArray("sites") {
                sites.forEach { s ->
                    addJsonObject {
                        put("host", s.host)
                        put("loggedIn", s.loggedIn)
                        if (s.challenged) put("challenged", true)
                    }
                }
            }
        }
    }
}

internal object AnztdroidUserPage : SelfTool {
    override val verb = Verb.SelfUserPage
    override val label = "Lihat halaman terbuka"
    override val risk = Risk.Read
    override val offScreen = false
    override val concurrency = Concurrency.ParallelSafe
    override val def = ToolDef("mika_user_page", Prompts.tool("mika_user_page"))

    override fun available(ctx: ToolContext) = ctx.config.selfOperate != null

    override suspend fun execute(a: Args, ctx: ToolContext): ToolExecution {
        val state = operate(ctx).browserState()
        return ok {
            put("pageOpen", state.pageOpen)
            state.host?.let { put("host", it) }
            state.title?.let { put("title", it) }
            state.url?.let { put("url", it) }
            put("loaned", state.loaned)
            put("multiTab", state.multiTab)
        }
    }
}

internal object AnztdroidLoginSite : SelfTool {
    override val verb = Verb.SelfLogin
    override val label = "Minta login situs"
    override val risk = Risk.External
    override val approvalRisk = ApprovalRisk(ActionRisk.External)
    override val logged = true
    override val def = ToolDef(
        "mika_login_site",
        Prompts.tool("mika_login_site"),
        mapOf("host" to str("Site host to sign in to, e.g. example.com.")),
        listOf("host"),
    )

    override fun available(ctx: ToolContext) = ctx.config.selfOperate != null

    override suspend fun execute(a: Args, ctx: ToolContext): ToolExecution {
        val raw = a.str("host", max = 300)!!.trim()
        val host = SelfUrlPolicy.hostOf(raw) ?: return fail("invalid_host", "host must be a site host such as example.com")
        val port = operate(ctx)
        val state = port.browserState()
        if (state.loaned) return fail("page_in_use", "That page is borrowed by a task right now; do not take it over.")
        if (ctx.selfBrowserOps >= MAX_BROWSER) return fail("rate_limited", "At most $MAX_BROWSER browser actions per task.")
        val ask = ctx.ask ?: return fail("needs_user", "No one can be asked to approve the sign-in page; nothing was opened.")
        val consent = port.loginConsent(host, state.pageOpen)
        ctx.selfBrowserOps++
        val answer = ask.awaitAnswer(consent.prompt, listOf(consent.allow, consent.deny))
        if (answer != consent.allow) return fail("declined", "The user did not approve opening the sign-in page.")
        return ToolExecution(port.loginSite(host).toJson())
    }

    override fun logTarget(o: kotlinx.serialization.json.JsonObject, r: ToolExecution, ctx: ToolContext): String? = o.argStr("host")
}

internal object AnztdroidConfirmLogin : SelfTool {
    override val verb = Verb.SelfConfirmLogin
    override val label = "Verifikasi login"
    override val risk = Risk.Write
    override val logged = true
    override val def = ToolDef("mika_confirm_login", Prompts.tool("mika_confirm_login"))

    override fun available(ctx: ToolContext) = ctx.config.selfOperate != null

    override suspend fun execute(a: Args, ctx: ToolContext): ToolExecution =
        ToolExecution(operate(ctx).confirmLogin().toJson())
}

internal object AnztdroidFavorites : SelfTool {
    override val verb = Verb.SelfFavorites
    override val label = "Situs favorit"
    override val risk = Risk.Write
    override val logged = true
    override val def = ToolDef(
        "mika_favorites",
        Prompts.tool("mika_favorites"),
        mapOf(
            "op" to str("list (default), add, or remove.", listOf("list", "add", "remove")),
            "host" to str("Site host for add/remove, e.g. example.com."),
        ),
    )

    override fun available(ctx: ToolContext) = ctx.config.selfOperate != null

    override suspend fun execute(a: Args, ctx: ToolContext): ToolExecution {
        val op = a.str("op") ?: "list"
        if (op !in setOf("list", "add", "remove")) throw ArgError("op", "must be list, add or remove")
        val host = if (op == "list") null else {
            val raw = a.str("host", max = 300) ?: return fail("missing_host", "host is required for add and remove.")
            SelfUrlPolicy.hostOf(raw) ?: return fail("invalid_host", "host must be a site host such as example.com")
        }
        val list = operate(ctx).favorites(op, host)
        return ok {
            putJsonArray("favorites") {
                list.forEach { f ->
                    addJsonObject {
                        put("host", f.host)
                        put("loggedIn", f.loggedIn)
                    }
                }
            }
        }
    }

    override fun logTarget(o: kotlinx.serialization.json.JsonObject, r: ToolExecution, ctx: ToolContext): String? =
        listOfNotNull(o.argStr("op"), o.argStr("host")).joinToString(" ").ifEmpty { null }
}

private const val MAX_BROWSER = 5

internal object SelfGroup {
    val tools: List<AgentTool> = listOf(
        AnztdroidStatus, AnztdroidOpenScreen, AnztdroidOpenFile, AnztdroidNotify, AnztdroidCopy,
        AnztdroidOpenInBrowser, AnztdroidSearchInBrowser, AnztdroidSites, AnztdroidUserPage, AnztdroidLoginSite, AnztdroidConfirmLogin, AnztdroidFavorites,
    )
}
