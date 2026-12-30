package com.corkboard.app.ui.feed

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.corkboard.app.data.model.CustomMood
import com.corkboard.app.data.model.Entry
import com.corkboard.app.data.model.Mood
import com.corkboard.app.data.model.MoodUtils
import com.corkboard.app.theme.RacingSansOneFontFamily
import com.corkboard.app.ui.components.NativeAdCard
import com.corkboard.app.ui.components.SkeletonEntryCard
import com.corkboard.app.ui.components.SwoopInContainer
import com.corkboard.app.util.CorkboardHaptics
import com.corkboard.app.util.rememberWindowAdaptiveInfo
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val SHEET_SPRING_SPEC = spring<Float>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = Spring.StiffnessMediumLow
)

private val DETACHED_SHEET_SHAPE = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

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
    isStatsOpen: Boolean = false,
    onOpenStats: () -> Unit = {},
    statsBackdrop: @Composable () -> Unit = {}
) {
    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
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
            filteredEntries.map { FeedListItem.EntryItem(it) }.toImmutableList()
        } else {
            val items = ArrayList<FeedListItem>(filteredEntries.size + filteredEntries.size / 5)
            val adInterval = 5
            filteredEntries.forEachIndexed { index, entry ->
                items.add(FeedListItem.EntryItem(entry))
                // Insert a native ad card every 5 entries (after index 4, 9, 14, ...) if more entries follow
                if ((index + 1) % adInterval == 0 && index + 1 < filteredEntries.size) {
                    val adNumber = (index + 1) / adInterval
                    items.add(FeedListItem.AdItem("ad_$adNumber"))
                }
            }
            items.toImmutableList()
        }
    }

    val (totalPosts, totalPhotos, totalMoods) = remember(entries) {
        var photos = 0
        val distinctMoods = HashSet<String>()
        for (entry in entries) {
            if (!entry.image.isNullOrBlank()) photos++
            entry.mood?.let { distinctMoods.add(it) }
        }
        Triple(entries.size, photos, distinctMoods.size)
    }

    val activeFiltersCount = (if (selectedMoodFilter != null) 1 else 0) +
            (if (filterPhotosOnly) 1 else 0) +
            (if (filterFavoritesOnly) 1 else 0)

    val pullThresholdPx = with(density) { 104.dp.toPx() }
    val maxPullPx = with(density) { 260.dp.toPx() }
    val detachedShadowPx = with(density) { 14.dp.toPx() }
    val backgroundColor = MaterialTheme.colorScheme.background

    var containerHeightPx by remember { mutableFloatStateOf(0f) }
    val sheetOffsetAnim = remember { Animatable(0f) }
    val latestIsStatsOpen by rememberUpdatedState(isStatsOpen)
    val latestOnOpenStats by rememberUpdatedState(onOpenStats)

    // Animate feed sheet open/closed smoothly without causing per-frame recompositions
    LaunchedEffect(isStatsOpen, containerHeightPx) {
        if (containerHeightPx <= 0f) return@LaunchedEffect
        val target = if (isStatsOpen) containerHeightPx else 0f
        if (sheetOffsetAnim.value != target) {
            sheetOffsetAnim.animateTo(
                targetValue = target,
                animationSpec = SHEET_SPRING_SPEC
            )
        }
    }

    // Track haptic thresholds as plain variables (no Compose state / zero recompositions)
    val pullState = remember {
        object {
            var crossedMidpoint = false
            var crossedThreshold = false
        }
    }

    val pullStatsNestedScroll = remember(listState, pullThresholdPx, maxPullPx, coroutineScope, context, view) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val currentPull = sheetOffsetAnim.value
                if (!latestIsStatsOpen && source == NestedScrollSource.UserInput && currentPull > 0f && available.y < 0f) {
                    val consumedY = available.y.coerceAtLeast(-currentPull)
                    val nextPull = (currentPull + consumedY).coerceAtLeast(0f)
                    if (nextPull < pullThresholdPx) {
                        pullState.crossedThreshold = false
                    }
                    if (nextPull < pullThresholdPx * 0.45f) {
                        pullState.crossedMidpoint = false
                    }
                    coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
                        sheetOffsetAnim.snapTo(nextPull)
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
                if (!latestIsStatsOpen && source == NestedScrollSource.UserInput && atTop && available.y > 0f) {
                    val nextPull = (sheetOffsetAnim.value + available.y * 0.68f).coerceIn(0f, maxPullPx)
                    if (!pullState.crossedMidpoint && nextPull >= pullThresholdPx * 0.45f) {
                        pullState.crossedMidpoint = true
                        CorkboardHaptics.sliceTick(context, view)
                    }
                    if (!pullState.crossedThreshold && nextPull >= pullThresholdPx) {
                        pullState.crossedThreshold = true
                        CorkboardHaptics.pullThresholdClick(context, view)
                    }
                    coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
                        sheetOffsetAnim.snapTo(nextPull)
                    }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (latestIsStatsOpen) return Velocity.Zero
                val currentPull = sheetOffsetAnim.value
                if (currentPull >= pullThresholdPx) {
                    pullState.crossedMidpoint = false
                    pullState.crossedThreshold = false
                    CorkboardHaptics.statsDrawerSnap(context, view)
                    latestOnOpenStats()
                    return available
                }
                if (currentPull > 0f) {
                    pullState.crossedMidpoint = false
                    pullState.crossedThreshold = false
                    coroutineScope.launch {
                        sheetOffsetAnim.animateTo(0f, SHEET_SPRING_SPEC)
                    }
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (!latestIsStatsOpen && sheetOffsetAnim.value > 0f) {
                    pullState.crossedMidpoint = false
                    pullState.crossedThreshold = false
                    coroutineScope.launch {
                        sheetOffsetAnim.animateTo(0f, SHEET_SPRING_SPEC)
                    }
                }
                return Velocity.Zero
            }
        }
    }

    // Only flips twice (on pull start & on full close), so dragging/animating triggers zero recompositions
    val showBackdrop by remember {
        derivedStateOf { latestIsStatsOpen || sheetOffsetAnim.value > 0.5f }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundColor)
            .clipToBounds()
            .onSizeChanged { size ->
                val nextHeight = size.height.toFloat()
                if (nextHeight > 0f && nextHeight != containerHeightPx) {
                    containerHeightPx = nextHeight
                }
            }
    ) {
        // The real live StatsScreen sits directly underneath the Feed for a seamless zero-cut reveal.
        // Scale & alpha are applied strictly in the GPU Draw phase (zero per-frame recompositions).
        if (showBackdrop) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val offset = sheetOffsetAnim.value
                        val reveal = (offset / pullThresholdPx).coerceIn(0f, 1f)
                        val s = if (latestIsStatsOpen) 1f else 0.96f + (reveal * 0.04f)
                        scaleX = s
                        scaleY = s
                        alpha = if (latestIsStatsOpen) 1f else (0.55f + reveal * 0.45f).coerceIn(0f, 1f)
                    }
            ) {
                statsBackdrop()
            }
        }

        // The entire Feed surface glides smoothly downward to uncover StatsScreen underneath.
        // Kept composed while Stats is open so closing Stats slides back instantaneously with zero re-layout jank.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val offset = sheetOffsetAnim.value
                    val maxH = containerHeightPx
                    translationY = offset
                    val isHidden = maxH > 0f && offset >= maxH - 0.5f
                    alpha = if (isHidden) 0f else 1f
                    val isDetached = offset > 0.5f && !isHidden
                    if (isDetached) {
                        clip = true
                        shape = DETACHED_SHEET_SHAPE
                        shadowElevation = detachedShadowPx
                    } else {
                        clip = false
                        shadowElevation = 0f
                    }
                }
                .background(backgroundColor)
                .nestedScroll(pullStatsNestedScroll)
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
                        val entry = item.entry
                        val onEdit = remember(entry, onEditEntry) { { onEditEntry(entry) } }
                        val onToggleFav = remember(entry, onToggleFavorite) { { onToggleFavorite(entry) } }
                        val onDelete = remember(entry, onDeleteEntry) { { onDeleteEntry(entry) } }
                        if (!hasAnimatedEntrance && index < 6) {
                            SwoopInContainer(
                                index = index,
                                enabled = true
                            ) {
                                EntryCard(
                                    entry = entry,
                                    onEdit = onEdit,
                                    onToggleFavorite = onToggleFav,
                                    onDelete = onDelete,
                                    onImageClick = onImageClick,
                                    customMoods = customMoods
                                )
                            }
                        } else {
                            EntryCard(
                                entry = entry,
                                onEdit = onEdit,
                                onToggleFavorite = onToggleFav,
                                onDelete = onDelete,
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

@Immutable
sealed interface FeedListItem {
    @Immutable
    data class EntryItem(val entry: Entry) : FeedListItem
    @Immutable
    data class AdItem(val adId: String) : FeedListItem
}

