package com.corkboard.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * Wraps content and animates it in with a delightful swoop from the bottom-right corner
 * featuring an organic, subtle paper tilt and spring landing.
 */
@Composable
fun SwoopInContainer(
    index: Int,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    if (!enabled) {
        Box(modifier = modifier) {
            content()
        }
        return
    }

    val progress = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        val delayMs = if (index < 6) index * 60 else 0
        if (delayMs > 0) {
            delay(delayMs.toLong())
        }
        progress.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioLowBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        )
    }

    Box(
        modifier = modifier.graphicsLayer {
            val p = progress.value
            // Swoop in smoothly from bottom-right with subtle natural tilt
            translationX = (1f - p) * 140.dp.toPx()
            translationY = (1f - p) * 180.dp.toPx()
            rotationZ = (1f - p) * 4.5f
            alpha = p.coerceIn(0f, 1f)
        }
    ) {
        content()
    }
}
