package com.corkboard.app.ui.feed

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.delay
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.corkboard.app.data.model.CustomMood
import com.corkboard.app.data.model.Entry
import com.corkboard.app.data.model.Mood
import com.corkboard.app.data.model.MoodUtils
import com.corkboard.app.theme.RacingSansOneFontFamily
import com.corkboard.app.ui.components.AdBannerView
import com.corkboard.app.ui.components.NativeAdCard
import com.corkboard.app.ui.components.SkeletonEntryCard
import com.corkboard.app.ui.components.SwoopInContainer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import com.corkboard.app.util.CorkboardHaptics
import com.corkboard.app.util.rememberWindowAdaptiveInfo

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedScreen(
    entries: ImmutableList<Entry>,
    isLoading: Boolean,
    onEditEntry: (Entry) -> Unit,
    onToggleFavorite: (Entry) -> Unit,
    onDeleteEntry: (Entry) -> Unit,
    onImageClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    customMoods: ImmutableList<CustomMood> = persistentListOf(),
    contentPadding: PaddingValues = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
    hasAnimatedEntrance: Boolean = false,
    onEntranceAnimationFinished: () -> Unit = {},
    isAdFree: Boolean = false,
    listState: LazyStaggeredGridState = rememberLazyStaggeredGridState(),
    onOpenStats: () -> Unit = {}
) {
    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current
    val adaptiveInfo = rememberWindowAdaptiveInfo()
    val isShort = adaptiveInfo.isShortScreen

    var showFilterSheet by remember { mutableStateOf(false) }
    var selectedMoodFilter by remember { mutableStateOf<String?>(null) }
    var filterPhotosOnly by remember { mutableStateOf(false) }
    var filterFavoritesOnly by remember { mutableStateOf(false) }

    LaunchedEffect(isLoading, entries) {
        if (!isLoading && entries.isNotEmpty() && !hasAnimatedEntrance) {
            delay(500)
            onEntranceAnimationFinished()
        }
    }

    val filteredEntries = remember(entries, selectedMoodFilter, filterPhotosOnly, filterFavoritesOnly, customMoods) {
        entries.filter { entry ->
            if (selectedMoodFilter != null) {
                val entryMood = entry.mood ?: return@filter false
                val matches = entryMood.equals(selectedMoodFilter, ignoreCase = true) ||
                        Mood.areSameMood(entryMood, selectedMoodFilter, customMoods)
                if (!matches) return@filter false
            }
            if (filterPhotosOnly && entry.image.isNullOrBlank()) return@filter false
            if (filterFavoritesOnly && entry.favorite != true) return@filter false
            true
        }
    }

    // Interleave native card ads every 5 entries if user is not ad-free
    val feedListItems = remember(filteredEntries, isAdFree) {
        if (isAdFree) {
            filteredEntries.map { FeedListItem.EntryItem(it) }
        } else {
            val items = mutableListOf<FeedListItem>()
            val adInterval = 5
            filteredEntries.forEachIndexed { index, entry ->
                items.add(FeedListItem.EntryItem(entry))
                // Insert a native ad card every 5 entries (after index 4, 9, 14, ...) if more entries follow
                if ((index + 1) % adInterval == 0 && index + 1 < filteredEntries.size) {
                    val adNumber = (index + 1) / adInterval
                    items.add(FeedListItem.AdItem("ad_$adNumber"))
                }
            }
            items
        }
    }

    val (totalPosts, totalPhotos, totalMoods) = remember(entries) {
        Triple(
            entries.size,
            entries.count { !it.image.isNullOrBlank() },
            entries.mapNotNull { it.mood }.distinct().size
        )
    }

    val activeFiltersCount = (if (selectedMoodFilter != null) 1 else 0) +
            (if (filterPhotosOnly) 1 else 0) +
            (if (filterFavoritesOnly) 1 else 0)

    val pullThresholdPx = with(density) { 96.dp.toPx() }
    val maxPullPx = with(density) { 210.dp.toPx() }
    var rawPullPx by remember { mutableFloatStateOf(0f) }
    var crossedThreshold by remember { mutableStateOf(false) }

    val animatedPullPx by animateFloatAsState(
        targetValue = rawPullPx,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "statsPullOffset"
    )

    val pullStatsNestedScroll = remember(listState, pullThresholdPx, maxPullPx, onOpenStats) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && rawPullPx > 0f && available.y < 0f) {
                    val consumedY = available.y.coerceAtLeast(-rawPullPx)
                    rawPullPx = (rawPullPx + consumedY).coerceAtLeast(0f)
                    if (rawPullPx < pullThresholdPx) {
                        crossedThreshold = false
                    }
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                val atTop = listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
                if (source == NestedScrollSource.UserInput && atTop && available.y > 0f) {
                    val nextPull = (rawPullPx + available.y * 0.62f).coerceIn(0f, maxPullPx)
                    if (!crossedThreshold && nextPull >= pullThresholdPx) {
                        crossedThreshold = true
                        CorkboardHaptics.tabTick(context, view)
                    }
                    rawPullPx = nextPull
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (rawPullPx >= pullThresholdPx) {
                    rawPullPx = 0f
                    crossedThreshold = false
                    CorkboardHaptics.fabClick(context, view)
                    onOpenStats()
                    return available
                }
                if (rawPullPx > 0f) {
                    rawPullPx = 0f
                    crossedThreshold = false
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (rawPullPx > 0f) {
                    rawPullPx = 0f
                    crossedThreshold = false
                }
                return Velocity.Zero
            }
        }
    }

    val pullProgress = (animatedPullPx / pullThresholdPx).coerceIn(0f, 1.25f)
    val isPulling = animatedPullPx > 1f
    val topCornerRadius = (pullProgress.coerceAtMost(1f) * 26f).dp

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f))
            .nestedScroll(pullStatsNestedScroll)
    ) {
        // Preloader glimpse of the Stats view hiding underneath the Feed
        if (isPulling) {
            StatsPeekBackdrop(
                postsCount = totalPosts,
                moodsCount = totalMoods,
                pullProgress = pullProgress.coerceAtMost(1f),
                isReady = rawPullPx >= pullThresholdPx,
                topPadding = contentPadding.calculateTopPadding(),
                modifier = Modifier.fillMaxSize()
            )
        }

        // The entire Feed surface glides downward to physically uncover Stats underneath
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = animatedPullPx
                },
            shape = RoundedCornerShape(topStart = topCornerRadius, topEnd = topCornerRadius),
            color = MaterialTheme.colorScheme.background,
            shadowElevation = if (isPulling) 12.dp else 0.dp
        ) {
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Adaptive(minSize = 340.dp),
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = contentPadding,
                horizontalArrangement = Arrangement.spacedBy(if (isShort) 12.dp else 18.dp),
                verticalItemSpacing = if (isShort) 12.dp else 18.dp
            ) {
            // Summary Stats Card + subtle pull-down hint tucked directly underneath
            item(key = "summary_stats", contentType = "summary_stats", span = StaggeredGridItemSpan.FullLine) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(if (isShort) 18.dp else 24.dp))
                            .clickable {
                                CorkboardHaptics.tabTick(context, view)
                                onOpenStats()
                            }
                    ) {
                        SummaryStatsCard(
                            postsCount = totalPosts,
                            photosCount = totalPhotos,
                            moodsCount = totalMoods,
                            isCompact = isShort
                        )
                    }

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable {
                                CorkboardHaptics.tabTick(context, view)
                                onOpenStats()
                            }
                            .padding(horizontal = 10.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.KeyboardArrowDown,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Pull down for Stats",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

        // Filters Pill Row
        item(key = "filters_bar", contentType = "filters_bar", span = StaggeredGridItemSpan.FullLine) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Filter pill
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .clickable {
                            CorkboardHaptics.tabTick(context, view)
                            showFilterSheet = true
                        }
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.surfaceVariant,
                            RoundedCornerShape(20.dp)
                        ),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FilterList,
                            contentDescription = "Filters",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (activeFiltersCount > 0) "Filters ($activeFiltersCount)" else "Filters",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // Showing All / Status Text
                Text(
                    text = if (activeFiltersCount > 0) "FILTERED (${filteredEntries.size})" else "SHOWING ALL",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                )
            }
        }

        // Entries List or Dynamic Loading State
        if (isLoading) {
            items(
                count = 4,
                key = { "skeleton_$it" },
                contentType = { "skeleton_card" }
            ) { index ->
                SwoopInContainer(
                    index = index,
                    enabled = !hasAnimatedEntrance
                ) {
                    SkeletonEntryCard(hasPhoto = index == 1)
                }
            }
        } else if (filteredEntries.isEmpty()) {
            item(key = "empty_state", span = StaggeredGridItemSpan.FullLine) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(text = "📌", fontSize = 42.sp)
                        Text(
                            text = if (entries.isEmpty()) "No entries yet" else "No matching entries",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = if (entries.isEmpty()) "Tap the + button below to create your first reflection." else "Try adjusting or clearing your filters.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            itemsIndexed(
                items = feedListItems,
                key = { _, item ->
                    when (item) {
                        is FeedListItem.EntryItem -> item.entry.id
                        is FeedListItem.AdItem -> "in_feed_ad_${item.adId}"
                    }
                },
                contentType = { _, item ->
                    when (item) {
                        is FeedListItem.EntryItem -> "entry_card"
                        is FeedListItem.AdItem -> "ad_card"
                    }
                }
            ) { index, item ->
                when (item) {
                    is FeedListItem.EntryItem -> {
                        SwoopInContainer(
                            index = index,
                            enabled = !hasAnimatedEntrance && index < 6
                        ) {
                            EntryCard(
                                entry = item.entry,
                                onEdit = { onEditEntry(item.entry) },
                                onToggleFavorite = { onToggleFavorite(item.entry) },
                                onDelete = { onDeleteEntry(item.entry) },
                                onImageClick = onImageClick,
                                customMoods = customMoods
                            )
                        }
                    }
                    is FeedListItem.AdItem -> {
                        NativeAdCard()
                    }
                }
            }
        }
        }
        }
    }

    // Filter Bottom Sheet
    if (showFilterSheet) {
        val allMoods = remember(customMoods) {
            val builtIn = Mood.entries.map { it.toMoodInfo() }
            val customs = customMoods.map { it.toMoodInfo() }
                .distinctBy { MoodUtils.toSlug(it.label) }
                .filter { cm -> builtIn.none { it.label.equals(cm.label, ignoreCase = true) } }
            builtIn + customs
        }

        ModalBottomSheet(
            onDismissRequest = { showFilterSheet = false },
            sheetState = rememberModalBottomSheetState(),
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(if (isShort) 16.dp else 24.dp),
                verticalArrangement = Arrangement.spacedBy(if (isShort) 12.dp else 16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Filter Entries",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(onClick = {
                        CorkboardHaptics.tabTick(context, view)
                        selectedMoodFilter = null
                        filterPhotosOnly = false
                        filterFavoritesOnly = false
                    }) {
                        Text("Reset All", color = MaterialTheme.colorScheme.primary)
                    }
                }

                // Mood Filters
                Text(
                    text = "BY MOOD",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    allMoods.forEach { mood ->
                        val isSelected = selectedMoodFilter == mood.value
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    CorkboardHaptics.tabTick(context, view)
                                    selectedMoodFilter = if (isSelected) null else mood.value
                                }
                                .border(
                                    1.dp,
                                    if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                    RoundedCornerShape(16.dp)
                                ),
                            color = mood.pillBgColor
                        ) {
                            Text(
                                text = "${mood.emoji} ${mood.label}",
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = mood.pillTextColor
                            )
                        }
                    }
                }

                // Toggles
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                CorkboardHaptics.tabTick(context, view)
                                filterPhotosOnly = !filterPhotosOnly
                            }
                            .border(
                                1.dp,
                                if (filterPhotosOnly) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                RoundedCornerShape(16.dp)
                            ),
                        color = if (filterPhotosOnly) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f) else MaterialTheme.colorScheme.surface
                    ) {
                        Text(
                            text = "📸 Photos Only",
                            modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                CorkboardHaptics.tabTick(context, view)
                                filterFavoritesOnly = !filterFavoritesOnly
                            }
                            .border(
                                1.dp,
                                if (filterFavoritesOnly) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                RoundedCornerShape(16.dp)
                            ),
                        color = if (filterFavoritesOnly) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f) else MaterialTheme.colorScheme.surface
                    ) {
                        Text(
                            text = "❤️ Favorites",
                            modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
fun SummaryStatsCard(
    postsCount: Int,
    photosCount: Int,
    moodsCount: Int,
    modifier: Modifier = Modifier,
    isCompact: Boolean = rememberWindowAdaptiveInfo().isShortScreen
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(if (isCompact) 16.dp else 24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
    ) {
        if (isCompact) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CompactStatItem(count = postsCount, label = "POSTS")
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(16.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                )
                CompactStatItem(count = photosCount, label = "PHOTOS")
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(16.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                )
                CompactStatItem(count = moodsCount, label = "MOODS")
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .padding(vertical = 18.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatColumn(count = postsCount, label = "POSTS", modifier = Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(28.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                )
                StatColumn(count = photosCount, label = "PHOTOS", modifier = Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(28.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                )
                StatColumn(count = moodsCount, label = "MOODS", modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun CompactStatItem(
    count: Int,
    label: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(
            text = count.toString(),
            fontFamily = RacingSansOneFontFamily,
            fontSize = 18.sp,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            letterSpacing = 0.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
        )
    }
}

@Composable
fun StatColumn(
    count: Int,
    label: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = count.toString(),
            fontFamily = RacingSansOneFontFamily,
            fontSize = 32.sp,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
        )
    }
}

@Composable
private fun StatsPeekBackdrop(
    postsCount: Int,
    moodsCount: Int,
    pullProgress: Float,
    isReady: Boolean,
    topPadding: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier
) {
    val scale = 0.93f + (pullProgress * 0.07f)
    val contentAlpha = (0.35f + pullProgress * 0.65f).coerceIn(0f, 1f)
    val accentColor = if (isReady) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column(
        modifier = modifier
            .padding(top = topPadding + 8.dp, start = 16.dp, end = 16.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = contentAlpha
            },
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Mini Stats Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.PieChart,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Stats & Insights",
                    fontFamily = RacingSansOneFontFamily,
                    fontSize = 20.sp,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            Text(
                text = if (isReady) "OPENING ✨" else "KEEP PULLING",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.9.sp,
                color = accentColor
            )
        }

        // Preloader preview cards hinting at Mood Breakdown & Year in Pixels underneath
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                border = BorderStroke(
                    1.dp,
                    if (isReady) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                    }
                )
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "MOOD BREAKDOWN",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        letterSpacing = 0.8.sp
                    )
                    Text(
                        text = "$moodsCount moods logged",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.75f)
                            .height(8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f))
                    )
                }
            }

            Surface(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                border = BorderStroke(
                    1.dp,
                    if (isReady) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                    }
                )
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "YEAR IN PIXELS",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        letterSpacing = 0.8.sp
                    )
                    Text(
                        text = "$postsCount memories",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        repeat(6) { idx ->
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(
                                        MaterialTheme.colorScheme.primary.copy(
                                            alpha = if (idx % 2 == 0) 0.55f else 0.22f
                                        )
                                    )
                            )
                        }
                    }
                }
            }
        }
    }
}

@Immutable
sealed interface FeedListItem {
    @Immutable
    data class EntryItem(val entry: Entry) : FeedListItem
    @Immutable
    data class AdItem(val adId: String) : FeedListItem
}

