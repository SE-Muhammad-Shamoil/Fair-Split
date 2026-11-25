package com.shamoil.fairsplit.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Shared motion values, so every animation in the app feels like the same hand. */
object Motion {
    const val SHORT = 220
    const val MEDIUM = 360
    const val LONG = 700
    /** Delay between list items as they appear. */
    const val STAGGER = 45
    val soft = tween<Float>(MEDIUM, easing = FastOutSlowInEasing)
    val bouncy = spring<Float>(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)
    /** Float heights for [bob]: small for inline icons, large for hero illustrations. */
    const val FLOAT_SMALL = 3f
    const val FLOAT_MEDIUM = 5f
    const val FLOAT_LARGE = 6f
    const val FLOAT_PERIOD = 1800
}

/** Squashes slightly while pressed, then springs back. */
fun Modifier.pressScale(interaction: InteractionSource): Modifier = composed {
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, Motion.bouncy, label = "press")
    graphicsLayer { scaleX = scale; scaleY = scale }
}

/**
 * Fades and lifts the element in the first time it's shown. [index] staggers items in a list so
 * they arrive one after another. Only the first few items wait, so long lists don't drag.
 */
fun Modifier.appear(index: Int = 0): Modifier = composed {
    // Saved state survives a lazy list scrolling the item away, so it only animates once.
    var shown by rememberSaveable { mutableStateOf(false) }
    val alpha = remember { Animatable(if (shown) 1f else 0f) }
    val lift = remember { Animatable(if (shown) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (shown) return@LaunchedEffect
        delay((index.coerceAtMost(8) * Motion.STAGGER).toLong())
        launch { alpha.animateTo(1f, tween(Motion.MEDIUM, easing = FastOutSlowInEasing)) }
        lift.animateTo(0f, tween(Motion.MEDIUM + 80, easing = FastOutSlowInEasing))
        shown = true
    }
    graphicsLayer {
        this.alpha = alpha.value
        translationY = lift.value * 18.dp.toPx()
    }
}

/** A gentle up-and-down float, for the water drop and the walkthrough icons. */
fun Modifier.bob(amount: Float = Motion.FLOAT_MEDIUM, periodMs: Int = Motion.FLOAT_PERIOD): Modifier = composed {
    val t = rememberInfiniteTransition(label = "bob")
    val y by t.animateFloat(
        -amount, amount,
        infiniteRepeatable(tween(periodMs, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bobY",
    )
    graphicsLayer { translationY = y.dp.toPx() }
}

/** Counts a number up (or down) to [target]; shows the exact value once it settles. */
@Composable
fun animatedPaisa(target: Long): Long {
    // Starts from the last value shown (saved across tab switches), so it only counts on change.
    var last by rememberSaveable { mutableLongStateOf(0L) }
    val a = remember { Animatable(last.toFloat()) }
    LaunchedEffect(target) {
        a.animateTo(target.toFloat(), tween(Motion.LONG, easing = FastOutSlowInEasing))
        last = target
    }
    return if (a.isRunning) a.value.toLong() else target
}

/**
 * A short confetti burst, drawn on a Canvas: about 36 soft-coloured pieces fly up and fall.
 * Plays once each time [trigger] changes to a new non-zero value.
 */
@Composable
fun ConfettiBurst(trigger: Int, modifier: Modifier = Modifier) {
    if (trigger == 0) return
    val progress = remember(trigger) { Animatable(0f) }
    LaunchedEffect(trigger) { progress.animateTo(1f, tween(1400, easing = androidx.compose.animation.core.LinearEasing)) }
    if (progress.value >= 1f) return
    val colors = listOf(
        androidx.compose.ui.graphics.Color(0xFF3FA58A), androidx.compose.ui.graphics.Color(0xFF2A7C9B),
        androidx.compose.ui.graphics.Color(0xFFFFD9A8), androidx.compose.ui.graphics.Color(0xFFE4DEFF),
        androidx.compose.ui.graphics.Color(0xFFFADCE8),
    )
    val pieces = remember(trigger) {
        val r = java.util.Random(trigger.toLong())
        List(36) { Triple(r.nextFloat() * 2f - 1f, 0.6f + r.nextFloat() * 0.8f, r.nextInt(colors.size)) }
    }
    androidx.compose.foundation.Canvas(modifier) {
        val t = progress.value
        val cx = size.width / 2f
        val cy = size.height * 0.55f
        pieces.forEachIndexed { i, (dx, speed, c) ->
            val x = cx + dx * size.width * 0.45f * t
            // Up first, then gravity pulls it down.
            val y = cy - speed * size.height * 0.7f * t + size.height * 0.9f * t * t
            val alpha = (1f - t).coerceIn(0f, 1f)
            rotate(degrees = 360f * t * (if (i % 2 == 0) 1 else -1), pivot = androidx.compose.ui.geometry.Offset(x, y)) {
                drawRoundRect(
                    color = colors[c].copy(alpha = alpha),
                    topLeft = androidx.compose.ui.geometry.Offset(x - 5f, y - 3f),
                    size = androidx.compose.ui.geometry.Size(10f, 6f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(3f, 3f),
                )
            }
        }
    }
}
