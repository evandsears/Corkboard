package com.corkboard.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.corkboard.app.R
import com.corkboard.app.theme.RacingSansOneFontFamily
import com.corkboard.app.util.ImageUtils
import com.corkboard.app.util.rememberWindowAdaptiveInfo
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi
import dev.chrisbanes.haze.materials.HazeMaterials

@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
fun AppHeader(
    userPhotoUrl: String?,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    isCompact: Boolean = rememberWindowAdaptiveInfo().isShortScreen
) {
    val headerModifier = if (hazeState != null) {
        modifier
            .fillMaxWidth()
            .hazeEffect(state = hazeState, style = HazeMaterials.regular())
    } else {
        modifier.fillMaxWidth()
    }

    Surface(
        modifier = headerModifier,
        color = if (hazeState != null) {
            Color.Transparent
        } else {
            MaterialTheme.colorScheme.background
        },
        tonalElevation = 0.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .heightIn(min = if (isCompact) 44.dp else 60.dp)
                    .padding(
                        horizontal = if (isCompact) 12.dp else 16.dp,
                        vertical = if (isCompact) 4.dp else 8.dp
                    ),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Brand Logo & Title
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (isCompact) 8.dp else 10.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_corkboard_raw),
                        contentDescription = "Corkboard Logo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(if (isCompact) 26.dp else 36.dp)
                    )

                    Text(
                        text = "Corkboard",
                        fontFamily = RacingSansOneFontFamily,
                        fontSize = if (isCompact) 20.sp else 26.sp,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                // User Avatar & Settings Pill
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(24.dp))
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.surfaceVariant,
                            RoundedCornerShape(24.dp)
                        )
                        .clickable { onSettingsClick() }
                        .padding(
                            horizontal = if (isCompact) 5.dp else 6.dp,
                            vertical = if (isCompact) 3.dp else 4.dp
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (isCompact) 4.dp else 6.dp)
                ) {
                    UserAvatar(
                        photoUrl = userPhotoUrl,
                        size = if (isCompact) 24 else 30
                    )

                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = "Settings",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(if (isCompact) 15.dp else 18.dp)
                    )
                }
            }
            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
            )
        }
    }
}

@Composable
fun UserAvatar(
    photoUrl: String?,
    size: Int = 32,
    modifier: Modifier = Modifier
) {
    val isEmoji = photoUrl != null && !photoUrl.startsWith("http") && !photoUrl.startsWith("data:") && !photoUrl.contains("/")

    Box(
        modifier = modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)),
        contentAlignment = Alignment.Center
    ) {
        when {
            isEmoji -> {
                Text(
                    text = photoUrl,
                    fontSize = (size * 0.55).sp
                )
            }
            !photoUrl.isNullOrBlank() -> {
                val context = LocalContext.current
                val imageRequest = remember(photoUrl, context) {
                    ImageUtils.buildImageRequest(context, photoUrl)
                }
                AsyncImage(
                    model = imageRequest,
                    contentDescription = "User Avatar",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize()
                )
            }
            else -> {
                Text(
                    text = "🤠",
                    fontSize = (size * 0.55).sp
                )
            }
        }
    }
}
