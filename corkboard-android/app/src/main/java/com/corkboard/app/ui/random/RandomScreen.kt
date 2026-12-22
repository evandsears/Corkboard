package com.corkboard.app.ui.random

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.corkboard.app.data.model.CustomMood
import com.corkboard.app.data.model.Entry
import com.corkboard.app.theme.RacingSansOneFontFamily
import com.corkboard.app.ui.components.AdBannerView
import com.corkboard.app.ui.feed.EntryCard
import com.corkboard.app.util.CorkboardHaptics
import com.corkboard.app.util.rememberWindowAdaptiveInfo
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RandomScreen(
    entries: ImmutableList<Entry>,
    onEditEntry: (Entry) -> Unit,
    onToggleFavorite: (Entry) -> Unit,
    onDeleteEntry: (Entry) -> Unit,
    onImageClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    customMoods: ImmutableList<CustomMood> = persistentListOf(),
    contentPadding: PaddingValues = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
    isAdFree: Boolean = false,
    listState: LazyStaggeredGridState = rememberLazyStaggeredGridState()
) {
    val context = LocalContext.current
    val view = LocalView.current
    val adaptiveInfo = rememberWindowAdaptiveInfo()
    val isShort = adaptiveInfo.isShortScreen

    val coroutineScope = rememberCoroutineScope()
    var isRefreshing by remember { mutableStateOf(false) }
    val pullToRefreshState = rememberPullToRefreshState()
    var shuffledEntries by remember { mutableStateOf<List<Entry>>(emptyList()) }

    // Observe pull distance in snapshotFlow so dragging never recomposes RandomScreen
    LaunchedEffect(pullToRefreshState) {
        var hasFiredThresholdHaptic = false
        snapshotFlow { pullToRefreshState.distanceFraction }.collect { pullFraction ->
            if (pullFraction >= 1.0f && !hasFiredThresholdHaptic && !isRefreshing) {
                hasFiredThresholdHaptic = true
                CorkboardHaptics.tabTick(context, view)
            } else if (pullFraction < 0.2f) {
                hasFiredThresholdHaptic = false
            }
        }
    }

    fun reshuffle() {
        isRefreshing = true
        CorkboardHaptics.tabTick(context, view)
        coroutineScope.launch {
            delay(220)
            if (entries.isNotEmpty()) {
                shuffledEntries = entries.shuffled()
            }
            isRefreshing = false
            CorkboardHaptics.likePop(context, view)
        }
    }

    LaunchedEffect(entries) {
        if (entries.isEmpty()) {
            shuffledEntries = emptyList()
        } else if (shuffledEntries.isEmpty()) {
            shuffledEntries = entries.shuffled()
        } else {
            val entryMap = entries.associateBy { it.id }
            val updated = shuffledEntries.mapNotNull { entryMap[it.id] }
            val existingIds = updated.mapTo(HashSet(updated.size)) { it.id }
            val newlyAdded = entries.filter { it.id !in existingIds }
            shuffledEntries = updated + newlyAdded
        }
    }

    val topPadding = contentPadding.calculateTopPadding()

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = { reshuffle() },
        state = pullToRefreshState,
        modifier = modifier.fillMaxSize(),
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = pullToRefreshState,
                isRefreshing = isRefreshing,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = topPadding)
            )
        }
    ) {
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Adaptive(minSize = 340.dp),
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = contentPadding,
            horizontalArrangement = Arrangement.spacedBy(if (isShort) 12.dp else 18.dp),
            verticalItemSpacing = if (isShort) 12.dp else 18.dp
        ) {
            if (!isAdFree) {
                item(
                    key = "top_random_ad",
                    contentType = "top_banner_ad",
                    span = StaggeredGridItemSpan.FullLine
                ) {
                    AdBannerView()
                }
            }

            item(
                key = "random_header",
                contentType = "random_header",
                span = StaggeredGridItemSpan.FullLine
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Random Memory",
                            fontFamily = RacingSansOneFontFamily,
                            fontSize = if (isShort) 22.sp else 28.sp,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Pull down to shuffle memories 🎲",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    }
                }
            }

            if (shuffledEntries.isEmpty()) {
                item(
                    key = "empty_random_state",
                    contentType = "empty_state",
                    span = StaggeredGridItemSpan.FullLine
                ) {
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
                            Text(text = "🎲", fontSize = 42.sp)
                            Text(
                                text = "No memories yet",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Write your first micro-journal entry to start shuffling memories.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(
                    items = shuffledEntries,
                    key = { it.id },
                    contentType = { "entry_card" }
                ) { entry ->
                    EntryCard(
                        entry = entry,
                        onEdit = { onEditEntry(entry) },
                        onToggleFavorite = {
                            val newFav = entry.favorite != true
                            shuffledEntries = shuffledEntries.map {
                                if (it.id == entry.id) it.copy(favorite = newFav) else it
                            }
                            onToggleFavorite(entry)
                        },
                        onDelete = { onDeleteEntry(entry) },
                        onImageClick = onImageClick,
                        customMoods = customMoods,
                        modifier = Modifier.animateItem()
                    )
                }
            }
        }
    }
}
