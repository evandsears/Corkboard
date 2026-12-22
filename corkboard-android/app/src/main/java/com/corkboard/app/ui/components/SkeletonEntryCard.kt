package com.corkboard.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

private val SKELETON_CARD_SHAPE = RoundedCornerShape(20.dp)
private val SKELETON_PILL_SHAPE = RoundedCornerShape(12.dp)
private val SKELETON_LINE_SHAPE = RoundedCornerShape(6.dp)
private val SKELETON_PHOTO_SHAPE = RoundedCornerShape(16.dp)

/**
 * Semi-transparent blank card with subtle breathing pulse used during dynamic loading state.
 * Drives pulse opacity exclusively in GPU Draw phase via graphicsLayer (zero recompositions per frame).
 */
@Composable
fun SkeletonEntryCard(
    hasPhoto: Boolean = false,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "SkeletonPulse")
    val pulseAlpha = infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(950, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "SkeletonAlpha"
    )

    val placeholderColor = MaterialTheme.colorScheme.surfaceVariant

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = SKELETON_CARD_SHAPE,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.50f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(
            1.dp,
            placeholderColor.copy(alpha = 0.30f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .graphicsLayer { alpha = pulseAlpha.value },
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 72.dp, height = 24.dp)
                        .clip(SKELETON_PILL_SHAPE)
                        .background(placeholderColor.copy(alpha = 0.50f))
                )
                Spacer(modifier = Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .size(width = 80.dp, height = 14.dp)
                        .clip(SKELETON_LINE_SHAPE)
                        .background(placeholderColor.copy(alpha = 0.33f))
                )
            }

            Column(
                modifier = Modifier.padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.92f)
                        .height(15.dp)
                        .clip(SKELETON_LINE_SHAPE)
                        .background(placeholderColor.copy(alpha = 0.42f))
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.72f)
                        .height(15.dp)
                        .clip(SKELETON_LINE_SHAPE)
                        .background(placeholderColor.copy(alpha = 0.42f))
                )
                if (!hasPhoto) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.40f)
                            .height(15.dp)
                            .clip(SKELETON_LINE_SHAPE)
                            .background(placeholderColor.copy(alpha = 0.42f))
                    )
                }
            }

            if (hasPhoto) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(SKELETON_PHOTO_SHAPE)
                        .background(placeholderColor.copy(alpha = 0.25f))
                )
            }
        }
    }
}
