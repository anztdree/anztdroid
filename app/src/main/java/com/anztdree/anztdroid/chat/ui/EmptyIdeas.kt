package com.anztdree.anztdroid.chat.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.provider.MediaStore
import android.provider.Settings
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import com.anztdree.anztdroid.R
import com.anztdree.anztdroid.i18n.tr
import com.anztdree.anztdroid.i18n.uiLocale
import kotlin.math.max
import kotlin.random.Random
import com.anztdree.anztdroid.settings.RecommendedTask
import com.anztdree.anztdroid.ui.theme.AnztdroidIcons

/**
 */
internal data class Idea(val task: RecommendedTask, val app: ImageBitmap?, val fallback: ImageVector, val site: Int? = null, val blurb: String? = null)

internal data class NebulaApp(val key: String, val icon: ImageBitmap, val tint: Color, val idea: Idea?)

internal data class Promo(val id: String, val idea: Idea, val appKey: String?)

private class Seed(val id: String, val text: Int, val intent: () -> Intent, val fallback: ImageVector)

private val seeds = listOf(
    Seed("maps", R.string.chat_idea_maps, { Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=coffee")) }, AnztdroidIcons.Globe),
    Seed("camera", R.string.chat_idea_camera, { Intent(MediaStore.ACTION_IMAGE_CAPTURE) }, AnztdroidIcons.Camera),
    Seed("sms", R.string.chat_idea_sms, { Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")) }, AnztdroidIcons.Message),
    Seed("news", R.string.chat_idea_news, { Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")) }, AnztdroidIcons.Search),
    Seed("dark", R.string.chat_idea_dark, { Intent(Settings.ACTION_SETTINGS) }, AnztdroidIcons.Moon),
    Seed("music", R.string.chat_idea_music, { Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC) }, AnztdroidIcons.Spark),
    Seed("email", R.string.chat_idea_email, { Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_EMAIL) }, AnztdroidIcons.Message),
    Seed("screenshot", R.string.chat_idea_screenshot, { Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY) }, AnztdroidIcons.Photo),
    Seed("meeting", R.string.chat_idea_meeting, { Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR) }, AnztdroidIcons.Calendar),
)

private const val MIN_LIBRARY = 8

internal const val NEBULA_MAX = 24

private const val ICON_PX = 128

/**
 */
internal data class EmptyIdeas(val apps: List<NebulaApp>, val promos: List<Promo>, val suggestions: List<Idea>)


internal object PromoSeen {
    private const val PREFS = "chat_empty_state"
    private const val KEY = "promos_done"
    fun all(context: Context): Set<String> = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getStringSet(KEY, emptySet()).orEmpty()
    fun mark(context: Context, id: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit().putStringSet(KEY, prefs.getStringSet(KEY, emptySet()).orEmpty() + id).apply()
    }
}

internal fun loadEmptyIdeas(context: Context, random: Random): EmptyIdeas {
    val pm = context.packageManager
    fun iconOf(pkg: String): ImageBitmap? = icons.getOrPut(pkg) {
        runCatching { renderIcon(pm.getApplicationIcon(pkg)).asImageBitmap() }.getOrNull() ?: return null
    }
    fun installed(pkg: String) = runCatching { pm.getApplicationInfo(pkg, 0); true }.getOrDefault(false)
    fun handler(intent: Intent): String? = runCatching {
        pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
            .map { it.activityInfo.packageName }.firstOrNull { it != "android" && !isOwn(context, it) }
    }.getOrNull()

    val nodes = LinkedHashMap<String, NebulaApp>()
    fun addNode(key: String, icon: ImageBitmap, idea: Idea?) {
        val old = nodes[key]
        if (old == null) nodes[key] = NebulaApp(key, icon, tintOf(key, icon), idea)
        else if (old.idea == null && idea != null) nodes[key] = old.copy(idea = idea)
    }

    val zh = uiLocale().language == "zh"
    val promos = ChatCopy.promos.mapIndexedNotNull { i, p ->
        val task = RecommendedTask("promo-$i", p.title, p.prompt)
        val (key, icon) = when (p.kind) {
            ChatCopy.ExampleKind.Web -> "site:github" to siteTile(context, R.drawable.ic_site_github)
            ChatCopy.ExampleKind.Follow -> when {
                zh -> "com.xingin.xhs".let { k -> k to (iconOf(k) ?: return@mapIndexedNotNull null) }
                installed("com.twitter.android") -> "com.twitter.android".let { k -> k to iconOf(k) }
                else -> "site:x" to siteTile(context, R.drawable.ic_site_x)
            }
            ChatCopy.ExampleKind.GroupChat -> "com.tencent.mm".let { k -> k to (iconOf(k) ?: return@mapIndexedNotNull null) }
            ChatCopy.ExampleKind.Share -> null to iconOf(context.packageName)
            else -> null to null
        }
        Promo(p.kind.name, Idea(task, icon, fallbackFor(p.kind), blurb = p.blurb), key)
    }
    promos.forEach { p -> if (p.appKey != null && p.idea.app != null) addNode(p.appKey, p.idea.app, null) }

    val library = IdeaLibrary.load(context, uiLocale()).mapIndexedNotNull { i, e ->
        val pkg = e.packages.firstOrNull { iconOf(it) != null } ?: return@mapIndexedNotNull null
        Triple(e, pkg, Idea(RecommendedTask("idea-lib-$i", e.text, e.text), iconOf(pkg), AnztdroidIcons.Spark))
    }
    val filler = if (library.size >= MIN_LIBRARY) emptyList() else seeds.mapNotNull { seed ->
        val pkg = handler(seed.intent()) ?: return@mapNotNull null
        val text = tr(seed.text)
        pkg to Idea(RecommendedTask("idea-${seed.id}", text, text), iconOf(pkg), seed.fallback)
    }
    val heroes = library.filter { IdeaLibrary.isHero(it.first) }.map { it.second to it.third } + filler
    heroes.shuffled(random).forEach { (pkg, idea) -> idea.app?.let { addNode(pkg, it, idea) } }
    library.forEach { (_, pkg, idea) -> idea.app?.let { addNode(pkg, it, null) } }
    IdeaLibrary.knownPackages(context).shuffled(random).forEach { pkg ->
        if (nodes.size < NEBULA_MAX && pkg !in nodes && !isOwn(context, pkg)) iconOf(pkg)?.let { addNode(pkg, it, null) }
    }

    val rows = IdeaLibrary.arrange(library.map { it.first.scene to it.third } + filler.map { "system" to it.second }, { it.first }, random)
    val suggestions = (0 until (rows.maxOfOrNull { it.size } ?: 0)).flatMap { i -> rows.mapNotNull { it.getOrNull(i)?.second } }.take(8)
    val seen = PromoSeen.all(context)
    return EmptyIdeas(nodes.values.take(NEBULA_MAX), promos.filter { it.id !in seen }, suggestions)
}

/**
 */
private fun renderIcon(d: android.graphics.drawable.Drawable): Bitmap {
    val bmp = Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    if (d is android.graphics.drawable.AdaptiveIconDrawable && (d.background != null || d.foreground != null)) {
        val pad = ICON_PX / 4
        listOf(d.background, d.foreground).forEach { layer ->
            layer ?: return@forEach
            layer.setBounds(-pad, -pad, ICON_PX + pad, ICON_PX + pad)
            layer.draw(canvas)
        }
        return bmp
    }
    val raw = d.toBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888)
    val px = IntArray(ICON_PX * ICON_PX).also { raw.getPixels(it, 0, ICON_PX, 0, 0, ICON_PX, ICON_PX) }
    var l = ICON_PX; var t = ICON_PX; var r = -1; var b = -1
    for (y in 0 until ICON_PX) for (x in 0 until ICON_PX) if ((px[y * ICON_PX + x] ushr 24) > 24) {
        if (x < l) l = x; if (x > r) r = x; if (y < t) t = y; if (y > b) b = y
    }
    if (r < l || b < t) return raw
    val side = max(r - l, b - t) + 1
    val cx = (l + r) / 2; val cy = (t + b) / 2
    val src = android.graphics.Rect(cx - side / 2, cy - side / 2, cx - side / 2 + side, cy - side / 2 + side)
    canvas.drawBitmap(raw, src, android.graphics.Rect(0, 0, ICON_PX, ICON_PX), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
    return bmp
}

private fun isOwn(context: Context, pkg: String) = pkg == context.packageName || pkg.startsWith("com.anztdree.anztdroid")

private fun siteTile(context: Context, res: Int): ImageBitmap = icons.getOrPut("site:$res") {
    val bmp = Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    canvas.drawColor(0xFF181717.toInt())
    val mark = ContextCompat.getDrawable(context, res)!!.mutate().apply { setTint(0xFFFFFFFF.toInt()) }
    val inset = (ICON_PX * 0.2f).toInt()
    mark.setBounds(inset, inset, ICON_PX - inset, ICON_PX - inset)
    mark.draw(canvas)
    bmp.asImageBitmap()
}

private fun tintOf(key: String, icon: ImageBitmap): Color = when (key) {
    "site:github" -> Color(0xFF2F81F7)
    "site:x" -> Color(0xFF8A8A8A)
    else -> {
        val small = Bitmap.createScaledBitmap(icon.asAndroidBitmap(), 24, 24, true)
        val px = IntArray(24 * 24).also { small.getPixels(it, 0, 24, 0, 0, 24, 24) }
        Color(dominantColor(px))
    }
}

/**
 */
internal fun dominantColor(argb: IntArray): Int {
    fun ch(px: Int) = intArrayOf((px shr 16) and 0xFF, (px shr 8) and 0xFF, px and 0xFF)
    val opaque = argb.filter { (it ushr 24) > 200 }
    if (opaque.isEmpty()) return 0xFF8A8A8A.toInt()
    val vivid = opaque.filter { px ->
        val c = ch(px); val max = c.max(); val min = c.min()
        max > 64 && (max - min).toFloat() / max > 0.35f
    }
    val src = if (vivid.size > opaque.size * 0.08) vivid else opaque
    val avg = IntArray(3) { k -> src.sumOf { ch(it)[k] } / src.size }
    val max = avg.max()
    val lift = if (max in 1 until 115) 115f / max else 1f
    val (r, g, b) = avg.map { (it * lift).toInt().coerceAtMost(255) }
    return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
}

private val icons = java.util.concurrent.ConcurrentHashMap<String, ImageBitmap>()

private fun fallbackFor(kind: ChatCopy.ExampleKind): ImageVector = when (kind) {
    ChatCopy.ExampleKind.Web -> AnztdroidIcons.Globe
    ChatCopy.ExampleKind.Follow -> AnztdroidIcons.Person
    ChatCopy.ExampleKind.GroupChat -> AnztdroidIcons.Message
    ChatCopy.ExampleKind.Share -> AnztdroidIcons.Share
    ChatCopy.ExampleKind.Alarm -> AnztdroidIcons.Alarm
    ChatCopy.ExampleKind.Schedule -> AnztdroidIcons.Calendar
}
