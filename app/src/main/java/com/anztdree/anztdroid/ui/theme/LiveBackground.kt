package com.anztdree.anztdroid.ui.theme

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

private const val LIVE_PERIOD_MS = 18_000

/** Fase animasi 0..1; jika animasi sistem dimatikan, latar tetap tergambar dalam satu pose statis. */
@Composable
private fun livePhase(): State<Float> {
    val context = LocalContext.current
    val still = remember(context) { animationsOff(context) }
    if (still) return remember { mutableStateOf(0.32f) }
    val transition = rememberInfiniteTransition(label = "latar-hidup")
    return transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(LIVE_PERIOD_MS, easing = LinearEasing)),
        label = "fase-latar",
    )
}

/**
 * Animasi latar orbit elektron untuk SEMUA halaman.
 * Dipasang di belakang konten: panggil SETELAH `.background(AnztdroidTheme.colors.bg)`.
 * Gambarannya samar (nebula biru + garis orbit + titik elektron bercahaya) sehingga
 * teks di atasnya tetap terang dan mudah dibaca.
 */
@Composable
fun Modifier.liveBackdrop(): Modifier {
    val colors = AnztdroidTheme.colors
    val phase = livePhase()
    return drawBehind { drawLiveScene(this, phase.value, colors) }
}

private class LiveOrbit(val rx: Float, val ry: Float, val rotation: Float, val speed: Float, val dots: List<Float>)

private val LiveOrbits = listOf(
    LiveOrbit(rx = 0.60f, ry = 0.23f, rotation = -14f, speed = 1.0f, dots = listOf(0f, 0.5f)),
    LiveOrbit(rx = 0.42f, ry = 0.17f, rotation = 18f, speed = -1.35f, dots = listOf(0.25f)),
    LiveOrbit(rx = 0.26f, ry = 0.11f, rotation = 6f, speed = 0.85f, dots = listOf(0.6f)),
)

private fun drawLiveScene(scope: DrawScope, phase: Float, c: AnztdroidColors) {
    val w = scope.size.width
    val h = scope.size.height
    if (w <= 0f || h <= 0f) return
    val cx = w / 2f
    val cy = h * 0.36f

    // 1) Nebula biru yang bergeser sangat pelan — kesan hidup tanpa mengganggu teks.
    val drift = w * 0.06f
    val angle = (phase * 2.0 * Math.PI)
    val nebulas = listOf(
        Offset(cx + (sin(angle) * drift).toFloat(), cy + (cos(angle * 0.9) * drift * 0.7f).toFloat()) to w * 0.60f,
        Offset(w * 0.86f + (sin(angle + 2.1) * drift).toFloat(), h * 0.82f + (cos(angle + 1.2) * drift * 0.6f).toFloat()) to w * 0.50f,
    )
    for ((center, radius) in nebulas) {
        scope.drawCircle(
            Brush.radialGradient(listOf(c.accent.copy(alpha = 0.09f), Color.Transparent), center, radius),
            radius,
            center,
        )
    }

    // 2) Tiga orbit elips dengan elektron berjalan terus-menerus.
    val hairline = Stroke(1.dp.toPx())
    for (orbit in LiveOrbits) {
        val rx = orbit.rx * w
        val ry = orbit.ry * w
        val pivot = Offset(cx, cy)
        scope.rotate(orbit.rotation, pivot) {
            scope.drawOval(
                c.ink.copy(alpha = 0.055f),
                topLeft = Offset(cx - rx, cy - ry),
                size = Size(rx * 2f, ry * 2f),
                style = hairline,
            )
        }
        for (offset in orbit.dots) {
            val t = ((phase * orbit.speed + offset) % 1f + 1f) % 1f
            val a = (t * 2.0 * Math.PI)
            val dot = Offset(cx + (rx * cos(a)).toFloat(), cy + (ry * sin(a)).toFloat())
            scope.rotate(orbit.rotation, pivot) {
                val glow = 11.dp.toPx()
                scope.drawCircle(
                    Brush.radialGradient(listOf(c.accent.copy(alpha = 0.34f), Color.Transparent), dot, glow),
                    glow,
                    dot,
                )
                scope.drawCircle(c.accent, 2.6f.dp.toPx(), dot)
                scope.drawCircle(Color.White.copy(alpha = 0.9f), 1.2f.dp.toPx(), dot)
            }
        }
    }
}
