package com.anztdree.anztdroid.office

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.math.sin

/** Posisi bingkai foto avatar di dinding kantor (fraksi lebar/tinggi adegan). */
object OfficeSlots {
    const val AVATAR_LEFT = 0.715f
    const val AVATAR_TOP = 0.088f
    const val AVATAR_SIZE_FRACTION = 0.135f
    const val AVATAR_HEIGHT_FRACTION = 0.216f
}

/** Ruang virtual adegan: 100 x 62.5 satuan (rasio 16:10). */
private const val W = 100f
private const val H = 62.5f
private const val FLOOR_Y = 38f

/**
 * Adegan kantor bergaya 3D isometrik yang digambar penuh dengan Canvas Compose —
 * terlihat seperti gim, ringan, tanpa mesin 3D. Karakter duduk di meja menghadap
 * kita: saat diberi tugas ia mengetik, monitor menyala berisi baris kerja;
 * saat senggang ia duduk rileks dengan uap kopi.
 */
@Composable
fun OfficeScene(
    style: OfficeStyle,
    working: Boolean,
    waiting: Boolean,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    val fast = rememberInfiniteTransition(label = "office-fast")
    val t by fast.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1300, easing = LinearEasing), RepeatMode.Restart),
        label = "office-typing",
    )
    val slow = rememberInfiniteTransition(label = "office-slow")
    val s by slow.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(6500, easing = LinearEasing), RepeatMode.Restart),
        label = "office-ambient",
    )
    val typing = if (reduceMotion) 0.42f else t
    val ambient = if (reduceMotion) 0.35f else s
    Canvas(modifier) { drawOfficeScene(style, working, waiting, typing, ambient) }
}

private fun Color.shade(f: Float): Color = Color(
    red = (red * f).coerceIn(0f, 1f),
    green = (green * f).coerceIn(0f, 1f),
    blue = (blue * f).coerceIn(0f, 1f),
    alpha = alpha,
)

private fun Color.on(alpha: Float): Color = copy(alpha = alpha)

private fun DrawScope.drawOfficeScene(style: OfficeStyle, working: Boolean, waiting: Boolean, t: Float, s: Float) {
    val k = size.width / W
    val wall = Color(style.wall)
    val floor = Color(style.floor)
    val desk = Color(style.desk)
    val glow = Color(style.glow)
    val skin = Color(style.skin)
    val hair = Color(style.hair)
    val shirt = Color(style.shirt)
    val pants = Color(style.pants)
    val night = style.night
    val edge = Color(0x30FFFFFF)
    val ink = Color(0xFF0A0E1C)

    withTransform({ scale(k, k, Offset.Zero) }) {
        // ---- Dinding belakang ----
        drawRect(
            Brush.verticalGradient(0f to wall.shade(if (night) 0.62f else 1.06f), 1f to wall.shade(if (night) 0.5f else 0.86f)),
            topLeft = Offset(0f, 0f), size = Size(W, FLOOR_Y),
        )
        // Panel aksen dinding (garis dekoratif)
        drawLine(wall.shade(1.28f).on(0.5f), Offset(0f, 4.2f), Offset(W, 4.2f), 0.5f)

        // ---- Lantai dengan garis perspektif ----
        drawRect(
            Brush.verticalGradient(0f to floor.shade(1.12f), 1f to floor.shade(0.72f)),
            topLeft = Offset(0f, FLOOR_Y), size = Size(W, H - FLOOR_Y),
        )
        listOf(43f, 49f, 56.5f).forEach { y ->
            drawLine(floor.shade(1.35f).on(0.35f), Offset(0f, y), Offset(W, y), 0.5f)
        }
        for (i in 0..4) {
            val x = 8f + i * 21f
            drawLine(floor.shade(1.35f).on(0.22f), Offset(x + (x - 50f) * 0.06f, FLOOR_Y), Offset(x, H), 0.5f)
        }
        // Skirting (lis dinding)
        drawRect(desk.shade(0.55f), topLeft = Offset(0f, FLOOR_Y - 1.6f), size = Size(W, 1.6f))

        // ---- Jendela (siang: matahari; malam: bulan + bintang) ----
        drawRoomWindow(night, glow, s, edge)

        // ---- Poster dinding ----
        drawPoster(style.poster, wall, glow, edge)

        // ---- Bingkai foto avatar di dinding (foto asisten ditempel di frame) ----
        drawRect(ink.shade(1.8f), topLeft = Offset(71f, 5f), size = Size(15.5f, 15.5f))
        drawRect(glow.on(0.65f), topLeft = Offset(71.5f, 5.5f), size = Size(14.5f, 14.5f), style = Stroke(0.35f))

        // ---- Karpet ----
        drawOval(Brush.radialGradient(listOf(glow.on(if (night) 0.14f else 0.18f), Color.Transparent), center = Offset(50f, 53f), radius = 27f),
            topLeft = Offset(23f, 47.5f), size = Size(54f, 11f))

        // ---- Bayangan meja & pot ----
        drawOval(Color.Black.on(0.30f), topLeft = Offset(24f, 45.5f), size = Size(52f, 4.5f))
        if (style.plant) drawOval(Color.Black.on(0.30f), topLeft = Offset(10.5f, 57.2f), size = Size(11f, 2.6f))

        // ---- Kursi (sandaran di belakang karakter) ----
        drawRoundRect(pants.shade(1.35f), topLeft = Offset(39.5f, 30.5f), size = Size(21f, 16f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(3f, 3f))
        drawRoundRect(edge, topLeft = Offset(39.5f, 30.5f), size = Size(21f, 16f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(3f, 3f), style = Stroke(0.4f))

        // ---- Karakter (tubuh atas menghadap kita) ----
        drawCharacter(style, working, waiting, t, s)

        // ---- Meja (di depan karakter, tampak atas memakai perspektif) ----
        drawDesk(desk, edge, night)

        // ---- Peralatan di meja: monitor, papan ketik, mug, lampu ----
        drawMonitor(working, waiting, glow, s, t)
        drawKeyboard(working, glow, t)
        drawMug(!working, s)
        drawLamp(style.glow, night || working, s)

        // ---- Tanaman hias ----
        if (style.plant) drawPlant(s)

        // ---- Ambience malam ----
        if (night) {
            drawRect(Color(0xFF040A1E).on(0.34f), topLeft = Offset(0f, 0f), size = Size(W, H))
        }
    }
}

private fun DrawScope.drawRoomWindow(night: Boolean, glow: Color, s: Float, edge: Color) {
    val l = 10f; val tp = 7f; val r = 28f; val b = 25f
    drawRoundRect(
        if (night) Brush.verticalGradient(listOf(Color(0xFF0A1633), Color(0xFF13245C)))
        else Brush.verticalGradient(listOf(Color(0xFF8FC7E8), Color(0xFFD8ECF6))),
        topLeft = Offset(l, tp), size = Size(r - l, b - tp), cornerRadius = androidx.compose.ui.geometry.CornerRadius(2f, 2f),
    )
    if (night) {
        // bulan + bintang berkelap-kelip
        drawCircle(Color(0xFFE8EEFF), 2.1f, Offset(r - 5.5f, tp + 5f))
        drawCircle(Color(0xFFE8EEFF).on(0.25f), 3.1f, Offset(r - 5.5f, tp + 5f))
        val twinkle = 0.35f + 0.45f * (sin(s * 2f * Math.PI.toFloat() * 3f) / 2f + 0.5f)
        listOf(Offset(l + 3.5f, tp + 3.5f), Offset(l + 8f, tp + 9f), Offset(l + 5f, tp + 14f), Offset(l + 13f, tp + 12f)).forEachIndexed { i, p ->
            drawCircle(Color.White.on(twinkle * (if (i % 2 == 0) 1f else 0.6f)), 0.45f, p)
        }
    } else {
        // matahari + berkas lembut
        drawCircle(Color(0xFFFFD98A), 2.6f, Offset(r - 6f, tp + 5.5f))
        drawCircle(Color(0xFFFFD98A).on(0.30f), 4.2f, Offset(r - 6f, tp + 5.5f))
        drawCircle(Color.White.on(0.35f), 1.4f, Offset(l + 6f, tp + 12f))
        drawCircle(Color.White.on(0.25f), 1.8f, Offset(l + 12f, tp + 8f))
    }
    // palang jendela + bingkai
    drawLine(Color(0xFF3A4555), Offset((l + r) / 2f, tp), Offset((l + r) / 2f, b), 0.8f)
    drawLine(Color(0xFF3A4555), Offset(l, (tp + b) / 2f), Offset(r, (tp + b) / 2f), 0.8f)
    drawRoundRect(edge, topLeft = Offset(l, tp), size = Size(r - l, b - tp), cornerRadius = androidx.compose.ui.geometry.CornerRadius(2f, 2f), style = Stroke(1.0f))
    // pantulan cahaya jendela ke lantai
    drawOval(if (night) Color(0xFF5C78C8).on(0.10f) else Color(0xFFBFE3F2).on(0.16f),
        topLeft = Offset(l - 1f, FLOOR_Y + 1.5f), size = Size(r - l + 4f, 7f))
}

private fun DrawScope.drawPoster(kind: Int, wall: Color, glow: Color, edge: Color) {
    if (kind == OfficePoster.None.ordinal) return
    val l = 33f; val tp = 8f; val r = 44.5f; val b = 21f
    drawRect(wall.shade(1.6f).on(0.9f), topLeft = Offset(l, tp), size = Size(r - l, b - tp))
    drawRect(edge, topLeft = Offset(l, tp), size = Size(r - l, b - tp), style = Stroke(0.5f))
    val cx = (l + r) / 2f; val cy = (tp + b) / 2f
    when (OfficePoster.entries[kind.coerceIn(0, OfficePoster.entries.size - 1)]) {
        OfficePoster.Circuit -> {
            val p = Path().apply {
                moveTo(l + 2.5f, tp + 4f); lineTo(cx - 1f, tp + 4f); lineTo(cx - 1f, cy)
                lineTo(r - 2.5f, cy); lineTo(r - 2.5f, b - 3f)
            }
            drawPath(p, glow.on(0.9f), style = Stroke(0.7f))
            drawLine(glow.on(0.5f), Offset(l + 2.5f, b - 3.5f), Offset(cx, b - 3.5f), 0.7f)
            listOf(Offset(cx - 1f, cy), Offset(r - 2.5f, cy), Offset(cx, b - 3.5f)).forEach { drawCircle(glow, 0.8f, it) }
        }
        OfficePoster.Energy -> {
            val bolt = Path().apply {
                moveTo(cx + 1.5f, tp + 2.5f); lineTo(l + 4f, cy + 1.5f); lineTo(cx - 0.8f, cy + 1.5f)
                lineTo(cx - 1.8f, b - 2.5f); lineTo(r - 4f, cy - 1.5f); lineTo(cx + 0.5f, cy - 1.5f); close()
            }
            drawPath(bolt, glow)
        }
        OfficePoster.Orbit -> {
            drawCircle(Color.White.on(0.85f), 1.6f, Offset(cx, cy))
            for (i in 1..2) {
                drawOval(glow.on(0.85f - i * 0.2f), topLeft = Offset(cx - 3.2f * i, cy - 1.3f * i), size = Size(6.4f * i, 2.6f * i), style = Stroke(0.55f))
            }
            drawCircle(glow, 0.7f, Offset(cx + 3.1f, cy - 0.9f))
        }
        OfficePoster.None -> Unit
    }
}

private fun DrawScope.drawDesk(desk: Color, edge: Color, night: Boolean) {
    // Permukaan meja (trapesium perspektif)
    val top = Path().apply {
        moveTo(30f, 44f); lineTo(72f, 44f); lineTo(74.5f, 47.2f); lineTo(27.5f, 47.2f); close()
    }
    drawPath(top, Brush.verticalGradient(0f to desk.shade(if (night) 0.85f else 1.12f), 1f to desk.shade(0.92f)))
    drawPath(top, edge, style = Stroke(0.4f))
    // Bibir depan meja
    drawRect(desk.shade(0.6f), topLeft = Offset(27.5f, 47.2f), size = Size(47f, 2.6f))
    drawRect(Color.Black.on(0.25f), topLeft = Offset(27.5f, 47.2f), size = Size(47f, 0.5f))
    // Kaki meja
    drawRect(desk.shade(0.5f), topLeft = Offset(31f, 49.8f), size = Size(2.6f, 8.2f))
    drawRect(desk.shade(0.5f), topLeft = Offset(68.4f, 49.8f), size = Size(2.6f, 8.2f))
    drawRect(desk.shade(0.42f), topLeft = Offset(33.6f, 57.4f), size = Size(34.8f, 0.9f))
}

private fun DrawScope.drawCharacter(style: OfficeStyle, working: Boolean, waiting: Boolean, t: Float, s: Float) {
    val skin = Color(style.skin)
    val hair = Color(style.hair)
    val shirt = Color(style.shirt)
    val pants = Color(style.pants)
    val ink = Color(0xFF10141F)

    val breathe = if (working) sin(t * 2f * Math.PI.toFloat()) * 0.30f else sin(s * 2f * Math.PI.toFloat()) * 0.45f
    val lean = if (working) 0.7f else 0f // agak condong ke meja saat sibuk
    translate(top = breathe + lean * 0.6f, left = 0f) {
        // Torso
        val torso = Path().apply {
            moveTo(43.2f, 33.6f)
            quadraticBezierTo(50f, 30.6f, 56.8f, 33.6f)
            lineTo(55.6f, 44.6f)
            lineTo(44.4f, 44.6f)
            close()
        }
        drawPath(torso, shirt)
        // Kerah
        drawLine(shirt.shade(0.78f), Offset(47.2f, 32.2f), Offset(50f, 34.6f), 0.9f)
        drawLine(shirt.shade(0.78f), Offset(52.8f, 32.2f), Offset(50f, 34.6f), 0.9f)
        // Lengan: mengetik cepat saat bekerja, rileks saat senggang
        val phase = t * 2f * Math.PI.toFloat()
        val handL = if (working) Offset(45.8f, 44.9f).let { Offset(it.x, it.y + sin(phase * 2f) * 0.7f) }
        else Offset(45.4f, 43.6f + sin(s * 2f * Math.PI.toFloat()) * 0.2f)
        val handR = if (working) Offset(54.4f, 44.9f).let { Offset(it.x, it.y + sin(phase * 2f + 2.1f) * 0.7f) }
        else Offset(54.8f, 43.2f)
        val armL = Path().apply { moveTo(43.6f, 35.2f); quadraticBezierTo(40.2f, 40.5f, handL.x, handL.y - 1.2f) }
        val armR = Path().apply { moveTo(56.4f, 35.2f); quadraticBezierTo(59.8f, 40.5f, handR.x, handR.y - 1.2f) }
        drawPath(armL, shirt.shade(0.88f), style = Stroke(2.7f, cap = androidx.compose.ui.graphics.StrokeCap.Round))
        drawPath(armR, shirt.shade(0.88f), style = Stroke(2.7f, cap = androidx.compose.ui.graphics.StrokeCap.Round))
        drawCircle(skin, 1.25f, handL)
        drawCircle(skin, 1.25f, handR)

        // Kepala
        drawCircle(hair, 4.9f, Offset(50f, 26.1f)) // rambut di belakang
        drawCircle(skin, 4.5f, Offset(50f, 27.3f))
        drawCircle(skin.shade(0.92f), 0.9f, Offset(45.6f, 27.6f)) // telinga
        drawCircle(skin.shade(0.92f), 0.9f, Offset(54.4f, 27.6f))
        // Poni rambut di dahi
        val fringe = Path().apply {
            moveTo(45.5f, 26.4f)
            quadraticBezierTo(47f, 23.2f, 50f, 23f)
            quadraticBezierTo(53f, 23.2f, 54.5f, 26.4f)
            quadraticBezierTo(50f, 24.8f, 45.5f, 26.4f)
            close()
        }
        drawPath(fringe, hair)
        // Wajah: mata berkedip; saat bekerja menatap papan ketik; saat menunggu alis naik
        val blink = (t % 1f) < 0.045f
        val eyeY = if (working) 27.9f else 27.0f
        if (blink) {
            drawLine(ink, Offset(48.1f, eyeY), Offset(49.1f, eyeY), 0.5f)
            drawLine(ink, Offset(50.9f, eyeY), Offset(51.9f, eyeY), 0.5f)
        } else {
            drawCircle(ink, 0.48f, Offset(48.6f, eyeY))
            drawCircle(ink, 0.48f, Offset(51.4f, eyeY))
            drawCircle(Color.White.on(0.9f), 0.16f, Offset(48.75f, eyeY - 0.2f))
            drawCircle(Color.White.on(0.9f), 0.16f, Offset(51.55f, eyeY - 0.2f))
        }
        val smile = Path().apply {
            if (waiting) {
                moveTo(48.4f, 30.2f); quadraticBezierTo(50f, 29.2f, 51.6f, 30.2f)
            } else {
                moveTo(47.9f, 29.8f); quadraticBezierTo(50f, 31.4f, 52.1f, 29.8f)
            }
        }
        drawPath(smile, ink.on(0.85f), style = Stroke(0.5f, cap = androidx.compose.ui.graphics.StrokeCap.Round))
        // Pipi
        drawCircle(Color(0xFFE58A8A).on(0.35f), 0.7f, Offset(46.6f, 29.1f))
        drawCircle(Color(0xFFE58A8A).on(0.35f), 0.7f, Offset(53.4f, 29.1f))
    }
}

private fun DrawScope.drawMonitor(working: Boolean, waiting: Boolean, glow: Color, s: Float, t: Float) {
    val bezel = Color(0xFF0D1220)
    val stand = Color(0xFF1A2138)
    // Kaki monitor
    drawOval(stand, topLeft = Offset(62.5f, 43f), size = Size(7f, 1.4f))
    drawRect(stand, topLeft = Offset(65.2f, 39.2f), size = Size(1.6f, 4.2f))
    // Bodi monitor (menghadap kita, di sisi kanan meja)
    drawRoundRect(bezel, topLeft = Offset(56.5f, 26.5f), size = Size(19f, 13.5f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.2f, 1.2f))
    val screenColor = when {
        waiting -> Color(0xFFFFB340)
        working -> glow
        else -> Color(0xFF24314F)
    }
    val screenAlpha = when {
        waiting -> 0.85f
        working -> 0.68f + 0.14f * sin(t * 2f * Math.PI.toFloat())
        else -> 0.5f
    }
    drawRoundRect(Brush.verticalGradient(0f to Color(0xFF060A18), 0.35f to screenColor.on(screenAlpha), 1f to Color(0xFF060A18)),
        topLeft = Offset(58f, 28f), size = Size(16f, 10.5f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(0.6f, 0.6f))
    if (waiting) {
        // Tanda seru berdenyut: butuh persetujuan pemilik
        val pulse = 0.6f + 0.4f * sin(t * 2f * Math.PI.toFloat() * 2f)
        drawLine(Color(0xFF1C1408).on(0.9f), Offset(66f, 30.2f), Offset(66f, 34.6f), 1.6f)
        drawCircle(Color(0xFF1C1408).on(0.9f), 0.9f, Offset(66f, 36.6f))
        drawCircle(Color.White.on(pulse * 0.5f), 6f, Offset(66f, 33f))
    } else if (working) {
        // Baris kerja berjalan di layar
        val rowH = 1.35f
        val scroll = (t * rowH * 2f) % (rowH * 2f)
        for (i in 0..7) {
            val y = 29f + i * rowH + scroll
            if (y > 38f) continue
            val width = 4f + 8.5f * ((sin(i * 2.7f + t * 6f) + 1f) / 2f)
            drawRoundRect(Color.White.on(0.5f - i * 0.04f), topLeft = Offset(59.5f, y), size = Size(width, 0.55f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(0.25f, 0.25f))
        }
        // kursor berkedip
        if ((t % 1f) < 0.6f) drawRect(Color.White.on(0.8f), topLeft = Offset(59.5f, 36.9f), size = Size(1.2f, 0.7f))
        // cahaya layar memantul ke meja
        drawOval(glow.on(0.16f), topLeft = Offset(57f, 43.4f), size = Size(18f, 3.4f))
    } else {
        // Senggang: layar tidur dengan riak pelan
        val ripple = (s % 1f)
        drawCircle(glow.on(0.20f * (1f - ripple)), 1.5f + ripple * 7f, Offset(66f, 33f), style = Stroke(0.4f))
        drawCircle(glow.on(0.5f), 0.7f, Offset(66f, 33f))
    }
}

private fun DrawScope.drawKeyboard(working: Boolean, glow: Color, t: Float) {
    val kb = Path().apply {
        moveTo(43.5f, 45.1f); lineTo(56.5f, 45.1f); lineTo(58f, 46.9f); lineTo(42f, 46.9f); close()
    }
    drawPath(kb, Color(0xFF1B2338))
    drawPath(kb, Color(0x30FFFFFF), style = Stroke(0.35f))
    if (working) {
        for (i in 0..4) {
            val lit = ((t * 5f).toInt() + i) % 5 == 0
            drawRect(if (lit) glow.on(0.85f) else Color(0x2EFFFFFF),
                topLeft = Offset(45f + i * 2.3f, 45.6f), size = Size(1.6f, 0.7f))
        }
    } else {
        for (i in 0..4) drawRect(Color(0x2EFFFFFF), topLeft = Offset(45f + i * 2.3f, 45.6f), size = Size(1.6f, 0.7f))
    }
}

private fun DrawScope.drawMug(steaming: Boolean, s: Float) {
    drawRect(Color(0xFFD65A4A), topLeft = Offset(34.2f, 41.6f), size = Size(4f, 4.6f))
    drawOval(Color(0xFFB03E30), topLeft = Offset(34.2f, 41.2f), size = Size(4f, 1.4f))
    drawOval(Color(0xFF2A1815), topLeft = Offset(35.1f, 41.45f), size = Size(2.2f, 0.9f))
    // Pegangan
    drawCircle(Color(0xFFD65A4A), 1.1f, Offset(38.8f, 43.6f), style = Stroke(0.7f))
    if (steaming) {
        val rise = (s * 3f) % 1f
        for (i in 0..1) {
            val phase = (rise + i * 0.5f) % 1f
            val alpha = (0.45f * (1f - phase)).coerceIn(0f, 1f)
            val sway = sin((phase * 4f + i) * Math.PI.toFloat()) * 0.8f
            val steam = Path().apply {
                moveTo(35.6f + i * 1.6f, 40.8f - phase * 4.5f)
                quadraticBezierTo(36.4f + sway, 39.6f - phase * 4.5f, 35.8f + sway * 0.6f, 38.6f - phase * 4.5f)
            }
            drawPath(steam, Color.White.on(alpha), style = Stroke(0.5f, cap = androidx.compose.ui.graphics.StrokeCap.Round))
        }
    }
}

private fun DrawScope.drawLamp(glowArgb: Int, on: Boolean, s: Float) {
    val glow = Color(glowArgb)
    val metal = Color(0xFF3C4656)
    // Kaki lampu di meja sisi kiri
    drawOval(metal, topLeft = Offset(29f, 43.4f), size = Size(6f, 1.3f))
    drawLine(metal, Offset(32f, 43.6f), Offset(30.2f, 35.5f), 1.1f)
    drawLine(metal, Offset(30.2f, 35.5f), Offset(34.2f, 33.8f), 1.1f)
    drawOval(Color(0xFF2A3248), topLeft = Offset(32.6f, 32.2f), size = Size(3.6f, 2.4f))
    if (on) {
        val flicker = 0.85f + 0.15f * sin(s * 2f * Math.PI.toFloat() * 4f)
        drawCircle(glow.on(0.20f * flicker), 11f, Offset(34.4f, 34.4f))
        drawCircle(glow.on(0.5f * flicker), 3.4f, Offset(34.4f, 34.4f))
        val cone = Path().apply {
            moveTo(34.4f, 34.6f); lineTo(24f, 46.5f); lineTo(44f, 46.5f); close()
        }
        drawPath(cone, Brush.verticalGradient(0f to glow.on(0.14f), 1f to glow.on(0.03f)))
        drawOval(glow.on(0.35f), topLeft = Offset(26f, 44.6f), size = Size(17f, 2.6f))
    }
}

private fun DrawScope.drawPlant(s: Float) {
    val pot = Color(0xFFA65E3F)
    val leaf = Color(0xFF3FA968)
    val leafDark = Color(0xFF2E8352)
    drawRect(pot, topLeft = Offset(12.5f, 51.5f), size = Size(8f, 6f))
    drawRect(pot.shade(0.8f), topLeft = Offset(11.8f, 51f), size = Size(9.4f, 1.6f))
    val sway = sin(s * 2f * Math.PI.toFloat()) * 2.2f
    val cxp = 16.5f; val cyp = 51.2f
    listOf(
        Triple(-52f, 6.4f, leafDark), Triple(-20f, 7.2f, leaf),
        Triple(8f, 7.6f, leaf), Triple(38f, 6.6f, leafDark), Triple(0f, 8.6f, leaf),
    ).forEachIndexed { i, (deg, len, color) ->
        rotate(degrees = deg + sway * (if (i % 2 == 0) 1f else -0.7f), pivot = Offset(cxp, cyp)) {
            drawOval(
                Brush.verticalGradient(0f to color.shade(1.15f), 1f to color),
                topLeft = Offset(cxp - 1.3f, cyp - len), size = Size(2.6f, len),
            )
        }
    }
}
