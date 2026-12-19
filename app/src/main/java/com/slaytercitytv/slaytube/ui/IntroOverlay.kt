package com.slaytercitytv.slaytube.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.slaytercitytv.slaytube.ui.components.AppLogo
import com.slaytercitytv.slaytube.ui.theme.Brand
import com.slaytercitytv.slaytube.ui.theme.gradient
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

// animacja powitania: logo + nazwa, lot do rogu, odłamki, odsłonięcie apki. Tap pomija.
// czasy w ms przed STRETCH, odłamki liczone w prawdziwym czasie
private const val TOTAL = 2500f
/** rozciągnięcie całej osi czasu: 1,6 daje około 4 sekund */
private const val STRETCH = 1.6f
private const val IMPACT = 1500f
private val LogoSize = 112.dp
private val TargetSize = 40.dp

private class Shard(val angle: Float, val speed: Float, val size: Float, val spin: Float, val color: Color, val round: Boolean)

@Composable
fun IntroOverlay(onDone: () -> Unit) {
    val clock = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        clock.animateTo(TOTAL * STRETCH, tween((TOTAL * STRETCH).toInt(), easing = LinearEasing))
        onDone()
    }
    val shards = remember {
        val r = Random(7)
        val colors = listOf(Brand.Red, Brand.Pink, Brand.Violet, Brand.Cyan, Color.White)
        // odłamki lecą głównie w prawo i w dół, bo za nimi jest róg ekranu
        List(26) {
            Shard(
                angle = Math.toRadians(r.nextDouble(-25.0, 115.0)).toFloat(),
                speed = r.nextFloat() * 520f + 220f,
                size = r.nextFloat() * 8f + 4f,
                spin = r.nextFloat() * 720f - 360f,
                color = colors[r.nextInt(colors.size)],
                round = r.nextInt(3) == 0,
            )
        }
    }

    val raw = clock.value          // prawdziwe ms
    val t = raw / STRETCH          // ms na osi czasu powyżej
    val bg = MaterialTheme.colorScheme.background
    val density = LocalDensity.current
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            // blokuje dotyk pod spodem, dotknięcie pomija animację
            .pointerInput(Unit) { detectTapGestures { onDone() } }
    ) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val px = { d: androidx.compose.ui.unit.Dp -> with(density) { d.toPx() } }
        val start = Offset(w / 2f, h / 2f - px(28.dp))
        // tam, gdzie na ekranie głównym stoi logo
        val target = Offset(px(16.dp + TargetSize / 2), px(statusTop + 8.dp + TargetSize / 2))

        // tło z rosnącą dziurą od rogu, przez którą widać aplikację
        val reveal = easeInOut(seg(t, 1550f, 2450f))
        val maxR = max(hypot(w - target.x, h - target.y), hypot(target.x, h - target.y)) + px(24.dp)
        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            drawRect(bg)
            if (reveal > 0f) {
                val r = maxR * reveal
                drawCircle(Color.Black, r, target, blendMode = BlendMode.Clear)
                // świecąca krawędź odsłaniania w kolorach marki
                val edge = 18.dp.toPx()
                drawCircle(
                    Brush.radialGradient(
                        0f to Color.Transparent,
                        ((r - edge) / (r + edge)).coerceIn(0f, 1f) to Color.Transparent,
                        (r / (r + edge)).coerceIn(0f, 1f) to Brand.Pink.copy(alpha = 0.55f * (1f - reveal)),
                        1f to Color.Transparent,
                        center = target, radius = r + edge,
                    ),
                    r + edge, target,
                )
            }

            if (t >= IMPACT) {
                // odłamki w prawdziwym czasie, żeby fizyka nie wyglądała jak w zwolnionym tempie
                val s = (raw - IMPACT * STRETCH) / 1000f
                // fala uderzeniowa
                val ring = seg(t, IMPACT, IMPACT + 500f)
                if (ring < 1f) {
                    drawCircle(
                        Brand.Pink.copy(alpha = 0.8f * (1f - ring)),
                        radius = 10.dp.toPx() + 90.dp.toPx() * ring,
                        center = target,
                        style = Stroke(width = 3.dp.toPx() * (1f - ring) + 0.5f),
                    )
                }
                // odłamki: lot, grawitacja, obrót, zanikanie
                val life = seg(raw, IMPACT * STRETCH, IMPACT * STRETCH + 1100f)
                if (life < 1f) {
                    val g = 900.dp.toPx()
                    shards.forEach { sh ->
                        val v = sh.speed.dp.toPx()
                        val p = Offset(
                            target.x + cos(sh.angle) * v * s,
                            target.y + sin(sh.angle) * v * s + g * s * s / 2f,
                        )
                        val sz = sh.size.dp.toPx() * (1f - 0.4f * life)
                        val col = sh.color.copy(alpha = 1f - life)
                        rotate(sh.spin * s, pivot = p) {
                            if (sh.round) drawCircle(col, sz / 2f, p)
                            else drawRoundRect(col, Offset(p.x - sz / 2f, p.y - sz / 2f), Size(sz, sz * 0.6f), CornerRadius(sz * 0.15f))
                        }
                    }
                }
            }
        }

        // logo: wejście ze sprężynką, potem lot do rogu
        if (t < IMPACT) {
            val appear = seg(t, 0f, 450f)
            val fly = easeInBack(seg(t, 1050f, IMPACT))
            val pos = lerp(start, target, fly)
            val scale = (0.6f + 0.4f * easeOutBack(appear)) * (1f + (TargetSize / LogoSize - 1f) * fly)
            Box(
                Modifier
                    .wrapContentSize(Alignment.TopStart)
                    .graphicsLayer {
                        translationX = pos.x - LogoSize.toPx() / 2f
                        translationY = pos.y - LogoSize.toPx() / 2f
                        scaleX = scale; scaleY = scale
                        rotationZ = -20f * fly
                        alpha = seg(t, 0f, 200f)
                    }
            ) { AppLogo(size = LogoSize) }
        }

        // nazwa pod logo
        val nameIn = easeOut(seg(t, 150f, 550f))
        val nameOut = seg(t, 850f, 1100f)
        if (nameOut < 1f) {
            Text(
                "SlayTube",
                style = MaterialTheme.typography.displaySmall.gradient(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .graphicsLayer {
                        translationY = start.y + LogoSize.toPx() / 2f + 18.dp.toPx() +
                            12.dp.toPx() * (1f - nameIn) + 8.dp.toPx() * nameOut
                        alpha = nameIn * (1f - nameOut)
                    }
            )
        }
    }
}

private fun seg(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f)
private fun lerp(a: Offset, b: Offset, f: Float) = Offset(a.x + (b.x - a.x) * f, a.y + (b.y - a.y) * f)
private fun easeOut(x: Float) = 1f - (1f - x).pow(3)
private fun easeInOut(x: Float) = if (x < .5f) 4f * x * x * x else 1f - (-2f * x + 2f).pow(3) / 2f
private fun easeOutBack(x: Float): Float { val c1 = 1.70158f; val c3 = c1 + 1f; return 1f + c3 * (x - 1f).pow(3) + c1 * (x - 1f).pow(2) }
// lekkie cofnięcie przed startem, jak rakieta
private fun easeInBack(x: Float): Float { val c1 = 1.4f; val c3 = c1 + 1f; return c3 * x * x * x - c1 * x * x }
