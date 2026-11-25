package com.shamoil.hamarakhata.ui.components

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
