package com.corkboard.app.ui.feed

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.corkboard.app.data.model.CustomMood
import com.corkboard.app.data.model.Entry
import com.corkboard.app.data.model.Mood
import com.corkboard.app.data.model.MoodInfo
import com.corkboard.app.util.CorkboardHaptics
import com.corkboard.app.util.ImageUtils
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

private val SHORT_MONTH_DAY_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())

private val HEART_SPRING_SPEC = spring<Float>(
    dampingRatio = Spring.DampingRatioMediumBouncy,
    stiffness = Spring.StiffnessLow
)

private val CARD_SHAPE = RoundedCornerShape(20.dp)
private val PHOTO_SHAPE = RoundedCornerShape(16.dp)
private val PILL_SHAPE = RoundedCornerShape(20.dp)
private val FAVORITE_HEART_COLOR = Color(0xFFEF4444)

@Composable
fun EntryCard(
    entry: Entry,
    onEdit: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDelete: () -> Unit,
    onImageClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    customMoods: ImmutableList<CustomMood> = persistentListOf()
) {
    val context = LocalContext.current
    val view = LocalView.current
    val moodInfo = remember(entry.mood, customMoods) { entry.getMoodInfo(customMoods) }
    val relativeTime = remember(entry.createdAt) { formatRelativeTime(entry.createdAt?.toDate()) }
    val isFav = entry.favorite == true

    // Keep State<Float> reference (without reading .value here) so heart bounce stays strictly in GPU Draw phase
    val heartScale = animateFloatAsState(
        targetValue = if (isFav) 1.25f else 1.0f,
        animationSpec = HEART_SPRING_SPEC,
        label = "HeartBounce"
    )

    // Subtle mood accent border
    val cardBorderColor = moodInfo?.chartColor?.copy(alpha = 0.45f)
        ?: MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    val cardBorderWidth = if (moodInfo != null) 1.5.dp else 1.dp

    Card(
        onClick = onEdit,
        modifier = modifier.fillMaxWidth(),
        shape = CARD_SHAPE,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = BorderStroke(cardBorderWidth, cardBorderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header Row: Mood pill, Timestamp, Favorite, Delete
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (moodInfo != null) {
                    MoodPill(mood = moodInfo)
                    Spacer(modifier = Modifier.width(8.dp))
                }

                Text(
                    text = relativeTime,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                )

                Spacer(modifier = Modifier.weight(1f))

                IconButton(
                    onClick = {
                        if (!isFav) {
                            CorkboardHaptics.likePop(context, view)
                        } else {
                            CorkboardHaptics.unlikeClick(context, view)
                        }
                        onToggleFavorite()
                    },
                    modifier = Modifier.size(38.dp)
                ) {
                    Icon(
                        imageVector = if (isFav) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = "Favorite",
                        tint = if (isFav) FAVORITE_HEART_COLOR else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier
                            .size(19.dp)
                            .graphicsLayer {
                                val s = heartScale.value
                                scaleX = s
                                scaleY = s
                            }
                    )
                }

                IconButton(
                    onClick = {
                        CorkboardHaptics.warningThud(context, view)
                        onDelete()
                    },
                    modifier = Modifier.size(38.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Delete",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            // Text Content
            if (!entry.content.isNullOrBlank()) {
                Text(
                    text = entry.content,
                    style = MaterialTheme.typography.bodyLarge,
                    lineHeight = 24.sp,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }

            // Attached Photo (async Base64/URL decode + Coil hardware bitmap cache)
            val imageUrl = entry.image
            if (!imageUrl.isNullOrBlank()) {
                val imageRequest = remember(imageUrl, context) {
                    ImageUtils.buildImageRequest(context, imageUrl)
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .clip(PHOTO_SHAPE)
                        .clickable { onImageClick(imageUrl) }
                ) {
                    AsyncImage(
                        model = imageRequest,
                        contentDescription = "Attached photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize()
                    )
                }
            }
        }
    }
}

@Composable
fun MoodPill(
    mood: MoodInfo,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(PILL_SHAPE)
            .background(mood.pillBgColor)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = mood.emoji,
            fontSize = 12.sp
        )
        Text(
            text = mood.label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = mood.pillTextColor
        )
    }
}

@Composable
fun MoodPill(
    mood: Mood,
    modifier: Modifier = Modifier
) {
    MoodPill(mood = mood.info, modifier = modifier)
}

fun formatRelativeTime(date: Date?): String {
    if (date == null) return "just now"
    val diff = System.currentTimeMillis() - date.time
    val minutes = diff / (1000 * 60)
    val hours = diff / (1000 * 60 * 60)
    val days = diff / (1000 * 60 * 60 * 24)

    return when {
        minutes < 1 -> "less than a minute ago"
        minutes < 60 -> "$minutes minute${if (minutes == 1L) "" else "s"} ago"
        hours < 24 -> "$hours hour${if (hours == 1L) "" else "s"} ago"
        days < 7 -> "$days day${if (days == 1L) "" else "s"} ago"
        else -> date.toInstant().atZone(ZoneId.systemDefault()).format(SHORT_MONTH_DAY_FORMATTER)
    }
}
