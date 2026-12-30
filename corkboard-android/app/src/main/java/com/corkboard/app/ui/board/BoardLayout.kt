package com.corkboard.app.ui.board

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.corkboard.app.data.model.Entry
import com.corkboard.app.data.model.MoodInfo
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

const val CELL_W = 304f
const val CELL_H = 308f
const val NOTE_W = 204f

// Minimum visual breathing room between adjacent cards (accounts for washi tape overhang & ±2.8° tilt)
private const val CELL_INSET_X = 20f      // >= 40dp card-to-card horizontally
private const val CELL_INSET_TOP = 20f    // 10dp washi tape + 10dp top margin
private const val CELL_INSET_BOTTOM = 18f // >= 28dp to next card's washi tape

enum class ShuffleAnimPhase {
    IDLE,
    GATHER,
    BURST_PREP,
    BURST
}

@Immutable
data class BoardCellSlot(
    val key: String,
    val gx: Int,
    val gy: Int,
    val entry: Entry,
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val rot: Float,
    val tapeRot: Float
)

enum class BoardDecorationKind {
    EMOJI,
    SQUIGGLE,
    PUSHPIN
}

@Immutable
data class BoardDecorationSlot(
    val key: String,
    val kind: BoardDecorationKind,
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val rot: Float,
    val variantIndex: Int,
    val colorIndex: Int
)

@Immutable
data class StickyNotePalette(
    val bg: Color,
    val text: Color,
    val border: Color,
    val tape: Color,
    val pillBg: Color,
    val shadowColor: Color
)

/**
 * Fast deterministic 32-bit hash for infinite 2D world cell coordinates.
 * Matches the Web boardLayout.ts algorithm.
 */
private fun hash2D(x: Int, y: Int, seed: Int): Long {
    var h = (x * 374761393) xor (y * 668265263) xor (seed * 2147483647)
    h = (h xor (h ushr 13)) * 1274126177
    h = h xor (h ushr 16)
    return h.toLong() and 0xFFFFFFFFL
}

private fun rand01(x: Int, y: Int, seed: Int, salt: Int): Float {
    val h = hash2D(x + salt * 17, y - salt * 31, seed + salt * 101)
    return (h and 0xFFFFFFL).toFloat() / 0x1000000.toFloat()
}

private class EntryDistribution(
    val n: Int,
    val seed: Int,
    val strideY: Int,
    val perm: IntArray
)

@Volatile
private var cachedDist: EntryDistribution? = null

/**
 * Computes a deterministic Fisher-Yates permutation of [0..n-1] and an optimal
 * 2D lattice stride `strideY` near sqrt(n) that maximizes the minimum Euclidean
 * distance between any two cells showing the same entry across the infinite board.
 */
private fun getEntryDistribution(n: Int, seed: Int): EntryDistribution {
    val existing = cachedDist
    if (existing != null && existing.n == n && existing.seed == seed) {
        return existing
    }

    val perm = IntArray(n) { it }
    for (i in n - 1 downTo 1) {
        val j = (hash2D(i, n, seed + 911) % (i + 1).toLong()).toInt()
        val tmp = perm[i]
        perm[i] = perm[j]
        perm[j] = tmp
    }

    var bestStride = 1
    if (n > 2) {
        val root = sqrt(n.toDouble())
        val minS = max(2, floor(root).toInt() - 1)
        val maxS = min(n - 1, ceil(root).toInt() + 2)
        val searchR = min(ceil(root).toInt() + 2, 12)
        var bestMinDistSq = -1.0

        for (s in minS..maxS) {
            var minDistSq = Double.POSITIVE_INFINITY
            for (dy in 0..searchR) {
                for (dx in -searchR..searchR) {
                    if (dx == 0 && dy == 0) continue
                    if ((((dx + s * dy) % n) + n) % n == 0) {
                        val adjDx = if (dy % 2 == 1) dx + 0.48 else dx.toDouble()
                        val d2 = adjDx * adjDx + dy * dy
                        if (d2 < minDistSq) minDistSq = d2
                    }
                }
            }
            if (minDistSq > bestMinDistSq) {
                bestMinDistSq = minDistSq
                bestStride = s
            }
        }
    }

    val dist = EntryDistribution(n, seed, bestStride, perm)
    cachedDist = dist
    return dist
}

private fun estimateNoteHeight(entry: Entry): Float {
    val len = entry.content?.trim()?.length ?: 0
    val moodH = if (!entry.mood.isNullOrBlank()) 28f else 0f

    if (!entry.image.isNullOrBlank()) {
        val textH = when {
            len == 0 -> 0f
            len > 48 -> 54f
            else -> 36f
        }
        return 166f + moodH + textH
    }

    val textH = when {
        len == 0 -> 0f
        len > 70 -> 72f
        len > 32 -> 62f
        else -> 48f
    }
    return 62f + moodH + textH
}

fun getBoardCellSlot(
    gx: Int,
    gy: Int,
    entries: List<Entry>,
    shuffleSeed: Int
): BoardCellSlot {
    val n = entries.size
    val dist = getEntryDistribution(n, shuffleSeed)
    val latticeIdx = (((gx + gy * dist.strideY) % n) + n) % n
    val entryIdx = dist.perm[latticeIdx]
    val entry = entries[entryIdx]

    val h = estimateNoteHeight(entry)
    val rowStagger = if (abs(gy) % 2 == 1) CELL_W * 0.48f else 0f

    val maxJitterX = max(0f, CELL_W - NOTE_W - CELL_INSET_X * 2f)
    val rawJitterY = max(0f, CELL_H - h - CELL_INSET_TOP - CELL_INSET_BOTTOM)
    val cappedJitterY = min(64f, rawJitterY)
    val centerPadY = floor(((rawJitterY - cappedJitterY) / 2f).toDouble()).toFloat()

    val x = (gx * CELL_W + rowStagger + CELL_INSET_X + rand01(gx, gy, shuffleSeed, 1) * maxJitterX).roundToInt().toFloat()
    val y = (gy * CELL_H + CELL_INSET_TOP + centerPadY + rand01(gx, gy, shuffleSeed, 2) * cappedJitterY).roundToInt().toFloat()
    val rot = (rand01(gx, gy, shuffleSeed, 3) - 0.5f) * 5.6f
    val tapeRot = (rand01(gx, gy, shuffleSeed, 4) - 0.5f) * 7.5f

    return BoardCellSlot(
        key = "$gx,$gy",
        gx = gx,
        gy = gy,
        entry = entry,
        x = x,
        y = y,
        w = NOTE_W,
        h = h,
        rot = rot,
        tapeRot = tapeRot
    )
}

/**
 * Computes only the cells intersecting the current camera viewport (+ preload buffer).
 * All coordinates and dimensions are in dp.
 */
fun getVisibleBoardSlots(
    entries: List<Entry>,
    camXDp: Float,
    camYDp: Float,
    scale: Float,
    viewportWDp: Float,
    viewportHDp: Float,
    shuffleSeed: Int
): List<BoardCellSlot> {
    if (entries.isEmpty() || viewportWDp <= 0f || viewportHDp <= 0f || scale <= 0f) {
        return emptyList()
    }

    val buffer = 220f / scale
    val viewLeft = -camXDp / scale - buffer
    val viewTop = -camYDp / scale - buffer
    val viewRight = (viewportWDp - camXDp) / scale + buffer
    val viewBottom = (viewportHDp - camYDp) / scale + buffer

    val minGx = floor((viewLeft / CELL_W).toDouble()).toInt() - 1
    val maxGx = floor((viewRight / CELL_W).toDouble()).toInt() + 1
    val minGy = floor((viewTop / CELL_H).toDouble()).toInt() - 1
    val maxGy = floor((viewBottom / CELL_H).toDouble()).toInt() + 1

    val slots = ArrayList<BoardCellSlot>((maxGx - minGx + 1) * (maxGy - minGy + 1))
    for (gy in minGy..maxGy) {
        for (gx in minGx..maxGx) {
            slots.add(getBoardCellSlot(gx, gy, entries, shuffleSeed))
        }
    }
    return slots
}

/**
 * Generates organically scattered corkboard decorations (emoji stickers,
 * app-palette squiggles, and 2.5D pushpins) tucked into open breathing room between notes.
 * Enforces strict rotated bounding-box collision checks against conservative note bounds
 * (including washi tape overhang, tilt, and text wrapping variance) and other decorations
 * so posts never overlap emojis or shapes.
 */
fun getVisibleBoardDecorations(
    slots: List<BoardCellSlot>,
    shuffleSeed: Int
): List<BoardDecorationSlot> {
    if (slots.isEmpty()) return emptyList()

    // Conservative safety margins around each note card:
    // - Horizontal: ±2.8° card tilt + drop shadow
    // - Top: 10dp washi tape overhang + tilt
    // - Bottom: multiline / font-scale height variance + tilt + drop shadow
    val notePadX = 6f
    val notePadTop = 12f
    val notePadBottom = 16f

    // Visual margin around each decoration (die-cut vinyl outline + cast shadow + breathing room)
    val decNoteClearance = 8f
    val decDecClearance = 8f

    val decorations = ArrayList<BoardDecorationSlot>()
    val placedBounds = ArrayList<FloatArray>() // [left, top, right, bottom] of rotated AABBs

    for (slot in slots) {
        val gx = slot.gx
        val gy = slot.gy

        val spawnRoll = rand01(gx, gy, shuffleSeed, 11)
        if (spawnRoll > 0.68f) continue

        val kindRoll = rand01(gx, gy, shuffleSeed, 12)
        val kind: BoardDecorationKind
        val w: Float
        val h: Float

        when {
            kindRoll < 0.48f -> {
                kind = BoardDecorationKind.EMOJI
                val tierRoll = rand01(gx, gy, shuffleSeed, 13)
                val jitter = rand01(gx, gy, shuffleSeed, 23)
                val size = when {
                    tierRoll < 0.35f -> (48f + jitter * 8f).roundToInt().toFloat()   // 48-56dp
                    tierRoll < 0.75f -> (60f + jitter * 10f).roundToInt().toFloat()  // 60-70dp
                    else -> (74f + jitter * 10f).roundToInt().toFloat()              // 74-84dp
                }
                w = size
                h = size
            }
            kindRoll < 0.82f -> {
                kind = BoardDecorationKind.SQUIGGLE
                w = (68f + rand01(gx, gy, shuffleSeed, 13) * 20f).roundToInt().toFloat() // 68-88dp
                h = (w * 0.65f).roundToInt().toFloat()
            }
            else -> {
                kind = BoardDecorationKind.PUSHPIN
                val size = (36f + rand01(gx, gy, shuffleSeed, 13) * 8f).roundToInt().toFloat() // 36-44dp
                w = size
                h = size
            }
        }

        val rot = if (kind == BoardDecorationKind.PUSHPIN) {
            (rand01(gx, gy, shuffleSeed, 19) - 0.5f) * 24f
        } else {
            (rand01(gx, gy, shuffleSeed, 19) - 0.5f) * 32f
        }

        // Exact rotated bounding box (circular extent for emojis/pushpins, rotated AABB for squiggles)
        val rotHalfW: Float
        val rotHalfH: Float
        if (kind == BoardDecorationKind.SQUIGGLE) {
            val rad = abs(rot) * (PI / 180.0)
            val cosA = cos(rad).toFloat()
            val sinA = sin(rad).toFloat()
            rotHalfW = (w * cosA + h * sinA) / 2f
            rotHalfH = (w * sinA + h * cosA) / 2f
        } else {
            rotHalfW = w * 0.5f
            rotHalfH = h * 0.5f
        }

        val rowStagger = if (abs(gy) % 2 == 1) CELL_W * 0.48f else 0f
        val cellLeft = gx * CELL_W + rowStagger
        val cellTop = gy * CELL_H

        val leftSpace = slot.x - cellLeft
        val rightSpace = cellLeft + CELL_W - (slot.x + slot.w)
        val topSpace = slot.y - cellTop
        val bottomSpace = cellTop + CELL_H - (slot.y + slot.h)

        val rightPocket = Pair(
            slot.x + slot.w + max(rotHalfW + decNoteClearance + notePadX, rightSpace * 0.55f) + (rand01(gx, gy, shuffleSeed, 15) - 0.5f) * 14f,
            slot.y + slot.h * (0.20f + rand01(gx, gy, shuffleSeed, 16) * 0.60f)
        )
        val bottomPocket = Pair(
            slot.x + slot.w * (0.15f + rand01(gx, gy, shuffleSeed, 17) * 0.70f),
            slot.y + slot.h + max(rotHalfH + decNoteClearance + notePadBottom, bottomSpace * 0.55f) + (rand01(gx, gy, shuffleSeed, 18) - 0.5f) * 14f
        )
        val cornerRightPocket = Pair(
            slot.x + slot.w + max(rotHalfW + decNoteClearance + 4f, rightSpace * 0.5f) + (rand01(gx, gy, shuffleSeed, 24) - 0.5f) * 10f,
            slot.y + slot.h + max(rotHalfH + decNoteClearance + 8f, bottomSpace * 0.48f) + (rand01(gx, gy, shuffleSeed, 25) - 0.5f) * 10f
        )
        val leftPocket = Pair(
            slot.x - max(rotHalfW + decNoteClearance + notePadX, leftSpace * 0.55f) + (rand01(gx, gy, shuffleSeed, 26) - 0.5f) * 12f,
            slot.y + slot.h * (0.20f + rand01(gx, gy, shuffleSeed, 27) * 0.60f)
        )
        val topPocket = Pair(
            slot.x + slot.w * (0.15f + rand01(gx, gy, shuffleSeed, 28) * 0.70f),
            slot.y - max(rotHalfH + decNoteClearance + notePadTop, topSpace * 0.55f) + (rand01(gx, gy, shuffleSeed, 29) - 0.5f) * 12f
        )
        val cornerLeftPocket = Pair(
            slot.x - max(rotHalfW + decNoteClearance + 4f, leftSpace * 0.5f),
            slot.y + slot.h + max(rotHalfH + decNoteClearance + 8f, bottomSpace * 0.48f)
        )

        val preferRight = rand01(gx, gy, shuffleSeed, 14) < 0.48f
        val candidates = if (preferRight) {
            listOf(rightPocket, bottomPocket, cornerRightPocket, leftPocket, topPocket, cornerLeftPocket)
        } else {
            listOf(bottomPocket, rightPocket, cornerRightPocket, topPocket, leftPocket, cornerLeftPocket)
        }

        var placedX = 0f
        var placedY = 0f
        var placedBox: FloatArray? = null

        for ((cx, cy) in candidates) {
            val decLeft = cx - rotHalfW - decNoteClearance
            val decRight = cx + rotHalfW + decNoteClearance
            val decTop = cy - rotHalfH - decNoteClearance
            val decBottom = cy + rotHalfH + decNoteClearance

            var overlaps = false
            for (other in slots) {
                if (
                    decLeft < other.x + other.w + notePadX &&
                    decRight > other.x - notePadX &&
                    decTop < other.y + other.h + notePadBottom &&
                    decBottom > other.y - notePadTop
                ) {
                    overlaps = true
                    break
                }
            }
            if (overlaps) continue

            // Also ensure decorations never overlap each other
            val rawLeft = cx - rotHalfW
            val rawRight = cx + rotHalfW
            val rawTop = cy - rotHalfH
            val rawBottom = cy + rotHalfH
            for (prev in placedBounds) {
                if (
                    rawLeft < prev[2] + decDecClearance &&
                    rawRight > prev[0] - decDecClearance &&
                    rawTop < prev[3] + decDecClearance &&
                    rawBottom > prev[1] - decDecClearance
                ) {
                    overlaps = true
                    break
                }
            }

            if (!overlaps) {
                placedX = (cx - w / 2f).roundToInt().toFloat()
                placedY = (cy - h / 2f).roundToInt().toFloat()
                placedBox = floatArrayOf(rawLeft, rawTop, rawRight, rawBottom)
                break
            }
        }

        if (placedBox == null) continue
        placedBounds.add(placedBox)

        decorations.add(
            BoardDecorationSlot(
                key = "dec-$gx,$gy",
                kind = kind,
                x = placedX,
                y = placedY,
                w = w,
                h = h,
                rot = rot,
                variantIndex = (hash2D(gx, gy, shuffleSeed + 313) % 100L).toInt(),
                colorIndex = (hash2D(gx, gy, shuffleSeed + 719) % 100L).toInt()
            )
        )
    }

    return decorations
}

fun getStickyNotePalette(
    moodInfo: MoodInfo?,
    isDark: Boolean
): StickyNotePalette {
    if (moodInfo == null) {
        return if (isDark) {
            StickyNotePalette(
                bg = Color(0xFF2B221D),
                text = Color(0xFFEDE0D9),
                border = Color(0xFFE6BEAE).copy(alpha = 0.16f),
                tape = Color(0xFFFFB59A).copy(alpha = 0.24f),
                pillBg = Color.White.copy(alpha = 0.09f),
                shadowColor = Color.Black.copy(alpha = 0.45f)
            )
        } else {
            StickyNotePalette(
                bg = Color(0xFFFFFDFB),
                text = Color(0xFF221A16),
                border = Color(0xFF76574A).copy(alpha = 0.18f),
                tape = Color(0xFF9C4114).copy(alpha = 0.24f),
                pillBg = Color.White.copy(alpha = 0.65f),
                shadowColor = Color(0xFF44260E).copy(alpha = 0.18f)
            )
        }
    }

    if (isDark) {
        return StickyNotePalette(
            bg = lerp(Color(0xFF221914), moodInfo.chartColor, 0.20f),
            text = lerp(Color(0xFFF7EFEA), moodInfo.chartColor, 0.38f),
            border = moodInfo.chartColor.copy(alpha = 0.28f),
            tape = moodInfo.chartColor.copy(alpha = 0.34f),
            pillBg = Color.White.copy(alpha = 0.09f),
            shadowColor = Color.Black.copy(alpha = 0.48f)
        )
    }

    return StickyNotePalette(
        bg = moodInfo.pillBgColor,
        text = moodInfo.pillTextColor,
        border = moodInfo.chartColor.copy(alpha = 0.28f),
        tape = moodInfo.chartColor.copy(alpha = 0.44f),
        pillBg = Color.White.copy(alpha = 0.65f),
        shadowColor = Color(0xFF44260E).copy(alpha = 0.16f)
    )
}
