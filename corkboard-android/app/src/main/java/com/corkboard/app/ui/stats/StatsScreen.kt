package com.corkboard.app.ui.stats

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.corkboard.app.data.model.CustomMood
import com.corkboard.app.data.model.Entry
import com.corkboard.app.theme.RacingSansOneFontFamily
import com.corkboard.app.ui.components.AdBannerView
import com.corkboard.app.util.CorkboardHaptics
import com.corkboard.app.util.rememberWindowAdaptiveInfo
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableMap
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

private val MONTH_LETTERS = listOf("J", "F", "M", "A", "M", "J", "J", "A", "S", "O", "N", "D")

@Immutable
private data class YearlyStatsSnapshot(
    val moodCounts: ImmutableMap<String, Int>,
    val latestEntryByDayKey: ImmutableMap<Int, Entry>
)

@Composable
fun StatsScreen(
    entries: ImmutableList<Entry>,
    modifier: Modifier = Modifier,
    customMoods: ImmutableList<CustomMood> = persistentListOf(),
    contentPadding: PaddingValues = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
    isAdFree: Boolean = false,
    listState: LazyListState = rememberLazyListState(),
    isExpanded: Boolean = true
) {
    val context = LocalContext.current
    val view = LocalView.current
    val adaptiveInfo = rememberWindowAdaptiveInfo()
    val isShort = adaptiveInfo.isShortScreen
    val isTablet = adaptiveInfo.isTablet

    var selectedYear by remember { mutableIntStateOf(LocalDate.now().year) }

    // Single-pass aggregation for the selected year (avoids repeated Instant/ZoneId/LocalDate allocations)
    val yearStats = remember(entries, selectedYear) {
        val zoneId = ZoneId.systemDefault()
        val counts = LinkedHashMap<String, Int>()
        val latestByDayKey = HashMap<Int, Entry>()

        for (entry in entries) {
            val date = entry.createdAt?.toDate()?.toInstant()?.atZone(zoneId)?.toLocalDate() ?: continue
            if (date.year != selectedYear) continue

            entry.mood?.let { m ->
                counts[m] = (counts[m] ?: 0) + 1
            }
            // Entries are ordered descending; last write preserves oldest entry for that day
            val dayKey = (date.monthValue - 1) * 32 + date.dayOfMonth
            latestByDayKey[dayKey] = entry
        }

        YearlyStatsSnapshot(
            moodCounts = counts.toImmutableMap(),
            latestEntryByDayKey = latestByDayKey.toImmutableMap()
        )
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(if (isShort) 10.dp else 16.dp)
    ) {
        if (isTablet) {
            item(key = "tablet_dashboard_row", contentType = "tablet_dashboard") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier.weight(0.44f),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        YearSelectorCard(
                            selectedYear = selectedYear,
                            onPrevYear = {
                                CorkboardHaptics.tabTick(context, view)
                                selectedYear--
                            },
                            onNextYear = {
                                CorkboardHaptics.tabTick(context, view)
                                selectedYear++
                            },
                            isCompact = isShort
                        )
                        MoodDonutChartCard(
                            moodCounts = yearStats.moodCounts,
                            customMoods = customMoods,
                            isCompact = isShort,
                            animateEntrance = isExpanded
                        )
                    }

                    Column(
                        modifier = Modifier.weight(0.56f),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        YearInPixelsCard(
                            selectedYear = selectedYear,
                            latestEntryByDayKey = yearStats.latestEntryByDayKey,
                            customMoods = customMoods,
                            isCompact = isShort
                        )
                    }
                }
            }
        } else {
            item(key = "year_selector", contentType = "year_selector") {
                YearSelectorCard(
                    selectedYear = selectedYear,
                    onPrevYear = {
                        CorkboardHaptics.tabTick(context, view)
                        selectedYear--
                    },
                    onNextYear = {
                        CorkboardHaptics.tabTick(context, view)
                        selectedYear++
                    },
                    isCompact = isShort
                )
            }

            item(key = "mood_donut_chart", contentType = "mood_donut_chart") {
                MoodDonutChartCard(
                    moodCounts = yearStats.moodCounts,
                    customMoods = customMoods,
                    isCompact = isShort,
                    animateEntrance = isExpanded
                )
            }

            item(key = "year_in_pixels", contentType = "year_in_pixels") {
                YearInPixelsCard(
                    selectedYear = selectedYear,
                    latestEntryByDayKey = yearStats.latestEntryByDayKey,
                    customMoods = customMoods,
                    isCompact = isShort
                )
            }
        }
    }
}

@Composable
fun YearSelectorCard(
    selectedYear: Int,
    onPrevYear: () -> Unit,
    onNextYear: () -> Unit,
    isCompact: Boolean,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(if (isCompact) 16.dp else 24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = if (isCompact) 6.dp else 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onPrevYear) {
                Icon(
                    imageVector = Icons.Default.ChevronLeft,
                    contentDescription = "Previous Year",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedContent(
                targetState = selectedYear,
                transitionSpec = {
                    if (targetState > initialState) {
                        (slideInVertically { height -> height } + fadeIn()).togetherWith(
                            slideOutVertically { height -> -height } + fadeOut()
                        )
                    } else {
                        (slideInVertically { height -> -height } + fadeIn()).togetherWith(
                            slideOutVertically { height -> height } + fadeOut()
                        )
                    }.using(SizeTransform(clip = false))
                },
                label = "YearSlide"
            ) { year ->
                Text(
                    text = year.toString(),
                    fontFamily = RacingSansOneFontFamily,
                    fontSize = if (isCompact) 24.sp else 32.sp,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            IconButton(onClick = onNextYear) {
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = "Next Year",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun MoodDonutChartCard(
    moodCounts: ImmutableMap<String, Int>,
    customMoods: ImmutableList<CustomMood>,
    isCompact: Boolean,
    modifier: Modifier = Modifier,
    animateEntrance: Boolean = true
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(if (isCompact) 16.dp else 24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(if (isCompact) 14.dp else 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (isCompact) 10.dp else 16.dp)
        ) {
            Text(
                text = "Mood Distribution",
                style = if (isCompact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )

            MoodDonutChart(
                moodCounts = moodCounts,
                customMoods = customMoods,
                animateEntrance = animateEntrance
            )
        }
    }
}

/**
 * Renders the 31x12 Year-in-Pixels grid with a single GPU Canvas draw pass instead of ~750
 * nested Box/Row Composable nodes, making tab switches and year transitions instantaneous.
 */
@Composable
fun YearInPixelsCard(
    selectedYear: Int,
    latestEntryByDayKey: ImmutableMap<Int, Entry>,
    customMoods: ImmutableList<CustomMood>,
    isCompact: Boolean,
    modifier: Modifier = Modifier
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val emptyDotColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)

    // Precompute flat 31x12 dot color matrix once per year / entries / theme change (zero LocalDate allocations)
    val pixelColors = remember(selectedYear, latestEntryByDayKey, customMoods, primaryColor, emptyDotColor) {
        val monthLengths = IntArray(12) { m -> YearMonth.of(selectedYear, m + 1).lengthOfMonth() }
        Array<Color?>(31 * 12) { idx ->
            val dayIndex = idx / 12
            val monthIndex = idx % 12
            val day = dayIndex + 1
            if (day > monthLengths[monthIndex]) {
                null
            } else {
                val entry = latestEntryByDayKey[monthIndex * 32 + day]
                if (entry == null) {
                    emptyDotColor
                } else {
                    entry.getMoodInfo(customMoods)?.chartColor ?: primaryColor
                }
            }
        }
    }

    val rowHeight = 14.dp
    val rowSpacing = 8.dp
    val totalGridHeight = (rowHeight * 31) + (rowSpacing * 30)

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(if (isCompact) 16.dp else 24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(if (isCompact) 12.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Year in Pixels",
                style = if (isCompact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )

            // Month Headers: J F M A M J J A S O N D
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(modifier = Modifier.width(24.dp))
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    MONTH_LETTERS.forEach { letter ->
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = letter,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                            )
                        }
                    }
                }
            }

            // Day labels (left column) + single Canvas rendering all 365 day dots (right)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(totalGridHeight),
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.width(24.dp),
                    verticalArrangement = Arrangement.spacedBy(rowSpacing)
                ) {
                    for (day in 1..31) {
                        Box(
                            modifier = Modifier
                                .width(24.dp)
                                .height(rowHeight),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                text = day.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            )
                        }
                    }
                }

                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .height(totalGridHeight)
                ) {
                    val colWidth = size.width / 12f
                    val rowHeightPx = rowHeight.toPx()
                    val rowStepPx = rowHeightPx + rowSpacing.toPx()
                    val dotRadius = 5.5.dp.toPx()

                    for (dayIndex in 0 until 31) {
                        val cy = dayIndex * rowStepPx + (rowHeightPx / 2f)
                        val rowOffset = dayIndex * 12
                        for (monthIndex in 0 until 12) {
                            val dotColor = pixelColors[rowOffset + monthIndex] ?: continue
                            val cx = (monthIndex + 0.5f) * colWidth
                            drawCircle(
                                color = dotColor,
                                radius = dotRadius,
                                center = Offset(cx, cy)
                            )
                        }
                    }
                }
            }
        }
    }
}
