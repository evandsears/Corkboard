package com.corkboard.app.ui.main

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.corkboard.app.data.model.Entry
import com.corkboard.app.ui.board.BoardScreen
import com.corkboard.app.ui.components.AdBannerView
import com.corkboard.app.ui.components.AppHeader
import com.corkboard.app.ui.components.ComposeBottomSheet
import com.corkboard.app.ui.components.DeleteConfirmDialog
import com.corkboard.app.ui.components.GalleryDetailCardDialog
import com.corkboard.app.ui.components.ImageViewerDialog
import com.corkboard.app.ui.components.RateAppBottomSheet
import com.corkboard.app.ui.components.SettingsDialog
import com.corkboard.app.ui.components.WhatsNewDialog
import com.corkboard.app.ui.components.WhatsNewPreferences
import com.corkboard.app.ui.feed.FeedScreen
import com.corkboard.app.ui.gallery.GalleryScreen
import com.corkboard.app.ui.stats.StatsScreen
import com.corkboard.app.util.CorkboardHaptics
import com.corkboard.app.util.RateAppManager
import com.corkboard.app.util.rememberWindowAdaptiveInfo
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi
import dev.chrisbanes.haze.materials.HazeMaterials
import kotlinx.coroutines.launch

private enum class MainTab(
    val index: Int,
    val label: String,
    val icon: ImageVector
) {
    GALLERY(0, "Gallery", Icons.Outlined.Collections),
    HOME(1, "Home", Icons.Outlined.ViewAgenda),
    BOARD(2, "Board", Icons.Outlined.PushPin)
}

@Composable
fun MainScreen(
    viewModel: MainViewModel = viewModel(),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val coroutineScope = rememberCoroutineScope()
    val hazeState = remember { HazeState() }
    val adaptiveInfo = rememberWindowAdaptiveInfo()
    var headerHeightPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val headerHeightDp = with(density) { headerHeightPx.toDp() }

    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val isDemoMode by viewModel.isDemoMode.collectAsStateWithLifecycle()
    val entries by viewModel.entries.collectAsStateWithLifecycle()
    val isLoadingEntries by viewModel.isLoadingEntries.collectAsStateWithLifecycle()
    val customMoods by viewModel.customMoods.collectAsStateWithLifecycle()
    val isAdFree by viewModel.isAdFree.collectAsStateWithLifecycle()
    val removeAdsPrice by viewModel.removeAdsPrice.collectAsStateWithLifecycle()

    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val isComposeOpen by viewModel.isComposeOpen.collectAsStateWithLifecycle()
    val editingEntry by viewModel.editingEntry.collectAsStateWithLifecycle()
    val isSettingsOpen by viewModel.isSettingsOpen.collectAsStateWithLifecycle()
    val isWhatsNewOpen by viewModel.isWhatsNewOpen.collectAsStateWithLifecycle()
    val fullScreenImageUrl by viewModel.fullScreenImageUrl.collectAsStateWithLifecycle()
    val selectedGalleryEntry by viewModel.selectedGalleryEntry.collectAsStateWithLifecycle()
    val entryToDelete by viewModel.entryToDelete.collectAsStateWithLifecycle()
    val isRatePromptOpen by viewModel.isRatePromptOpen.collectAsStateWithLifecycle()

    var isStatsDrawerOpen by remember { mutableStateOf(false) }
    var boardShuffleTrigger by remember { mutableIntStateOf(0) }

    // Show playful "What's New" walkthrough once on first launch of this update
    LaunchedEffect(Unit) {
        if (!WhatsNewPreferences.hasSeenUpdateWalkthrough(context)) {
            viewModel.isWhatsNewOpen.value = true
        }
    }

    BackHandler(enabled = isStatsDrawerOpen) {
        isStatsDrawerOpen = false
    }

    val safeSelectedTab = selectedTab.coerceIn(0, MainTab.entries.lastIndex)
    val pagerState = rememberPagerState(
        initialPage = safeSelectedTab,
        pageCount = { MainTab.entries.size }
    )

    val feedGridState = rememberLazyStaggeredGridState()
    val galleryGridState = rememberLazyGridState()
    val statsListState = rememberLazyListState()

    // Sync pager settled page with ViewModel & trigger haptic feedback on swipe
    LaunchedEffect(pagerState.settledPage) {
        if (viewModel.selectedTab.value != pagerState.settledPage) {
            CorkboardHaptics.tabTick(context, view)
            viewModel.selectedTab.value = pagerState.settledPage
        }
    }

    // Sync external selectedTab changes to pager
    LaunchedEffect(safeSelectedTab) {
        if (pagerState.currentPage != safeSelectedTab && !pagerState.isScrollInProgress) {
            pagerState.scrollToPage(safeSelectedTab)
        }
    }

    // Stable remembered callbacks to avoid unnecessary recomposition of child tabs
    val onOpenCompose = remember(viewModel, context, view) {
        {
            CorkboardHaptics.fabClick(context, view)
            viewModel.editingEntry.value = null
            viewModel.isComposeOpen.value = true
        }
    }
    val onShuffleBoard = remember(context, view) {
        {
            CorkboardHaptics.tabTick(context, view)
            boardShuffleTrigger += 1
        }
    }
    val onEditEntry = remember(viewModel) {
        { entry: Entry ->
            viewModel.editingEntry.value = entry
            viewModel.isComposeOpen.value = true
        }
    }
    val onToggleFavorite = remember(viewModel) { viewModel::toggleFavorite }
    val onDeleteEntry = remember(viewModel) {
        { entry: Entry -> viewModel.entryToDelete.value = entry }
    }
    val onImageClick = remember(viewModel) {
        { url: String -> viewModel.fullScreenImageUrl.value = url }
    }
    val onGalleryEntryClick = remember(viewModel) {
        { entry: Entry -> viewModel.selectedGalleryEntry.value = entry }
    }
    val onEntranceAnimationFinished = remember(viewModel) {
        { viewModel.hasAnimatedFeedCards = true }
    }
    val onOpenStats = remember {
        { isStatsDrawerOpen = true }
    }
    val onSelectTab: (Int) -> Unit = remember(
        viewModel,
        coroutineScope,
        pagerState,
        context,
        view,
        feedGridState,
        galleryGridState
    ) {
        { tabIndex: Int ->
            if (isStatsDrawerOpen) {
                isStatsDrawerOpen = false
            }
            if (pagerState.targetPage != tabIndex) {
                CorkboardHaptics.tabTick(context, view)
                viewModel.selectedTab.value = tabIndex
                coroutineScope.launch {
                    pagerState.animateScrollToPage(tabIndex)
                }
            } else {
                val isScrolled = when (tabIndex) {
                    MainTab.HOME.index -> feedGridState.firstVisibleItemIndex > 0 || feedGridState.firstVisibleItemScrollOffset > 0
                    MainTab.GALLERY.index -> galleryGridState.firstVisibleItemIndex > 0 || galleryGridState.firstVisibleItemScrollOffset > 0
                    else -> false
                }
                if (isScrolled) {
                    CorkboardHaptics.tabTick(context, view)
                    coroutineScope.launch {
                        when (tabIndex) {
                            MainTab.HOME.index -> feedGridState.animateScrollToItem(0)
                            MainTab.GALLERY.index -> galleryGridState.animateScrollToItem(0)
                        }
                    }
                }
            }
        }
    }

    val isShort = adaptiveInfo.isShortScreen
    val isTablet = adaptiveInfo.isTablet

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (!isTablet) {
                CorkboardBottomBar(
                    pagerState = pagerState,
                    hazeState = hazeState,
                    isShort = isShort,
                    isAdFree = isAdFree,
                    onSelectTab = onSelectTab
                )
            }
        },
        floatingActionButton = {
            if (!isTablet) {
                CorkboardMainFab(
                    pagerState = pagerState,
                    isStatsDrawerOpen = isStatsDrawerOpen,
                    isShort = isShort,
                    onOpenCompose = onOpenCompose,
                    onShuffleBoard = onShuffleBoard
                )
            }
        }
    ) { innerPadding ->
        val screenPadding = PaddingValues(
            start = if (isTablet) 24.dp else if (isShort) 12.dp else 16.dp,
            end = if (isTablet) 24.dp else if (isShort) 12.dp else 16.dp,
            top = if (headerHeightDp > 0.dp) headerHeightDp + (if (isShort) 4.dp else 8.dp) else (if (isShort) 80.dp else 116.dp),
            bottom = if (isTablet) innerPadding.calculateBottomPadding() + 24.dp else innerPadding.calculateBottomPadding() + (if (isShort) 54.dp else 80.dp)
        )

        Row(modifier = Modifier.fillMaxSize()) {
            if (isTablet) {
                CorkboardNavigationRail(
                    pagerState = pagerState,
                    isStatsDrawerOpen = isStatsDrawerOpen,
                    hazeState = hazeState,
                    onOpenCompose = onOpenCompose,
                    onShuffleBoard = onShuffleBoard,
                    onSelectTab = onSelectTab
                )

                VerticalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .hazeSource(state = hazeState)
                ) {
                    val isPagerScrollEnabled by remember(pagerState, isStatsDrawerOpen) {
                        derivedStateOf { pagerState.currentPage != MainTab.BOARD.index && !isStatsDrawerOpen }
                    }
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                        userScrollEnabled = isPagerScrollEnabled,
                        beyondViewportPageCount = 1,
                        key = { it }
                    ) { page ->
                        when (page) {
                            MainTab.GALLERY.index -> GalleryScreen(
                                entries = entries,
                                onEntryClick = onGalleryEntryClick,
                                contentPadding = screenPadding,
                                isAdFree = isAdFree,
                                gridState = galleryGridState
                            )
                            MainTab.HOME.index -> {
                                val statsDrawerPadding = remember(isTablet, isShort, headerHeightDp, innerPadding) {
                                    PaddingValues(
                                        start = if (isTablet) 24.dp else if (isShort) 12.dp else 16.dp,
                                        end = if (isTablet) 24.dp else if (isShort) 12.dp else 16.dp,
                                        top = (if (headerHeightDp > 0.dp) headerHeightDp else if (isShort) 76.dp else 108.dp) + 46.dp,
                                        bottom = if (isTablet) innerPadding.calculateBottomPadding() + 24.dp else innerPadding.calculateBottomPadding() + (if (isShort) 54.dp else 80.dp)
                                    )
                                }
                                FeedScreen(
                                    entries = entries,
                                    isLoading = isLoadingEntries,
                                    onEditEntry = onEditEntry,
                                    onToggleFavorite = onToggleFavorite,
                                    onDeleteEntry = onDeleteEntry,
                                    onImageClick = onImageClick,
                                    customMoods = customMoods,
                                    contentPadding = screenPadding,
                                    hasAnimatedEntrance = viewModel.hasAnimatedFeedCards,
                                    onEntranceAnimationFinished = onEntranceAnimationFinished,
                                    isAdFree = isAdFree,
                                    listState = feedGridState,
                                    isStatsOpen = isStatsDrawerOpen,
                                    onOpenStats = onOpenStats,
                                    statsBackdrop = {
                                        Box(modifier = Modifier.fillMaxSize()) {
                                            StatsScreen(
                                                entries = entries,
                                                customMoods = customMoods,
                                                contentPadding = statsDrawerPadding,
                                                isAdFree = isAdFree,
                                                listState = statsListState,
                                                isExpanded = isStatsDrawerOpen
                                            )

                                            // Floating "Back to Feed" pill tucked neatly below the frosted header
                                            Surface(
                                                shape = RoundedCornerShape(50),
                                                color = MaterialTheme.colorScheme.surface,
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant),
                                                shadowElevation = 4.dp,
                                                modifier = Modifier
                                                    .align(Alignment.TopCenter)
                                                    .padding(
                                                        top = (if (headerHeightDp > 0.dp) headerHeightDp else if (isShort) 76.dp else 108.dp) + 6.dp
                                                    )
                                                    .clip(RoundedCornerShape(50))
                                                    .clickable {
                                                        CorkboardHaptics.statsDrawerSnap(context, view)
                                                        isStatsDrawerOpen = false
                                                    }
                                                    .pointerInput(Unit) {
                                                        detectVerticalDragGestures { _, dragAmount ->
                                                            if (dragAmount < -18f) {
                                                                CorkboardHaptics.statsDrawerSnap(context, view)
                                                                isStatsDrawerOpen = false
                                                            }
                                                        }
                                                    }
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.KeyboardArrowUp,
                                                        contentDescription = "Back to Feed",
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                    Text(
                                                        text = "Back to Feed",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                }
                                            }
                                        }
                                    }
                                )
                            }
                            MainTab.BOARD.index -> BoardScreen(
                                entries = entries,
                                isLoading = isLoadingEntries,
                                onEntryClick = onGalleryEntryClick,
                                customMoods = customMoods,
                                shuffleTrigger = boardShuffleTrigger
                            )
                        }
                    }
                }

                AppHeader(
                    userPhotoUrl = if (isDemoMode && currentUser == null) "☕" else currentUser?.photoUrl?.toString(),
                    onSettingsClick = remember(viewModel) { { viewModel.isSettingsOpen.value = true } },
                    hazeState = hazeState,
                    isCompact = isShort,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .onSizeChanged { headerHeightPx = it.height }
                )
            }
        }
    }

    // Compose Sheet Dialog
    if (isComposeOpen) {
        ComposeBottomSheet(
            entryToEdit = editingEntry,
            customMoods = customMoods,
            onAddCustomMood = { label, emoji, colorHex ->
                viewModel.addCustomMood(label, emoji, colorHex)
            },
            onDeleteCustomMood = { viewModel.deleteCustomMood(it) },
            onDismiss = {
                viewModel.isComposeOpen.value = false
                viewModel.editingEntry.value = null
            },
            onSave = { content, mood, image, onError ->
                viewModel.saveEntry(content, mood, image, onError)
            }
        )
    }

    // Settings Modal
    if (isSettingsOpen) {
        val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
        val isDynamicColor by viewModel.isDynamicColorEnabled.collectAsStateWithLifecycle()
        val reminderMode by viewModel.reminderMode.collectAsStateWithLifecycle()
        val reminderHour by viewModel.reminderHour.collectAsStateWithLifecycle()
        val reminderMinute by viewModel.reminderMinute.collectAsStateWithLifecycle()

        SettingsDialog(
            userEmail = if (isDemoMode && currentUser == null) "Guest Explorer ✨" else currentUser?.email,
            userPhotoUrl = if (isDemoMode && currentUser == null) "☕" else currentUser?.photoUrl?.toString(),
            onAvatarChange = { viewModel.updateAvatar(it) },
            onExportData = { viewModel.exportData() },
            onImportData = { viewModel.importData(it) },
            onDeleteAllData = { viewModel.deleteAllData() },
            onSignOut = {
                viewModel.isSettingsOpen.value = false
                viewModel.signOut()
            },
            onDismiss = { viewModel.isSettingsOpen.value = false },
            customMoods = customMoods,
            onDeleteCustomMood = { viewModel.deleteCustomMood(it) },
            isAdFree = isAdFree,
            isDemoMode = isDemoMode,
            onLoadSamplePosts = { viewModel.loadSamplePosts() },
            removeAdsPrice = removeAdsPrice,
            onRemoveAdsClick = {
                (context as? Activity)?.let { activity ->
                    viewModel.buyRemoveAds(activity)
                }
            },
            onRestorePurchases = {
                (context as? Activity)?.let { activity ->
                    viewModel.restorePurchases(activity)
                }
            },
            themeMode = themeMode,
            onThemeModeChange = { viewModel.setThemeMode(it) },
            isDynamicColorEnabled = isDynamicColor,
            onDynamicColorChange = { viewModel.setDynamicColorEnabled(it) },
            reminderMode = reminderMode,
            onReminderModeChange = { viewModel.setReminderMode(it) },
            reminderHour = reminderHour,
            reminderMinute = reminderMinute,
            onReminderTimeChange = { hour, minute -> viewModel.setReminderTime(hour, minute) },
            onReplayWhatsNew = {
                viewModel.isSettingsOpen.value = false
                viewModel.isWhatsNewOpen.value = true
            }
        )
    }

    // Playful "What's New" Update Walkthrough
    if (isWhatsNewOpen) {
        WhatsNewDialog(
            onDismiss = {
                WhatsNewPreferences.markUpdateWalkthroughSeen(context)
                viewModel.isWhatsNewOpen.value = false
            }
        )
    }

    // Full-Screen Image Viewer Dialog
    fullScreenImageUrl?.let { imageUrl ->
        ImageViewerDialog(
            imageUrl = imageUrl,
            onDismiss = { viewModel.fullScreenImageUrl.value = null }
        )
    }

    // Material 3 Expressive Gallery Detail Memory Card Dialog
    selectedGalleryEntry?.let { entry ->
        GalleryDetailCardDialog(
            entry = entry,
            customMoods = customMoods,
            onDismiss = { viewModel.selectedGalleryEntry.value = null },
            onToggleFavorite = onToggleFavorite,
            onEdit = onEditEntry
        )
    }

    // Delete Confirmation Dialog
    entryToDelete?.let { entry ->
        DeleteConfirmDialog(
            onConfirm = { viewModel.deleteEntry(entry) },
            onDismiss = { viewModel.entryToDelete.value = null }
        )
    }

    // Rate App Bottom Sheet (Conditioned Randomness)
    if (isRatePromptOpen) {
        RateAppBottomSheet(
            onRateClick = {
                viewModel.isRatePromptOpen.value = false
                RateAppManager.markAsRated(context)
                val activity = context as? Activity
                if (activity != null) {
                    RateAppManager.launchInAppReview(activity)
                } else {
                    RateAppManager.openPlayStore(context)
                }
            },
            onRemindLater = {
                viewModel.isRatePromptOpen.value = false
            },
            onDontAskAgain = {
                viewModel.isRatePromptOpen.value = false
                RateAppManager.markDontAskAgain(context)
            },
            onDismiss = {
                viewModel.isRatePromptOpen.value = false
            }
        )
    }
}

/**
 * Isolated bottom navigation bar reading [PagerState.targetPage] via [derivedStateOf]
 * so swiping between tabs never recomposes [MainScreen] or [HorizontalPager].
 */
@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
private fun CorkboardBottomBar(
    pagerState: PagerState,
    hazeState: HazeState,
    isShort: Boolean,
    isAdFree: Boolean,
    onSelectTab: (Int) -> Unit
) {
    val currentNavTab by remember(pagerState) { derivedStateOf { pagerState.targetPage } }
    val navIconSize = if (isShort) 20.dp else 24.dp
    val showNavLabels = !isShort
    val itemColors = NavigationBarItemDefaults.colors(
        selectedIconColor = MaterialTheme.colorScheme.primary,
        selectedTextColor = MaterialTheme.colorScheme.primary,
        indicatorColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .hazeEffect(state = hazeState, style = HazeMaterials.regular())
            .navigationBarsPadding()
    ) {
        if (!isAdFree) {
            AdBannerView(docked = true)
        }

        NavigationBar(
            modifier = if (isShort) Modifier.height(52.dp) else Modifier,
            containerColor = Color.Transparent,
            tonalElevation = 0.dp,
            windowInsets = WindowInsets(0, 0, 0, 0)
        ) {
            MainTab.entries.forEach { tab ->
                NavigationBarItem(
                    selected = currentNavTab == tab.index,
                    onClick = { onSelectTab(tab.index) },
                    alwaysShowLabel = showNavLabels,
                    icon = {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.label,
                            modifier = Modifier.size(navIconSize)
                        )
                    },
                    label = if (showNavLabels) {
                        { Text(tab.label, fontSize = 10.sp) }
                    } else null,
                    colors = itemColors
                )
            }
        }
    }
}

@Composable
private fun CorkboardMainFab(
    pagerState: PagerState,
    isStatsDrawerOpen: Boolean,
    isShort: Boolean,
    onOpenCompose: () -> Unit,
    onShuffleBoard: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isBoardMode by remember(pagerState, isStatsDrawerOpen) {
        derivedStateOf { pagerState.targetPage == MainTab.BOARD.index && !isStatsDrawerOpen }
    }
    var shuffleSpinTarget by remember { mutableFloatStateOf(0f) }
    val shuffleSpinDeg by animateFloatAsState(
        targetValue = shuffleSpinTarget,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessLow),
        label = "fabShuffleSpin"
    )

    FloatingActionButton(
        onClick = {
            if (isBoardMode) {
                shuffleSpinTarget += 360f
                onShuffleBoard()
            } else {
                onOpenCompose()
            }
        },
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        shape = RoundedCornerShape(if (isShort) 14.dp else 20.dp),
        elevation = FloatingActionButtonDefaults.elevation(
            defaultElevation = if (isShort) 4.dp else 6.dp
        ),
        modifier = modifier.size(if (isShort) 46.dp else 60.dp)
    ) {
        AnimatedContent(
            targetState = isBoardMode,
            transitionSpec = {
                (fadeIn() + scaleIn(initialScale = 0.7f)) togetherWith
                    (fadeOut() + scaleOut(targetScale = 0.7f))
            },
            label = "mainFabIconMorph"
        ) { boardMode ->
            if (boardMode) {
                Icon(
                    imageVector = Icons.Outlined.Shuffle,
                    contentDescription = "Shuffle Board",
                    modifier = Modifier
                        .size(if (isShort) 22.dp else 26.dp)
                        .graphicsLayer { rotationZ = shuffleSpinDeg }
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Add Entry",
                    modifier = Modifier.size(if (isShort) 22.dp else 28.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
private fun CorkboardNavigationRail(
    pagerState: PagerState,
    isStatsDrawerOpen: Boolean,
    hazeState: HazeState,
    onOpenCompose: () -> Unit,
    onShuffleBoard: () -> Unit,
    onSelectTab: (Int) -> Unit
) {
    val currentNavTab by remember(pagerState) { derivedStateOf { pagerState.targetPage } }
    val itemColors = NavigationRailItemDefaults.colors(
        selectedIconColor = MaterialTheme.colorScheme.primary,
        selectedTextColor = MaterialTheme.colorScheme.primary,
        indicatorColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
    )

    NavigationRail(
        modifier = Modifier
            .fillMaxHeight()
            .hazeEffect(state = hazeState, style = HazeMaterials.regular()),
        containerColor = Color.Transparent,
        header = {
            Spacer(modifier = Modifier.height(16.dp))
            CorkboardMainFab(
                pagerState = pagerState,
                isStatsDrawerOpen = isStatsDrawerOpen,
                isShort = false,
                onOpenCompose = onOpenCompose,
                onShuffleBoard = onShuffleBoard,
                modifier = Modifier.size(54.dp)
            )
            Spacer(modifier = Modifier.height(20.dp))
        }
    ) {
        MainTab.entries.forEach { tab ->
            NavigationRailItem(
                selected = currentNavTab == tab.index,
                onClick = { onSelectTab(tab.index) },
                icon = {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.label
                    )
                },
                label = { Text(tab.label, fontSize = 11.sp) },
                colors = itemColors
            )
        }
    }
}
