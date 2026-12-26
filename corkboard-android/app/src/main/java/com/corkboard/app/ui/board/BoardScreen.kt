package com.corkboard.app.ui.board

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.corkboard.app.data.model.CustomMood
import com.corkboard.app.data.model.Entry
import com.corkboard.app.util.CorkboardHaptics
import com.corkboard.app.util.rememberWindowAdaptiveInfo
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random

private const val MIN_SCALE = 0.45f
private const val MAX_SCALE = 1.50f
private const val DEFAULT_SCALE = 0.94f

@Composable
fun BoardScreen(
    entries: ImmutableList<Entry>,
    isLoading: Boolean,
    onEntryClick: (Entry) -> Unit,
    modifier: Modifier = Modifier,
    customMoods: ImmutableList<CustomMood> = persistentListOf(),
    contentPadding: PaddingValues = PaddingValues(0.dp)
) {
    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val adaptiveInfo = rememberWindowAdaptiveInfo()
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    val boardBgColor = if (isDark) Color(0xFF1A130F) else Color(0xFFEFE4D8)

    if (isLoading && entries.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(boardBgColor),
            contentAlignment = Alignment.Center
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf(-3f, 0f, 3f).forEach { deg ->
                    Surface(
                        modifier = Modifier
                            .size(width = 112.dp, height = 104.dp)
                            .graphicsLayer { rotationZ = deg },
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.5f),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        )
                    ) {}
                }
            }
        }
        return
    }

    if (entries.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(boardBgColor),
            contentAlignment = Alignment.Center
        ) {
            CorkboardGrainCanvas(
                camXDp = 0f,
                camYDp = 0f,
                scale = DEFAULT_SCALE,
                isDark = isDark,
                modifier = Modifier.fillMaxSize()
            )
            Column(
                modifier = Modifier.padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(text = "📌", fontSize = 42.sp)
                Text(
                    text = "Your corkboard is empty",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Write your first micro-journal entry to pin it to your infinite board.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
        return
    }

    var camXDp by remember { mutableFloatStateOf(0f) }
    var camYDp by remember { mutableFloatStateOf(0f) }
    var scale by remember { mutableFloatStateOf(DEFAULT_SCALE) }
    var hasCentered by remember { mutableStateOf(false) }

    var shuffleSeed by remember { mutableIntStateOf(Random.nextInt(1_000_000)) }
    var shufflePhase by remember { mutableStateOf(ShuffleAnimPhase.IDLE) }
    var shuffleSpinTarget by remember { mutableFloatStateOf(0f) }
    var shuffleCenterWorldX by remember { mutableFloatStateOf(0f) }
    var shuffleCenterWorldY by remember { mutableFloatStateOf(0f) }

    val shuffleSpinDeg by animateFloatAsState(
        targetValue = shuffleSpinTarget,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessLow),
        label = "shuffleSpin"
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(boardBgColor)
            .clipToBounds()
    ) {
        val viewportWDp = maxWidth.value
        val viewportHDp = maxHeight.value

        LaunchedEffect(viewportWDp, viewportHDp) {
            if (!hasCentered && viewportWDp > 0f && viewportHDp > 0f) {
                hasCentered = true
                camXDp = viewportWDp / 2f
                camYDp = viewportHDp / 2f
            }
        }

        val visibleSlots = remember(entries, camXDp, camYDp, scale, viewportWDp, viewportHDp, shuffleSeed) {
            getVisibleBoardSlots(
                entries = entries,
                camXDp = camXDp,
                camYDp = camYDp,
                scale = scale,
                viewportWDp = viewportWDp,
                viewportHDp = viewportHDp,
                shuffleSeed = shuffleSeed
            )
        }

        val visibleDecorations = remember(visibleSlots, shuffleSeed) {
            getVisibleBoardDecorations(visibleSlots, shuffleSeed)
        }

        val latestSlots by rememberUpdatedState(visibleSlots)
        val latestShufflePhase by rememberUpdatedState(shufflePhase)
        val latestOnEntryClick by rememberUpdatedState(onEntryClick)

        // World-locked corkboard grain
        CorkboardGrainCanvas(
            camXDp = camXDp,
            camYDp = camYDp,
            scale = scale,
            isDark = isDark,
            modifier = Modifier.fillMaxSize()
        )

        // Interactive infinite pan + pinch-to-zoom + tap-to-open gesture layer
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(density) {
                    val tapSlopPx = with(density) { 8.dp.toPx() }
                    awaitEachGesture {
                        val firstDown = awaitFirstDown(requireUnconsumed = false)
                        val downPos = firstDown.position
                        var moved = false
                        var hadMultiTouch = false

                        do {
                            val event = awaitPointerEvent()
                            val pressedChanges = event.changes.filter { it.pressed }
                            if (pressedChanges.size > 1) {
                                hadMultiTouch = true
                            }

                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            val centroid = event.calculateCentroid(useCurrent = true)

                            if (zoomChange != 1f || panChange != Offset.Zero) {
                                val distFromDown = if (pressedChanges.size == 1) {
                                    hypot(
                                        pressedChanges[0].position.x - downPos.x,
                                        pressedChanges[0].position.y - downPos.y
                                    )
                                } else {
                                    tapSlopPx + 1f
                                }

                                if (hadMultiTouch || distFromDown > tapSlopPx) {
                                    moved = true
                                }

                                if (moved) {
                                    val oldScale = scale
                                    val nextScale = (oldScale * zoomChange).coerceIn(MIN_SCALE, MAX_SCALE)
                                    val ratio = nextScale / oldScale
                                    val centroidXDp = centroid.x / density.density
                                    val centroidYDp = centroid.y / density.density
                                    val panXDp = panChange.x / density.density
                                    val panYDp = panChange.y / density.density

                                    camXDp = centroidXDp - (centroidXDp - camXDp) * ratio + panXDp
                                    camYDp = centroidYDp - (centroidYDp - camYDp) * ratio + panYDp
                                    scale = nextScale

                                    event.changes.forEach { change ->
                                        if (change.positionChanged()) {
                                            change.consume()
                                        }
                                    }
                                }
                            }
                        } while (event.changes.any { it.pressed })

                        // Tap detection: open tapped sticky note if no drag/pinch occurred
                        if (!moved && !hadMultiTouch && latestShufflePhase == ShuffleAnimPhase.IDLE) {
                            val tapXDp = downPos.x / density.density
                            val tapYDp = downPos.y / density.density
                            val worldX = (tapXDp - camXDp) / scale
                            val worldY = (tapYDp - camYDp) / scale

                            val hitSlot = latestSlots.asReversed().firstOrNull { slot ->
                                worldX >= slot.x &&
                                    worldX <= slot.x + slot.w &&
                                    worldY >= slot.y &&
                                    worldY <= slot.y + slot.h
                            }
                            if (hitSlot != null) {
                                CorkboardHaptics.fabClick(context, view)
                                latestOnEntryClick(hitSlot.entry)
                            }
                        }
                    }
                }
        ) {
            // Transformed infinite world layer
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(0f, 0f)
                        translationX = with(density) { camXDp.dp.toPx() }
                        translationY = with(density) { camYDp.dp.toPx() }
                        scaleX = scale
                        scaleY = scale
                    }
            ) {
                visibleDecorations.forEach { dec ->
                    key(dec.key) {
                        BoardDecorationItem(
                            slot = dec,
                            isDark = isDark,
                            shufflePhase = shufflePhase
                        )
                    }
                }

                visibleSlots.forEachIndexed { index, slot ->
                    key(slot.key) {
                        StickyNoteCard(
                            slot = slot,
                            index = index,
                            customMoods = customMoods,
                            isDark = isDark,
                            shufflePhase = shufflePhase,
                            centerWorldXDp = shuffleCenterWorldX,
                            centerWorldYDp = shuffleCenterWorldY
                        )
                    }
                }
            }
        }

        // Floating Shuffle Button (stacked cleanly above '+' Compose FAB on mobile, bottom-right on tablet)
        val shuffleBottomPadding = if (adaptiveInfo.isTablet) {
            24.dp
        } else {
            contentPadding.calculateBottomPadding() + (if (adaptiveInfo.isShortScreen) 64.dp else 76.dp)
        }
        val shuffleEndPadding = if (adaptiveInfo.isTablet) 24.dp else 22.dp

        Surface(
            onClick = {
                if (shufflePhase != ShuffleAnimPhase.IDLE) return@Surface
                CorkboardHaptics.tabTick(context, view)
                shuffleSpinTarget += 360f
                shuffleCenterWorldX = (viewportWDp / 2f - camXDp) / scale
                shuffleCenterWorldY = (viewportHDp / 2f - camYDp) / scale
                shufflePhase = ShuffleAnimPhase.GATHER

                coroutineScope.launch {
                    delay(350)
                    shuffleSeed = Random.nextInt(1_000_000)
                    shufflePhase = ShuffleAnimPhase.BURST_PREP
                    delay(36)
                    shufflePhase = ShuffleAnimPhase.BURST
                    delay(620)
                    shufflePhase = ShuffleAnimPhase.IDLE
                }
            },
            shape = RoundedCornerShape(16.dp),
            color = if (isDark) Color(0xD1241B16) else Color(0xDBFFF8F5),
            border = BorderStroke(
                1.dp,
                if (isDark) Color(0x2EFFB59A) else Color(0x299C4114)
            ),
            shadowElevation = 3.dp,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(bottom = shuffleBottomPadding, end = shuffleEndPadding)
                .size(46.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Outlined.Shuffle,
                    contentDescription = "Shuffle Board",
                    tint = if (isDark) Color(0xFFFFB59A) else Color(0xFF9C4114),
                    modifier = Modifier
                        .size(20.dp)
                        .graphicsLayer { rotationZ = shuffleSpinDeg }
                )
            }
        }
    }
}

@Composable
private fun CorkboardGrainCanvas(
    camXDp: Float,
    camYDp: Float,
    scale: Float,
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    val dotColor1 = if (isDark) Color(0x12FFB59A) else Color(0x1A9C4114)
    val dotColor2 = if (isDark) Color(0x0AE6BEAE) else Color(0x1076574A)

    Canvas(modifier = modifier) {
        val spacing1 = (22f * scale).dp.toPx().coerceAtLeast(8f)
        val spacing2 = (34f * scale).dp.toPx().coerceAtLeast(12f)
        val camXPx = camXDp.dp.toPx()
        val camYPx = camYDp.dp.toPx()
        val dotRadius = (1.1f * scale).dp.toPx().coerceIn(0.8f, 2.2f)

        val startX1 = ((camXPx % spacing1) + spacing1) % spacing1
        val startY1 = ((camYPx % spacing1) + spacing1) % spacing1

        var y = startY1
        while (y <= size.height) {
            var x = startX1
            while (x <= size.width) {
                drawCircle(color = dotColor1, radius = dotRadius, center = Offset(x, y))
                x += spacing1
            }
            y += spacing1
        }

        val offset2 = (11f * scale).dp.toPx()
        val startX2 = (((camXPx + offset2) % spacing2) + spacing2) % spacing2
        val startY2 = (((camYPx + offset2) % spacing2) + spacing2) % spacing2

        var y2 = startY2
        while (y2 <= size.height) {
            var x2 = startX2
            while (x2 <= size.width) {
                drawCircle(color = dotColor2, radius = dotRadius * 0.9f, center = Offset(x2, y2))
                x2 += spacing2
            }
            y2 += spacing2
        }
    }
}
