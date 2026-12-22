package com.corkboard.app.util

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class WindowWidthSize {
    COMPACT, // < 600 dp (phones, Unihertz Titan)
    MEDIUM,  // 600 - 839 dp (small tablets, foldables unfolded)
    EXPANDED // >= 840 dp (large tablets, desktop)
}

enum class WindowHeightSize {
    COMPACT, // < 480 dp (Unihertz Titan 2, phones in landscape)
    MEDIUM,  // 480 - 899 dp (typical phones in portrait)
    EXPANDED // >= 900 dp (tall phones, tablets in portrait)
}

@Immutable
data class WindowAdaptiveInfo(
    val widthDp: Dp,
    val heightDp: Dp,
    val widthSize: WindowWidthSize,
    val heightSize: WindowHeightSize,
    val isShortScreen: Boolean,   // height < 550 dp (Unihertz Titan, landscape phones)
    val isSquareScreen: Boolean,  // Aspect ratio between 0.75 and 1.25 (e.g. Titan 1080x1200)
    val isTablet: Boolean         // width >= 600 dp
)

@Composable
fun rememberWindowAdaptiveInfo(): WindowAdaptiveInfo {
    val configuration = LocalConfiguration.current
    val screenWidthDp = configuration.screenWidthDp
    val screenHeightDp = configuration.screenHeightDp

    return remember(screenWidthDp, screenHeightDp) {
        val widthDp = screenWidthDp.dp
        val heightDp = screenHeightDp.dp

        val widthSize = when {
            widthDp < 600.dp -> WindowWidthSize.COMPACT
            widthDp < 840.dp -> WindowWidthSize.MEDIUM
            else -> WindowWidthSize.EXPANDED
        }

        val heightSize = when {
            heightDp < 480.dp -> WindowHeightSize.COMPACT
            heightDp < 900.dp -> WindowHeightSize.MEDIUM
            else -> WindowHeightSize.EXPANDED
        }

        val aspectRatio = if (screenHeightDp > 0) screenWidthDp.toFloat() / screenHeightDp.toFloat() else 1f
        // Titan 2 Elite is ~360-432 dp wide by ~400-480 dp high.
        // isShortScreen triggers when vertical space is severely constrained (< 550 dp).
        val isShortScreen = heightDp < 550.dp
        val isSquareScreen = aspectRatio in 0.75f..1.25f
        val isTablet = widthSize != WindowWidthSize.COMPACT

        WindowAdaptiveInfo(
            widthDp = widthDp,
            heightDp = heightDp,
            widthSize = widthSize,
            heightSize = heightSize,
            isShortScreen = isShortScreen,
            isSquareScreen = isSquareScreen,
            isTablet = isTablet
        )
    }
}
