package com.corkboard.app.ui.main

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.corkboard.app.theme.CorkboardTheme
import com.corkboard.app.ui.feed.SummaryStatsCard
import org.junit.Rule
import org.junit.Test

/** UI tests for core Corkboard Compose components. */
class MainScreenTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun summaryStatsCard_displaysCountsAndLabels() {
        composeTestRule.setContent {
            CorkboardTheme {
                SummaryStatsCard(
                    postsCount = 12,
                    photosCount = 4,
                    moodsCount = 5,
                    isCompact = false
                )
            }
        }

        composeTestRule.onNodeWithText("12").assertExists()
        composeTestRule.onNodeWithText("POSTS").assertExists()
        composeTestRule.onNodeWithText("4").assertExists()
        composeTestRule.onNodeWithText("PHOTOS").assertExists()
        composeTestRule.onNodeWithText("5").assertExists()
        composeTestRule.onNodeWithText("MOODS").assertExists()
    }
}
