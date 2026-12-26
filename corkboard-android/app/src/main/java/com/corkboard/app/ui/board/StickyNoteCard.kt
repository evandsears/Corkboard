package com.corkboard.app.ui.board

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.corkboard.app.data.model.CustomMood
import com.corkboard.app.data.model.Mood
import com.corkboard.app.util.ImageUtils
import com.google.firebase.Timestamp
import kotlinx.collections.immutable.ImmutableList
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.min

private val NOTE_SHAPE = RoundedCornerShape(18.dp)
private val PHOTO_SHAPE = RoundedCornerShape(12.dp)
private val PILL_SHAPE = RoundedCornerShape(50)
private val HEART_COLOR = Color(0xFFEF4444)
private val GATHER_EASING = CubicBezierEasing(0.32f, 0.94f, 0.24f, 1f)
private val SHORT_DATE_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())

@Composable
fun StickyNoteCard(
    slot: BoardCellSlot,
    index: Int,
    customMoods: ImmutableList<CustomMood>,
    isDark: Boolean,
    shufflePhase: ShuffleAnimPhase,
    centerWorldXDp: Float,
    centerWorldYDp: Float,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current

    val entry = slot.entry
    val moodInfo = remember(entry.mood, customMoods) {
        if (!entry.mood.isNullOrBlank()) Mood.resolve(entry.mood, customMoods) else null
    }
    val palette = remember(moodInfo, isDark) {
        getStickyNotePalette(moodInfo, isDark)
    }
    val contentText = remember(entry.content) { entry.content?.trim().orEmpty() }
    val isFav = entry.favorite == true
    val hasPhoto = !entry.image.isNullOrBlank()

    // Compute 3-phase M3 Expressive shuffle targets
    val dxDp = centerWorldXDp - slot.w / 2f - slot.x
    val dyDp = centerWorldYDp - slot.h / 2f - slot.y
    val fanAngle = ((index % 7) - 3) * 3.2f
    val gatherDelay = (index % 5) * 12
    val burstDist = hypot(slot.x + slot.w / 2f - centerWorldXDp, slot.y + slot.h / 2f - centerWorldYDp)
    val burstStagger = min(75, (burstDist * 0.09f).toInt())

    val targetOffsetX = when (shufflePhase) {
        ShuffleAnimPhase.GATHER, ShuffleAnimPhase.BURST_PREP -> dxDp
        ShuffleAnimPhase.IDLE, ShuffleAnimPhase.BURST -> 0f
    }
    val targetOffsetY = when (shufflePhase) {
        ShuffleAnimPhase.GATHER, ShuffleAnimPhase.BURST_PREP -> dyDp
        ShuffleAnimPhase.IDLE, ShuffleAnimPhase.BURST -> 0f
    }
    val targetRot = when (shufflePhase) {
        ShuffleAnimPhase.GATHER, ShuffleAnimPhase.BURST_PREP -> fanAngle
        ShuffleAnimPhase.IDLE, ShuffleAnimPhase.BURST -> slot.rot
    }
    val targetScale = when (shufflePhase) {
        ShuffleAnimPhase.GATHER -> 0.84f
        ShuffleAnimPhase.BURST_PREP -> 0.82f
        ShuffleAnimPhase.IDLE, ShuffleAnimPhase.BURST -> 1f
    }
    val targetAlpha = if (shufflePhase == ShuffleAnimPhase.BURST_PREP) 0.92f else 1f

    val animSpec = when (shufflePhase) {
        ShuffleAnimPhase.GATHER -> tween<Float>(durationMillis = 300, delayMillis = gatherDelay, easing = GATHER_EASING)
        ShuffleAnimPhase.BURST_PREP -> snap()
        ShuffleAnimPhase.BURST -> spring(
            dampingRatio = 0.62f,
            stiffness = Spring.StiffnessLow
        )
        ShuffleAnimPhase.IDLE -> tween(durationMillis = 220)
    }

    val animX by animateFloatAsState(targetValue = targetOffsetX, animationSpec = animSpec, label = "noteX")
    val animY by animateFloatAsState(targetValue = targetOffsetY, animationSpec = animSpec, label = "noteY")
    val animRot by animateFloatAsState(targetValue = targetRot, animationSpec = animSpec, label = "noteRot")
    val animScale by animateFloatAsState(targetValue = targetScale, animationSpec = animSpec, label = "noteScale")
    val animAlpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = if (shufflePhase == ShuffleAnimPhase.BURST_PREP) snap() else tween(220, delayMillis = if (shufflePhase == ShuffleAnimPhase.BURST) burstStagger else 0),
        label = "noteAlpha"
    )

    val lineCount = remember(contentText) {
        if (contentText.isEmpty()) 0 else contentText.count { it == '\n' } + 1
    }
    val (fontSize, lineHeight, fontWeight) = remember(contentText, hasPhoto, lineCount) {
        val len = contentText.length
        when {
            hasPhoto && len <= 32 && lineCount <= 1 -> Triple(14.sp, 18.sp, FontWeight.Medium)
            hasPhoto -> Triple(12.5.sp, 16.5.sp, FontWeight.Normal)
            len <= 32 && lineCount <= 2 -> Triple(19.sp, 23.sp, FontWeight.Medium)
            len <= 70 && lineCount <= 3 -> Triple(15.5.sp, 20.sp, FontWeight.Normal)
            else -> Triple(12.5.sp, 16.5.sp, FontWeight.Normal)
        }
    }

    val cardZIndex = if (shufflePhase == ShuffleAnimPhase.GATHER || shufflePhase == ShuffleAnimPhase.BURST_PREP) {
        50f + index
    } else {
        1f
    }

    Box(
        modifier = modifier
            .offset(x = slot.x.dp, y = slot.y.dp)
            .width(slot.w.dp)
            .zIndex(cardZIndex)
            .graphicsLayer {
                translationX = with(density) { animX.dp.toPx() }
                translationY = with(density) { animY.dp.toPx() }
                rotationZ = animRot
                scaleX = animScale
                scaleY = animScale
                alpha = animAlpha
            }
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = NOTE_SHAPE,
            color = palette.bg,
            border = BorderStroke(1.dp, palette.border),
            shadowElevation = if (isDark) 6.dp else 4.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Optional mood pill
                if (moodInfo != null) {
                    Box(
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .clip(PILL_SHAPE)
                            .background(palette.pillBg)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = moodInfo.emoji,
                                fontSize = 11.sp
                            )
                            Text(
                                text = moodInfo.label,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Optional photo attachment
                if (hasPhoto) {
                    val imageRequest = remember(entry.image) {
                        ImageUtils.buildImageRequest(context, entry.image)
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(104.dp)
                            .clip(PHOTO_SHAPE)
                            .background(Color.Black.copy(alpha = 0.05f))
                            .border(0.75.dp, Color.Black.copy(alpha = 0.10f), PHOTO_SHAPE)
                    ) {
                        AsyncImage(
                            model = imageRequest,
                            contentDescription = "Memory photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                // Note text
                if (contentText.isNotEmpty()) {
                    Text(
                        text = contentText,
                        color = palette.text,
                        fontSize = fontSize,
                        lineHeight = lineHeight,
                        fontWeight = fontWeight,
                        maxLines = if (hasPhoto) 3 else 4,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(
                            top = if (moodInfo == null && !hasPhoto) 4.dp else 0.dp
                        )
                    )
                }

                // Footer: relative timestamp + optional favorite heart
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = remember(entry.createdAt) { formatBoardRelativeTime(entry.createdAt) },
                        color = palette.text.copy(alpha = 0.60f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                    if (isFav) {
                        Icon(
                            imageVector = Icons.Filled.Favorite,
                            contentDescription = "Favorited",
                            tint = HEART_COLOR,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
        }

        // Translucent jagged-edge washi tape strip at top center
        WashiTapeStrip(
            color = palette.tape,
            rotationDeg = slot.tapeRot,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = (-10).dp)
        )
    }
}

@Composable
private fun WashiTapeStrip(
    color: Color,
    rotationDeg: Float,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .width(58.dp)
            .height(18.dp)
            .graphicsLayer { rotationZ = rotationDeg }
    ) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(0f, h * 0.08f)
            lineTo(w * 0.04f, 0f)
            lineTo(w * 0.96f, 0f)
            lineTo(w, h * 0.10f)
            lineTo(w * 0.98f, h * 0.35f)
            lineTo(w, h * 0.65f)
            lineTo(w * 0.97f, h * 0.94f)
            lineTo(w * 0.94f, h)
            lineTo(w * 0.05f, h)
            lineTo(w * 0.01f, h * 0.88f)
            lineTo(w * 0.03f, h * 0.55f)
            lineTo(0f, h * 0.25f)
            close()
        }
        drawPath(path = path, color = color)
    }
}

internal fun formatBoardRelativeTime(timestamp: Timestamp?): String {
    if (timestamp == null) return "Just now"
    val nowMs = System.currentTimeMillis()
    val thenMs = timestamp.toDate().time
    val diffSec = ((nowMs - thenMs) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 60L -> "Just now"
        diffSec < 3600L -> "${diffSec / 60L}m ago"
        diffSec < 86400L -> "${diffSec / 3600L}h ago"
        diffSec < 7 * 86400L -> "${diffSec / 86400L}d ago"
        else -> {
            val localDate = timestamp.toDate().toInstant().atZone(ZoneId.systemDefault()).toLocalDate()
            localDate.format(SHORT_DATE_FORMATTER)
        }
    }
}
