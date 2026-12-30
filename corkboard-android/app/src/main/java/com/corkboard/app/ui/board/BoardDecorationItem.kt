package com.corkboard.app.ui.board

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.util.LruCache
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Curated expressive & journaling Android Noto Color Emoji stickers.
 * Includes Unicode 16/17 favorites with graceful glyph-check fallbacks for older Android versions.
 */
private val EMOJI_STICKERS: List<Pair<String, String>> = listOf(
    "\uD83E\uDEE9" to "🥱", // Face with bags under eyes -> fallback
    "\uD83E\uDEDF" to "🎨", // Paint splatter -> fallback
    "\uD83E\uDEEA" to "😵‍💫", // Distorted face -> fallback
    "\uD83E\uDEEF" to "💨", // Fight cloud -> fallback
    "\uD83E\uDE8E" to "🎁", // Treasure chest -> fallback
    "🫠" to "🫠",
    "🥹" to "🥹",
    "🫧" to "🫧",
    "🪩" to "🪩",
    "🎀" to "🎀",
    "✨" to "✨",
    "🍀" to "🍀",
    "☕" to "☕",
    "🌸" to "🌸",
    "🦋" to "🦋"
)

private val LIGHT_DECOR_PALETTE = listOf(
    Color(0xFF9C4114), // primary terracotta
    Color(0xFFD96B38), // warm coral-terracotta
    Color(0xFF76574A), // secondary warm brown
    Color(0xFF7E7538), // tertiary olive gold
    Color(0xFFC48B3B)  // warm ochre
)

private val DARK_DECOR_PALETTE = listOf(
    Color(0xFFFFB59A), // primary peach
    Color(0xFFE58E6B), // soft terracotta
    Color(0xFFE6BEAE), // secondary sand
    Color(0xFFD2C895), // tertiary soft gold
    Color(0xFFF0A88C)  // warm apricot
)

private val glyphPaint = Paint()
private data class DieCutStickerResult(
    val bitmap: ImageBitmap,
    val padPx: Int
)

private val emojiStickerCache = LruCache<String, DieCutStickerResult>(64)

private fun resolveSupportedEmoji(index: Int): String {
    val (preferred, fallback) = EMOJI_STICKERS[index % EMOJI_STICKERS.size]
    return if (glyphPaint.hasGlyph(preferred)) preferred else fallback
}

/**
 * Renders a native color emoji with a form-fitting die-cut white vinyl outline
 * and soft cast shadow into a cached [DieCutStickerResult].
 * Returns [padPx] so the caller can size the Image by `sizeDp + padDp * 2`
 * and keep the emoji itself at true 1:1 scale instead of shrinking it inside the box.
 */
private fun getOrCreateDieCutEmojiSticker(
    emoji: String,
    sizePx: Int,
    density: Float,
    isDark: Boolean
): DieCutStickerResult {
    val bucketSizePx = ((sizePx + 7) / 8) * 8
    val cacheKey = "$emoji|$bucketSizePx|$isDark"
    emojiStickerCache.get(cacheKey)?.let { return it }

    val strokePx = (3.0f * density).coerceAtLeast(3f)
    val shadowBlurPx = (2.8f * density).coerceAtLeast(2f)
    val shadowOffsetYPx = (2.4f * density).coerceAtLeast(2f)
    val pad = ceil(strokePx + shadowBlurPx + shadowOffsetYPx + 2f).toInt()
    val totalSize = (bucketSizePx + pad * 2).coerceAtLeast(32)

    // 1. Render raw native color emoji centered at true bucketSizePx scale
    val rawBitmap = Bitmap.createBitmap(totalSize, totalSize, Bitmap.Config.ARGB_8888)
    val rawCanvas = AndroidCanvas(rawBitmap)
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = bucketSizePx * 0.86f
        textAlign = Paint.Align.CENTER
    }
    val fm = textPaint.fontMetrics
    val baselineY = totalSize / 2f - (fm.ascent + fm.descent) / 2f
    rawCanvas.drawText(emoji, totalSize / 2f, baselineY, textPaint)

    // 2. Dilate emoji alpha into a form-fitting die-cut white vinyl silhouette
    val stickerWhite = if (isDark) Color(0xFFF5ECE6).toArgb() else Color(0xFFFFFDFB).toArgb()
    val outlineBitmap = Bitmap.createBitmap(totalSize, totalSize, Bitmap.Config.ARGB_8888)
    val outlineCanvas = AndroidCanvas(outlineBitmap)
    val whiteMaskPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = PorterDuffColorFilter(stickerWhite, PorterDuff.Mode.SRC_IN)
    }

    val ringSteps = 16
    val radii = floatArrayOf(strokePx * 0.55f, strokePx)
    for (r in radii) {
        for (i in 0 until ringSteps) {
            val angle = (2.0 * PI * i) / ringSteps
            val dx = (cos(angle) * r).toFloat()
            val dy = (sin(angle) * r).toFloat()
            outlineCanvas.drawBitmap(rawBitmap, dx, dy, whiteMaskPaint)
        }
    }
    outlineCanvas.drawBitmap(rawBitmap, 0f, 0f, whiteMaskPaint)

    // 3. Composite soft cast shadow + white die-cut outline + crisp emoji foreground
    val finalBitmap = Bitmap.createBitmap(totalSize, totalSize, Bitmap.Config.ARGB_8888)
    val finalCanvas = AndroidCanvas(finalBitmap)

    val shadowColor = if (isDark) {
        Color.Black.copy(alpha = 0.45f).toArgb()
    } else {
        Color(0xFF44260E).copy(alpha = 0.22f).toArgb()
    }
    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = PorterDuffColorFilter(shadowColor, PorterDuff.Mode.SRC_IN)
        maskFilter = BlurMaskFilter(shadowBlurPx, BlurMaskFilter.Blur.NORMAL)
    }
    finalCanvas.drawBitmap(outlineBitmap, 0f, shadowOffsetYPx, shadowPaint)
    finalCanvas.drawBitmap(outlineBitmap, 0f, 0f, null)
    finalCanvas.drawBitmap(rawBitmap, 0f, 0f, null)

    rawBitmap.recycle()
    outlineBitmap.recycle()

    val result = DieCutStickerResult(
        bitmap = finalBitmap.asImageBitmap(),
        padPx = pad
    )
    emojiStickerCache.put(cacheKey, result)
    return result
}

@Composable
fun BoardDecorationItem(
    slot: BoardDecorationSlot,
    isDark: Boolean,
    shufflePhase: ShuffleAnimPhase,
    modifier: Modifier = Modifier
) {
    val isHidden = shufflePhase == ShuffleAnimPhase.GATHER || shufflePhase == ShuffleAnimPhase.BURST_PREP
    val animScale by animateFloatAsState(
        targetValue = if (isHidden) 0.55f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
        label = "decScale"
    )
    val animAlpha by animateFloatAsState(
        targetValue = if (isHidden) 0f else 1f,
        animationSpec = tween(durationMillis = 220),
        label = "decAlpha"
    )

    val palette = if (isDark) DARK_DECOR_PALETTE else LIGHT_DECOR_PALETTE
    val color = palette[slot.colorIndex % palette.size]

    Box(
        modifier = modifier
            .offset(x = slot.x.dp, y = slot.y.dp)
            .size(width = slot.w.dp, height = slot.h.dp)
            .graphicsLayer {
                rotationZ = slot.rot
                scaleX = animScale
                scaleY = animScale
                alpha = animAlpha
            },
        contentAlignment = Alignment.Center
    ) {
        when (slot.kind) {
            BoardDecorationKind.EMOJI -> {
                val emoji = remember(slot.variantIndex) { resolveSupportedEmoji(slot.variantIndex) }
                EmojiStickerArt(
                    emoji = emoji,
                    sizeDp = slot.w,
                    isDark = isDark
                )
            }
            BoardDecorationKind.SQUIGGLE -> {
                SquiggleArt(
                    variantIndex = slot.variantIndex,
                    color = color,
                    isDark = isDark
                )
            }
            BoardDecorationKind.PUSHPIN -> {
                PushpinArt(
                    color = color,
                    isDark = isDark
                )
            }
        }
    }
}

@Composable
private fun EmojiStickerArt(
    emoji: String,
    sizeDp: Float,
    isDark: Boolean
) {
    val density = LocalDensity.current
    val sizePx = with(density) { sizeDp.dp.toPx().roundToInt() }
    val sticker = remember(emoji, sizePx, density.density, isDark) {
        getOrCreateDieCutEmojiSticker(
            emoji = emoji,
            sizePx = sizePx,
            density = density.density,
            isDark = isDark
        )
    }
    val padDp = with(density) { sticker.padPx.toDp() }

    Image(
        bitmap = sticker.bitmap,
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = Modifier.requiredSize(sizeDp.dp + padDp * 2)
    )
}

@Composable
private fun SquiggleArt(
    variantIndex: Int,
    color: Color,
    isDark: Boolean
) {
    val stickerBorder = if (isDark) Color(0xFFF5ECE6) else Color(0xFFFFFDFB)
    val shadowColor = if (isDark) Color.Black.copy(alpha = 0.40f) else Color(0xFF44260E).copy(alpha = 0.18f)
    val variant = variantIndex % 5

    Canvas(modifier = Modifier.fillMaxSize()) {
        val sx = size.width / 60f
        val sy = size.height / 36f

        val path = Path().apply {
            when (variant) {
                0 -> {
                    // Gentle hand-drawn wave
                    moveTo(6f * sx, 20f * sy)
                    cubicTo(13f * sx, 8f * sy, 21f * sx, 30f * sy, 30f * sx, 18f * sy)
                    cubicTo(39f * sx, 6f * sy, 47f * sx, 28f * sy, 54f * sx, 16f * sy)
                }
                1 -> {
                    // Playful curlicue loop
                    moveTo(6f * sx, 26f * sy)
                    cubicTo(17f * sx, 26f * sy, 26f * sx, 9f * sy, 19f * sx, 8f * sy)
                    cubicTo(12f * sx, 7f * sy, 14f * sx, 26f * sy, 28f * sx, 24f * sy)
                    cubicTo(38f * sx, 22f * sy, 44f * sx, 12f * sy, 54f * sx, 15f * sy)
                }
                2 -> {
                    // Rounded zig-zag doodle
                    moveTo(7f * sx, 25f * sy)
                    lineTo(17f * sx, 11f * sy)
                    lineTo(28f * sx, 24f * sy)
                    lineTo(39f * sx, 10f * sy)
                    lineTo(52f * sx, 22f * sy)
                }
                3 -> {
                    // Double-arc scallop squiggle (clean, no extra dot)
                    moveTo(7f * sx, 24f * sy)
                    quadraticTo(18f * sx, 6f * sy, 30f * sx, 22f * sy)
                    quadraticTo(42f * sx, 38f * sy, 53f * sx, 16f * sy)
                }
                else -> {
                    // Little coiled spring / spiral
                    val sx56 = size.width / 56f
                    moveTo(28f * sx56, 18f * sy)
                    cubicTo(28f * sx56, 13f * sy, 35f * sx56, 13f * sy, 35f * sx56, 18f * sy)
                    cubicTo(35f * sx56, 24f * sy, 24f * sx56, 25f * sy, 22f * sx56, 18f * sy)
                    cubicTo(20f * sx56, 10f * sy, 32f * sx56, 7f * sy, 39f * sx56, 13f * sy)
                    cubicTo(45f * sx56, 18f * sy, 41f * sx56, 28f * sy, 31f * sx56, 29f * sy)
                }
            }
        }

        val strokeWidth = 5f * ((sx + sy) / 2f)
        val borderWidth = strokeWidth + 5.2.dp.toPx()

        // Cast shadow
        val shadowPath = Path().apply {
            addPath(path, Offset(0f, 2.5.dp.toPx()))
        }
        drawPath(
            path = shadowPath,
            color = shadowColor,
            style = Stroke(width = borderWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        // Die-cut white vinyl sticker halo
        drawPath(
            path = path,
            color = stickerBorder,
            style = Stroke(width = borderWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        // Colored doodle ink
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
private fun PushpinArt(
    color: Color,
    isDark: Boolean
) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val s = size.minDimension / 28f

        // Cast shadow on corkboard
        drawOval(
            color = if (isDark) Color.Black.copy(alpha = 0.52f) else Color(0xFF44260E).copy(alpha = 0.24f),
            topLeft = Offset((16f - 8.5f) * s, (17.5f - 7.5f) * s),
            size = Size(17f * s, 15f * s)
        )

        // Metallic needle tip
        drawLine(
            color = if (isDark) Color(0xFFD7C2B9) else Color(0xFF85736B),
            start = Offset(14f * s, 14f * s),
            end = Offset(18.5f * s, 20f * s),
            strokeWidth = 2f * s,
            cap = StrokeCap.Round
        )

        val domeCenter = Offset(13f * s, 13f * s)
        val domeRadius = 8.5f * s

        // Base pin rim
        drawCircle(
            color = color,
            radius = domeRadius,
            center = domeCenter
        )

        // 2.5D glossy dome highlight
        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0f to Color.White.copy(alpha = 0.65f),
                    0.35f to color,
                    1f to Color(0xFF2A140B).copy(alpha = 0.45f)
                ),
                center = Offset(10.5f * s, 10f * s),
                radius = domeRadius * 1.3f
            ),
            radius = domeRadius,
            center = domeCenter
        )

        // Inner recessed top cap
        drawCircle(
            color = Color.White.copy(alpha = 0.35f),
            radius = 4.2f * s,
            center = Offset(12.2f * s, 12.2f * s),
            style = Stroke(width = 1.2f * s)
        )

        // Specular shine dot
        drawCircle(
            color = Color.White.copy(alpha = 0.75f),
            radius = 1.7f * s,
            center = Offset(10.5f * s, 10.2f * s)
        )
    }
}
