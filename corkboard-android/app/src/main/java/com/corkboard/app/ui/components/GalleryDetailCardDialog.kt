package com.corkboard.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.corkboard.app.data.model.CustomMood
import com.corkboard.app.data.model.Entry
import com.corkboard.app.theme.RubikFontFamily
import com.corkboard.app.theme.SoftCardBorder
import com.corkboard.app.ui.feed.MoodPill
import com.corkboard.app.ui.feed.formatRelativeTime
import com.corkboard.app.util.CorkboardHaptics
import com.corkboard.app.util.ImageUtils
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

private val SHORT_DATE_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.getDefault())

private data class DynamicCardTypography(
    val fontSize: TextUnit,
    val lineHeight: TextUnit,
    val fontWeight: FontWeight,
    val letterSpacing: TextUnit
)

private fun resolveDynamicTypography(charCount: Int): DynamicCardTypography {
    return when {
        charCount <= 45 -> DynamicCardTypography(
            fontSize = 25.sp,
            lineHeight = 34.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = (-0.2).sp
        )
        charCount <= 110 -> DynamicCardTypography(
            fontSize = 20.sp,
            lineHeight = 28.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = (-0.1).sp
        )
        charCount <= 220 -> DynamicCardTypography(
            fontSize = 17.sp,
            lineHeight = 25.sp,
            fontWeight = FontWeight.Normal,
            letterSpacing = 0.1.sp
        )
        else -> DynamicCardTypography(
            fontSize = 15.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.Normal,
            letterSpacing = 0.2.sp
        )
    }
}

/**
 * Material 3 Expressive Memory Card Dialog for Corkboard.
 * All motion animators and drag-to-dismiss transforms read state strictly in GPU Draw/graphicsLayer phase
 * for zero-recomposition 120fps physics.
 */
@Composable
fun GalleryDetailCardDialog(
    entry: Entry,
    customMoods: ImmutableList<CustomMood>,
    onDismiss: () -> Unit,
    onToggleFavorite: (Entry) -> Unit,
    onEdit: (Entry) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()

    val moodInfo = remember(entry.mood, customMoods) { entry.getMoodInfo(customMoods) }
    val shortDateText = remember(entry.createdAt) { formatShortDate(entry.createdAt?.toDate()) }
    val relativeTimeText = remember(entry.createdAt) { formatRelativeTime(entry.createdAt?.toDate()) }
    val hasPhoto = !entry.image.isNullOrBlank()
    val imageRequest = remember(entry.image, hasPhoto, context) {
        if (hasPhoto) ImageUtils.buildImageRequest(context, entry.image) else null
    }

    val isFav = entry.favorite == true
    val contentText = entry.content?.trim().orEmpty()
    val isLongPost = contentText.length > 220

    // Non-blocking cached aspect ratio; computed off-main-thread if not yet cached
    var imageAspectRatio by remember(entry.image, hasPhoto) {
        mutableStateOf(if (hasPhoto) ImageUtils.getCachedAspectRatio(entry.image) else null)
    }
    LaunchedEffect(entry.image, hasPhoto) {
        if (hasPhoto && imageAspectRatio == null && ImageUtils.isBase64DataUrl(entry.image)) {
            val computed = withContext(Dispatchers.Default) {
                ImageUtils.computeAspectRatio(entry.image)
            }
            if (computed != null) {
                imageAspectRatio = computed
            }
        }
    }

    var isDismissing by remember { mutableStateOf(false) }

    // Motion Animators (read exclusively in drawBehind / graphicsLayer lambdas)
    val scrimAlpha = remember { Animatable(0f) }
    val containerProgress = remember { Animatable(0f) }
    val contentProgress = remember { Animatable(0f) }
    val footerProgress = remember { Animatable(0f) }
    val dragOffsetY = remember { Animatable(0f) }

    // Heart bounce animation (read strictly in graphicsLayer)
    val heartScale = animateFloatAsState(
        targetValue = if (isFav) 1.25f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "HeartBounce"
    )

    fun triggerDismiss() {
        if (isDismissing) return
        isDismissing = true
        coroutineScope.launch {
            launch {
                scrimAlpha.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 180, easing = FastOutLinearInEasing)
                )
            }
            launch {
                containerProgress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 200, easing = FastOutLinearInEasing)
                )
            }
            delay(200)
            onDismiss()
        }
    }

    LaunchedEffect(entry.id) {
        launch {
            scrimAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 260, easing = LinearOutSlowInEasing)
            )
        }
        launch {
            containerProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
        launch {
            delay(60)
            contentProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
        launch {
            delay(110)
            footerProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
    }

    Dialog(
        onDismissRequest = { triggerDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        BackHandler {
            triggerDismiss()
        }

        val dragDismissThresholdPx = with(density) { 130.dp.toPx() }
        val flyInOffsetPx = with(density) { 70.dp.toPx() }
        val contentCascadePx = with(density) { 18.dp.toPx() }
        val footerCascadePx = with(density) { 14.dp.toPx() }

        // Outer Scrim drawn via drawBehind to avoid recomposing on every drag/animation frame
        BoxWithConstraints(
            modifier = modifier
                .fillMaxSize()
                .drawBehind {
                    val alpha = 0.65f * scrimAlpha.value * (1f - (dragOffsetY.value / 1200f).coerceIn(0f, 0.4f))
                    drawRect(Color.Black.copy(alpha = alpha.coerceIn(0f, 1f)))
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    CorkboardHaptics.tabTick(context, view)
                    triggerDismiss()
                }
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            val maxDialogHeight = maxHeight * 0.92f
            val cardBorderColor = moodInfo?.chartColor?.copy(alpha = 0.45f) ?: SoftCardBorder
            val cardBorderWidth = if (moodInfo != null) 1.5.dp else 1.dp

            val cardHeightModifier = if (hasPhoto) {
                Modifier.fillMaxHeight(0.92f)
            } else {
                Modifier
                    .wrapContentHeight()
                    .heightIn(max = maxDialogHeight)
            }

            Card(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .then(cardHeightModifier)
                    .graphicsLayer {
                        val p = containerProgress.value
                        val currentDragY = dragOffsetY.value
                        val dragScaleDamp = (1f - (currentDragY / 1400f)).coerceIn(0.92f, 1f)
                        val containerScale = (0.88f + 0.12f * p) * dragScaleDamp
                        scaleX = containerScale
                        scaleY = containerScale
                        translationY = ((1f - p) * flyInOffsetPx) + currentDragY
                        alpha = p.coerceIn(0f, 1f)
                    }
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragEnd = {
                                if (dragOffsetY.value > dragDismissThresholdPx) {
                                    CorkboardHaptics.tabTick(context, view)
                                    triggerDismiss()
                                } else {
                                    coroutineScope.launch {
                                        dragOffsetY.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioLowBouncy,
                                                stiffness = Spring.StiffnessMediumLow
                                            )
                                        )
                                    }
                                }
                            },
                            onDragCancel = {
                                coroutineScope.launch {
                                    dragOffsetY.animateTo(0f)
                                }
                            },
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                coroutineScope.launch {
                                    val newOffset = (dragOffsetY.value + dragAmount).coerceAtLeast(0f)
                                    dragOffsetY.snapTo(newOffset)
                                }
                            }
                        )
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        // Prevent click on card from dismissing scrim
                    },
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                border = BorderStroke(cardBorderWidth, cardBorderColor)
            ) {
                BoxWithConstraints(
                    modifier = if (hasPhoto) Modifier.fillMaxSize() else Modifier.fillMaxWidth()
                ) {
                    val cardWidth = maxWidth
                    val cardHeight = maxHeight

                    Column(
                        modifier = if (hasPhoto) Modifier.fillMaxSize() else Modifier.fillMaxWidth()
                    ) {
                        // 1. Top Hero Media Section (photo posts) OR Compact Header Bar (text-only posts)
                        if (hasPhoto) {
                            val maxHeroHeight = cardHeight * 0.55f
                            val minHeroHeight = 140.dp

                            val effectiveRatio = (imageAspectRatio ?: 1.0f).coerceAtLeast(0.3f)
                            val naturalImageHeight = cardWidth / effectiveRatio
                            val targetHeroHeight = naturalImageHeight.coerceIn(minHeroHeight, maxHeroHeight)

                            val animatedHeroHeight by animateDpAsState(
                                targetValue = targetHeroHeight,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow
                                ),
                                label = "HeroImageHeight"
                            )

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(animatedHeroHeight)
                                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                            ) {
                                AsyncImage(
                                    model = imageRequest,
                                    contentDescription = "Expanded memory photo",
                                    contentScale = ContentScale.Crop,
                                    onSuccess = { state ->
                                        val size = state.painter.intrinsicSize
                                        if (size.width > 0 && size.height > 0) {
                                            val ratio = size.width / size.height
                                            ImageUtils.cacheAspectRatio(entry.image, ratio)
                                            imageAspectRatio = ratio
                                        }
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(72.dp)
                                        .align(Alignment.TopCenter)
                                        .background(
                                            Brush.verticalGradient(
                                                colors = listOf(
                                                    Color.Black.copy(alpha = 0.45f),
                                                    Color.Transparent
                                                )
                                            )
                                        )
                                )

                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .padding(top = 10.dp)
                                        .width(38.dp)
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(Color.White.copy(alpha = 0.8f))
                                )

                                IconButton(
                                    onClick = {
                                        CorkboardHaptics.tabTick(context, view)
                                        triggerDismiss()
                                    },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(8.dp)
                                        .size(44.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Close card",
                                        tint = Color.White,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 10.dp, start = 16.dp, end = 8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .width(38.dp)
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f))
                                )

                                IconButton(
                                    onClick = {
                                        CorkboardHaptics.tabTick(context, view)
                                        triggerDismiss()
                                    },
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .size(40.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Close card",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }

                        // 2. Middle Post Content (state read deferred to graphicsLayer)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (hasPhoto) {
                                        Modifier.weight(1f, fill = true)
                                    } else {
                                        Modifier.weight(1f, fill = false)
                                    }
                                )
                                .graphicsLayer {
                                    val cp = contentProgress.value
                                    alpha = cp.coerceIn(0f, 1f)
                                    translationY = (1f - cp) * contentCascadePx
                                }
                                .padding(
                                    horizontal = 22.dp,
                                    vertical = if (hasPhoto) 14.dp else 8.dp
                                )
                                .padding(bottom = if (hasPhoto) 0.dp else 10.dp),
                            contentAlignment = if (hasPhoto && !isLongPost) Alignment.CenterStart else Alignment.TopStart
                        ) {
                            if (contentText.isNotBlank()) {
                                val typo = remember(contentText.length) {
                                    resolveDynamicTypography(contentText.length)
                                }
                                Text(
                                    text = contentText,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontFamily = RubikFontFamily,
                                        fontSize = typo.fontSize,
                                        lineHeight = typo.lineHeight,
                                        fontWeight = typo.fontWeight,
                                        letterSpacing = typo.letterSpacing
                                    ),
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = if (!hasPhoto || isLongPost) {
                                        Modifier.verticalScroll(rememberScrollState())
                                    } else {
                                        Modifier
                                    }
                                )
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(vertical = 4.dp)
                                ) {
                                    Text(text = "✨", fontSize = 18.sp)
                                    Text(
                                        text = "A quiet memory captured without words.",
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            fontFamily = RubikFontFamily,
                                            fontStyle = FontStyle.Italic,
                                            fontSize = 17.sp
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                                    )
                                }
                            }
                        }

                        // 3. Bottom Pinned Footer (state read deferred to graphicsLayer)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    val fp = footerProgress.value
                                    alpha = fp.coerceIn(0f, 1f)
                                    translationY = (1f - fp) * footerCascadePx
                                }
                                .padding(start = 18.dp, end = 16.dp, bottom = 16.dp, top = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f, fill = false)
                            ) {
                                if (moodInfo != null) {
                                    MoodPill(mood = moodInfo)
                                }
                                Column {
                                    Text(
                                        text = shortDateText,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = RubikFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.sp
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = relativeTimeText,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = RubikFontFamily,
                                            fontSize = 10.sp
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                IconButton(
                                    onClick = {
                                        if (!isFav) {
                                            CorkboardHaptics.likePop(context, view)
                                        } else {
                                            CorkboardHaptics.unlikeClick(context, view)
                                        }
                                        onToggleFavorite(entry)
                                    },
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isFav) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                                        contentDescription = "Favorite memory",
                                        tint = if (isFav) Color(0xFFEF4444) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                        modifier = Modifier
                                            .size(22.dp)
                                            .graphicsLayer {
                                                val s = heartScale.value
                                                scaleX = s
                                                scaleY = s
                                            }
                                    )
                                }

                                FilledTonalButton(
                                    onClick = {
                                        CorkboardHaptics.fabClick(context, view)
                                        onEdit(entry)
                                        triggerDismiss()
                                    },
                                    shape = RoundedCornerShape(16.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    ),
                                    modifier = Modifier.height(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "Edit Note",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = RubikFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.sp
                                        )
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

private fun formatShortDate(date: Date?): String {
    if (date == null) return "Just now"
    return date.toInstant().atZone(ZoneId.systemDefault()).format(SHORT_DATE_FORMATTER)
}
