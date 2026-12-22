package com.corkboard.app.ui.gallery

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.corkboard.app.data.model.Entry
import com.corkboard.app.ui.components.AdBannerView
import com.corkboard.app.util.ImageUtils
import kotlinx.collections.immutable.ImmutableList

private val GALLERY_TILE_SHAPE = RoundedCornerShape(20.dp)

@Composable
fun GalleryScreen(
    entries: ImmutableList<Entry>,
    onEntryClick: (Entry) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
    isAdFree: Boolean = false,
    gridState: LazyGridState = rememberLazyGridState()
) {
    val context = LocalContext.current
    val photoEntries = remember(entries) { entries.filter { !it.image.isNullOrBlank() } }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 140.dp),
        state = gridState,
        modifier = modifier.fillMaxSize(),
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Top Ad Banner spanning full width (hidden if ad-free)
        if (!isAdFree) {
            item(
                span = { GridItemSpan(maxLineSpan) },
                key = "top_gallery_ad",
                contentType = "top_banner_ad"
            ) {
                AdBannerView()
            }
        }

        if (photoEntries.isEmpty()) {
            item(
                span = { GridItemSpan(maxLineSpan) },
                key = "empty_gallery_state",
                contentType = "empty_state"
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 60.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(text = "📸", fontSize = 48.sp)
                        Text(
                            text = "No photos yet",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Add photos to your entries to see your visual memories here.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(
                items = photoEntries,
                key = { it.id },
                contentType = { "gallery_photo" }
            ) { entry ->
                val imageRequest = remember(entry.image, context) {
                    ImageUtils.buildImageRequest(context, entry.image)
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(GALLERY_TILE_SHAPE)
                        .clickable { onEntryClick(entry) }
                ) {
                    AsyncImage(
                        model = imageRequest,
                        contentDescription = "Gallery photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize()
                    )
                }
            }
        }
    }
}
