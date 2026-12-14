package com.scriptboss.animeowl.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.runtime.withFrameNanos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private class Spark(
    var x: Float, var y: Float, var vx: Float, var vy: Float,
    var life: Float, val total: Float, val color: Color,
)

private val palette = listOf(
    Color(0xFFFF4D8D), Color(0xFFFFC145), Color(0xFF7CFC9A),
    Color(0xFF5BD0FF), Color(0xFFB388FF), Color(0xFFFF8A4D),
)

/** Bursts of sparks while [running] is true. */
@Composable
fun Fireworks(running: Boolean, modifier: Modifier = Modifier.fillMaxSize()) {
    val sparks = remember { ArrayList<Spark>() }
    var frame by remember { mutableLongStateOf(0L) }
    var size by remember { mutableStateOfSize() }
    val density = LocalDensity.current.density

    LaunchedEffect(running) {
        sparks.clear()
        if (!running) {
            frame++
            return@LaunchedEffect
        }
        var last = withFrameNanos { it }
        var untilBurst = 0f
        while (true) {
            val now = withFrameNanos { it }
            val dt = ((now - last) / 1_000_000_000f).coerceAtMost(0.05f)
            last = now
            untilBurst -= dt
            if (untilBurst <= 0f && size.width > 0) {
                untilBurst = 0.35f + Random.nextFloat() * 0.4f
                val cx = size.width * (0.15f + Random.nextFloat() * 0.7f)
                val cy = size.height * (0.12f + Random.nextFloat() * 0.4f)
                val color = palette.random()
                repeat(34) {
                    val a = Random.nextFloat() * 6.2831855f
                    val v = (120f + Random.nextFloat() * 300f) * density
                    val life = 0.9f + Random.nextFloat() * 0.8f
                    sparks += Spark(cx, cy, cos(a) * v, sin(a) * v, life, life, color)
                }
            }
            val iter = sparks.iterator()
            while (iter.hasNext()) {
                val s = iter.next()
                s.life -= dt
                if (s.life <= 0f) { iter.remove(); continue }
                s.vy += 260f * density * dt
                s.x += s.vx * dt
                s.y += s.vy * dt
                s.vx *= 0.985f
            }
            frame = now
        }
    }

    Canvas(modifier.onSizeChanged { size = it }) {
        frame // read to redraw each frame
        for (s in sparks) {
            drawCircle(
                color = s.color.copy(alpha = (s.life / s.total).coerceIn(0f, 1f)),
                radius = 3f * density,
                center = Offset(s.x, s.y),
            )
        }
    }
}

private fun mutableStateOfSize() = androidx.compose.runtime.mutableStateOf(IntSize.Zero)
