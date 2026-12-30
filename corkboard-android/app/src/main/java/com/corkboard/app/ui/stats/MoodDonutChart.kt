package com.corkboard.app.ui.stats

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.corkboard.app.data.model.CustomMood
import com.corkboard.app.data.model.Mood
import com.corkboard.app.data.model.MoodInfo
import com.corkboard.app.util.CorkboardHaptics
import com.corkboard.app.util.rememberWindowAdaptiveInfo
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

@Immutable
data class MoodSlice(
    val mood: MoodInfo,
    val count: Int,
    val percentage: Float
)

@Immutable
private data class DonutArcGeometry(
    val capAngleDeg: Float,
    val gapBetweenCentersDeg: Float,
    val sweeps: List<Float>
)

private fun computeDonutGeometry(
    slices: List<MoodSlice>,
    strokePx: Float,
    radiusPx: Float
): DonutArcGeometry {
    if (slices.size <= 1 || radiusPx <= 0f) {
        return DonutArcGeometry(0f, 0f, listOf(360f))
    }
    val capAngleDeg = asin((strokePx / 2f / radiusPx).coerceIn(0f, 1f)) * (180f / PI.toFloat())
    val visualGapDeg = when {
        slices.size <= 3 -> 9f
        slices.size <= 5 -> 7.5f
        else -> 6.5f
    }
    val gapBetweenCentersDeg = 2f * capAngleDeg + visualGapDeg
    val totalGapDeg = slices.size * gapBetweenCentersDeg
    val availableSweepDeg = (360f - totalGapDeg).coerceAtLeast(60f)

    val minSweep = 4f
    var hasSmall = false
    var smallCount = 0
    var remainingPercentageSum = 0.0
    for (slice in slices) {
        if (slice.percentage * availableSweepDeg < minSweep) {
            hasSmall = true
            smallCount++
        } else {
            remainingPercentageSum += slice.percentage.toDouble()
        }
    }

    val safeRemainingSum = remainingPercentageSum.toFloat().coerceAtLeast(0.001f)
    val remainingDeg = availableSweepDeg - (smallCount * minSweep)

    val sweeps = slices.map { slice ->
        if (hasSmall) {
            if (slice.percentage * availableSweepDeg < minSweep) minSweep
            else (slice.percentage / safeRemainingSum) * remainingDeg
        } else {
            slice.percentage * availableSweepDeg
        }
    }

    return DonutArcGeometry(
        capAngleDeg = capAngleDeg,
        gapBetweenCentersDeg = gapBetweenCentersDeg,
        sweeps = sweeps
    )
}

@Composable
fun MoodDonutChart(
    moodCounts: ImmutableMap<String, Int>,
    customMoods: ImmutableList<CustomMood> = persistentListOf(),
    modifier: Modifier = Modifier,
    animateEntrance: Boolean = true
) {
    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current
    val adaptiveInfo = rememberWindowAdaptiveInfo()
    val isShort = adaptiveInfo.isShortScreen

    val totalCount = remember(moodCounts) { moodCounts.values.sum() }
    if (totalCount == 0) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(vertical = if (isShort) 24.dp else 40.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "No mood data yet for this period.",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
                Text(
                    text = "Add entries with moods to see your stats.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                )
            }
        }
        return
    }

    val allSlices = remember(moodCounts, customMoods, totalCount) {
        val resolvedCounts = LinkedHashMap<String, Pair<MoodInfo, Int>>()
        moodCounts.forEach { (moodKey, count) ->
            val mood = Mood.resolve(moodKey, customMoods)
            if (mood != null && count > 0) {
                val normalizedKey = mood.label.lowercase()
                val existing = resolvedCounts[normalizedKey]
                if (existing != null) {
                    resolvedCounts[normalizedKey] = existing.first to (existing.second + count)
                } else {
                    resolvedCounts[normalizedKey] = mood to count
                }
            }
        }
        resolvedCounts.values.map { (mood, count) ->
            MoodSlice(
                mood = mood,
                count = count,
                percentage = count.toFloat() / totalCount
            )
        }.sortedByDescending { it.count }
    }

    val (displaySlices, otherSubSlices) = remember(allSlices, totalCount) {
        if (allSlices.size > 6) {
            val top5 = allSlices.take(5)
            val rest = allSlices.drop(5)
            val otherTotal = rest.sumOf { it.count }
            val otherSlice = MoodSlice(
                mood = MoodInfo(
                    value = "other",
                    emoji = "🎨",
                    label = "Other (${rest.size})",
                    pillBgColor = Color(0xFFF1F5F9),
                    pillTextColor = Color(0xFF475569),
                    chartColor = Color(0xFF94A3B8),
                    isCustom = false
                ),
                count = otherTotal,
                percentage = otherTotal.toFloat() / totalCount
            )
            Pair(top5 + otherSlice, rest)
        } else {
            Pair(allSlices, emptyList())
        }
    }

    var selectedSliceKey by remember { mutableStateOf<String?>(null) }
    var isOtherExpanded by remember { mutableStateOf(false) }

    val selectedSlice = remember(selectedSliceKey, displaySlices) {
        displaySlices.firstOrNull { it.mood.value == selectedSliceKey }
    }

    val animationProgress = remember { Animatable(if (animateEntrance) 0f else 1f) }
    LaunchedEffect(moodCounts, animateEntrance) {
        if (!animateEntrance) {
            animationProgress.snapTo(1f)
            return@LaunchedEffect
        }
        animationProgress.snapTo(0f)
        animationProgress.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioLowBouncy,
                stiffness = Spring.StiffnessLow
            )
        )
        CorkboardHaptics.chartSettledSnap(context, view)
    }

    val donutOuterSize = if (isShort) 210.dp else 256.dp
    val donutCanvasSize = if (isShort) 190.dp else 236.dp
    val strokeWidthDp = if (isShort) 20.dp else 24.dp

    // Precompute arc geometry ONCE per dataset & size rather than on every animation frame
    val arcGeometry = remember(displaySlices, donutCanvasSize, strokeWidthDp, density) {
        with(density) {
            val strokePx = strokeWidthDp.toPx()
            val canvasPx = donutCanvasSize.toPx()
            val radiusPx = (canvasPx - strokePx) / 2f
            computeDonutGeometry(displaySlices, strokePx, radiusPx)
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (isShort) 16.dp else 24.dp)
    ) {
        Box(
            modifier = Modifier.size(donutOuterSize),
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .size(donutCanvasSize)
                    .pointerInput(displaySlices, arcGeometry) {
                        detectTapGestures { offset ->
                            val center = Offset(size.width / 2f, size.height / 2f)
                            val dx = offset.x - center.x
                            val dy = offset.y - center.y
                            val dist = sqrt(dx * dx + dy * dy)

                            val strokePx = strokeWidthDp.toPx()
                            val minDim = min(size.width, size.height).toFloat()
                            val radiusPx = (minDim - strokePx) / 2f
                            val innerR = radiusPx - strokePx
                            val outerR = radiusPx + strokePx

                            if (dist in innerR..outerR && displaySlices.size > 1) {
                                var angle = (atan2(dy, dx) * (180f / PI.toFloat())) + 90f
                                if (angle < 0f) angle += 360f

                                var curr = 0f
                                var hitKey: String? = null
                                for (i in displaySlices.indices) {
                                    val sweep = arcGeometry.sweeps[i]
                                    val startCap = curr
                                    val endCap = curr + sweep + 2f * arcGeometry.capAngleDeg
                                    if (angle in startCap..endCap) {
                                        hitKey = displaySlices[i].mood.value
                                        break
                                    }
                                    curr += sweep + arcGeometry.gapBetweenCentersDeg
                                }

                                if (selectedSliceKey != hitKey) {
                                    CorkboardHaptics.sliceTick(context, view)
                                }
                                selectedSliceKey = if (selectedSliceKey == hitKey) null else hitKey
                            } else if (dist < innerR) {
                                if (selectedSliceKey != null) {
                                    CorkboardHaptics.sliceTick(context, view)
                                    selectedSliceKey = null
                                }
                            }
                        }
                    }
            ) {
                // Defer state read of animationProgress.value strictly to the Draw phase (zero recompositions!)
                val progress = animationProgress.value
                val strokeWidth = strokeWidthDp.toPx()
                val radius = (size.minDimension - strokeWidth) / 2f
                val topLeft = Offset(
                    (size.width - radius * 2f) / 2f,
                    (size.height - radius * 2f) / 2f
                )
                val arcSize = Size(radius * 2f, radius * 2f)

                if (displaySlices.size == 1) {
                    val single = displaySlices[0]
                    drawArc(
                        color = single.mood.chartColor,
                        startAngle = -90f,
                        sweepAngle = 360f * progress,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth)
                    )
                } else {
                    var currentAngle = -90f
                    val hasSelection = selectedSliceKey != null
                    for (i in displaySlices.indices) {
                        val slice = displaySlices[i]
                        val isSelected = selectedSliceKey == slice.mood.value
                        val alpha = if (hasSelection) {
                            if (isSelected) 1f else 0.35f
                        } else {
                            1f
                        }
                        val width = if (isSelected) strokeWidth * 1.16f else strokeWidth
                        val sweep = arcGeometry.sweeps[i] * progress

                        if (sweep > 0.1f) {
                            drawArc(
                                color = slice.mood.chartColor.copy(alpha = alpha),
                                startAngle = currentAngle + arcGeometry.capAngleDeg,
                                sweepAngle = sweep,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(
                                    width = width,
                                    cap = StrokeCap.Round
                                )
                            )
                        }

                        currentAngle += arcGeometry.sweeps[i] + arcGeometry.gapBetweenCentersDeg
                    }
                }
            }

            // Center Content
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .widthIn(max = if (isShort) 130.dp else 165.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        selectedSliceKey = null
                    }
                    .padding(horizontal = 4.dp)
            ) {
                if (selectedSlice != null) {
                    Text(
                        text = "${selectedSlice.mood.emoji} ${selectedSlice.mood.label}",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = selectedSlice.mood.chartColor,
                        maxLines = 1
                    )
                    Text(
                        text = "${selectedSlice.count}",
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontSize = if (isShort) 28.sp else 36.sp,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = selectedSlice.mood.chartColor.copy(alpha = 0.18f),
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        Text(
                            text = "${(selectedSlice.percentage * 100).roundToInt()}% • tap reset",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = selectedSlice.mood.chartColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                } else {
                    Text(
                        text = "TOTAL MOODS",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                    )
                    AnimatedTotalCount(
                        totalCount = totalCount,
                        progressProvider = { animationProgress.value },
                        isShort = isShort
                    )
                    Text(
                        text = if (totalCount == 1) "entry logged" else "entries logged",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    )
                }
            }
        }

        // Bubbly Mood Breakdown List
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            displaySlices.forEach { slice ->
                val isSelected = selectedSliceKey == slice.mood.value
                val isOther = slice.mood.value == "other"

                val animatedBg by animateColorAsState(
                    targetValue = if (isSelected) {
                        slice.mood.chartColor.copy(alpha = 0.14f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                    },
                    label = "sliceBg"
                )

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = animatedBg,
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) slice.mood.chartColor else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            CorkboardHaptics.sliceTick(context, view)
                            if (isOther && otherSubSlices.isNotEmpty()) {
                                isOtherExpanded = !isOtherExpanded
                            }
                            selectedSliceKey = if (selectedSliceKey == slice.mood.value) null else slice.mood.value
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(slice.mood.chartColor.copy(alpha = 0.22f))
                                    .border(1.dp, slice.mood.chartColor.copy(alpha = 0.5f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = slice.mood.emoji,
                                    fontSize = 16.sp
                                )
                            }

                            Column {
                                Text(
                                    text = slice.mood.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (isOther && otherSubSlices.isNotEmpty()) {
                                        if (isOtherExpanded) "Tap to collapse breakdown" else "Tap to view ${otherSubSlices.size} moods"
                                    } else {
                                        "${slice.count} ${if (slice.count == 1) "entry" else "entries"}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "${slice.count}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = slice.mood.chartColor.copy(alpha = 0.18f)
                            ) {
                                Text(
                                    text = "${(slice.percentage * 100).roundToInt()}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = slice.mood.chartColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }

                if (isOther && otherSubSlices.isNotEmpty()) {
                    AnimatedVisibility(
                        visible = isOtherExpanded,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 20.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            otherSubSlices.forEach { subSlice ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f))
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(text = subSlice.mood.emoji, fontSize = 14.sp)
                                        Text(
                                            text = subSlice.mood.label,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "${subSlice.count}",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "(${(subSlice.percentage * 100).roundToInt()}%)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Isolates the animated count text read so animating the counter only recomposes this single Text node.
 */
@Composable
private fun AnimatedTotalCount(
    totalCount: Int,
    progressProvider: () -> Float,
    isShort: Boolean
) {
    val displayed by remember(totalCount, progressProvider) {
        derivedStateOf { (totalCount * progressProvider()).toInt().coerceIn(1, totalCount) }
    }
    Text(
        text = displayed.toString(),
        style = MaterialTheme.typography.headlineLarge.copy(
            fontSize = if (isShort) 30.sp else 38.sp,
            fontWeight = FontWeight.ExtraBold
        ),
        color = MaterialTheme.colorScheme.onSurface
    )
}
