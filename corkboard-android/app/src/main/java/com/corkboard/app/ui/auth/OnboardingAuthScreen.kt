package com.corkboard.app.ui.auth

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.corkboard.app.R
import com.corkboard.app.data.model.Mood
import com.corkboard.app.theme.RacingSansOneFontFamily
import com.corkboard.app.ui.feed.MoodPill

data class VibeSample(
    val mood: Mood,
    val sampleText: String,
    val memoryTag: String,
    val timeLabel: String
)

private val VIBE_SAMPLES = listOf(
    VibeSample(
        mood = Mood.HAPPY,
        sampleText = "Morning run along the lake, followed by hot coffee. Feeling deeply grateful for these simple quiet moments.",
        memoryTag = "📸 Lake Sunrise",
        timeLabel = "8:30 AM"
    ),
    VibeSample(
        mood = Mood.CALM,
        sampleText = "Put my phone down for an hour and listened to the rain on the porch. Tension completely melted away.",
        memoryTag = "☕ Porch Tea",
        timeLabel = "10:15 AM"
    ),
    VibeSample(
        mood = Mood.EXCITED,
        sampleText = "Milestone achieved today! Still riding the adrenaline wave—so proud of how far this project has come.",
        memoryTag = "🎉 Launch Day",
        timeLabel = "2:00 PM"
    ),
    VibeSample(
        mood = Mood.FOCUSED,
        sampleText = "Three uninterrupted hours of heads-down deep flow. Knocked out the hardest problem on the board.",
        memoryTag = "💻 Flow State",
        timeLabel = "11:45 AM"
    )
)

@Composable
fun OnboardingAuthScreen(
    onGoogleSignInClick: () -> Unit,
    onEmailSignIn: (email: String, pass: String) -> Unit,
    onEmailSignUp: (email: String, pass: String, name: String, emoji: String) -> Unit,
    onGuestSignIn: () -> Unit = {},
    isLoading: Boolean,
    errorMessage: String?,
    onClearError: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    var selectedIndex by remember { mutableStateOf(0) }
    var isSampleFavorited by remember { mutableStateOf(false) }
    var showEmailAuth by remember { mutableStateOf(false) }

    val currentSample = VIBE_SAMPLES[selectedIndex]

    val heartScale = animateFloatAsState(
        targetValue = if (isSampleFavorited) 1.25f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "HeartBounce"
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        val screenHeight = maxHeight
        val isVeryShort = screenHeight < 560.dp
        val isShort = screenHeight < 720.dp
        val isTall = screenHeight >= 840.dp

        // Dynamic, responsive scales for vertical space:
        val headerIconSize = if (isVeryShort) 26.dp else if (isShort) 32.dp else 38.dp
        val headerTitleSize = if (isVeryShort) 22.sp else if (isShort) 26.sp else 32.sp
        val contentVerticalSpacing = if (isVeryShort) 8.dp else if (isShort) 12.dp else 18.dp
        val cardPadding = if (isVeryShort) 10.dp else if (isShort) 13.dp else 16.dp
        val cardInnerSpacing = if (isVeryShort) 8.dp else if (isShort) 10.dp else 14.dp
        val notePadding = if (isVeryShort) 10.dp else if (isShort) 12.dp else 14.dp
        val noteMinHeight = if (isVeryShort) 0.dp else if (isShort) 120.dp else if (isTall) 175.dp else 145.dp
        val noteTextSize = if (isVeryShort) 12.5.sp else if (isShort) 13.5.sp else 14.5.sp
        val noteLineHeight = if (isVeryShort) 17.sp else if (isShort) 19.sp else 21.sp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(
                    horizontal = if (isShort) 14.dp else 20.dp,
                    vertical = if (isVeryShort) 6.dp else if (isShort) 10.dp else 14.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = if (isShort) Arrangement.spacedBy(contentVerticalSpacing) else Arrangement.SpaceBetween
        ) {
            // 1. BRAND HEADER (Single-line brand + warm subtitle)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(if (isVeryShort) 2.dp else 4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (isShort) 8.dp else 10.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_corkboard_raw),
                        contentDescription = "Corkboard Logo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(headerIconSize)
                    )

                    Text(
                        text = "Corkboard",
                        fontFamily = RacingSansOneFontFamily,
                        fontSize = headerTitleSize,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                if (!isVeryShort) {
                    Text(
                        text = "Your cozy space to pin thoughts, photos, and daily reflections.",
                        style = if (isShort) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                        textAlign = TextAlign.Center,
                        fontSize = if (isShort) 12.sp else 13.5.sp,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                }
            }

            // 2. UNIFIED SHOWCASE CARD (Hero Interactive Vibe + Note + 3 Core Pillars all-in-one)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(cardPadding),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(cardInnerSpacing)
                ) {
                    // Header Row: Question + Prompt
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "How are you feeling right now?",
                            style = if (isShort) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = if (isShort) 13.5.sp else 15.5.sp
                        )
                        Text(
                            text = "Tap a vibe:",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                            fontSize = if (isShort) 11.sp else 12.sp
                        )
                    }

                    // Vibe Selector Chips: 4 equal pills, NO overflow or cut-off
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(if (isVeryShort) 4.dp else if (isShort) 5.dp else 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        VIBE_SAMPLES.forEachIndexed { index, sample ->
                            val isSelected = selectedIndex == index
                            val mood = sample.mood

                            val pillScale = animateFloatAsState(
                                targetValue = if (isSelected) 1.05f else 1.0f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessLow
                                ),
                                label = "PillScale"
                            )

                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) mood.pillBgColor else mood.pillBgColor.copy(alpha = 0.45f),
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 0.8.dp,
                                    color = if (isSelected) mood.chartColor else Color.Transparent
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .graphicsLayer {
                                        val s = pillScale.value
                                        scaleX = s
                                        scaleY = s
                                    }
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        selectedIndex = index
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(
                                        horizontal = 4.dp,
                                        vertical = if (isVeryShort) 6.dp else if (isShort) 7.dp else 9.dp
                                    ),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = mood.emoji,
                                        fontSize = if (isVeryShort) 12.sp else if (isShort) 13.sp else 14.sp
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = mood.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = mood.pillTextColor,
                                        fontSize = if (isVeryShort) 10.sp else if (isShort) 11.sp else 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    // Pinned Note Preview Card (Scales vertically to showcase content)
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (noteMinHeight > 0.dp) Modifier.heightIn(min = noteMinHeight) else Modifier),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(
                            1.2.dp,
                            currentSample.mood.chartColor.copy(alpha = 0.5f)
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(notePadding),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            // Top Row: Mood Pill + Time + Heart + Pin
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MoodPill(mood = currentSample.mood)

                                Spacer(modifier = Modifier.width(6.dp))

                                Text(
                                    text = "Today • ${currentSample.timeLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                    fontSize = if (isShort) 10.sp else 11.sp
                                )

                                Spacer(modifier = Modifier.weight(1f))

                                // Interactive Favorite Heart
                                IconButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        isSampleFavorited = !isSampleFavorited
                                    },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isSampleFavorited) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                                        contentDescription = "Favorite",
                                        tint = if (isSampleFavorited) Color(0xFFEF4444) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                        modifier = Modifier
                                            .size(16.dp)
                                            .graphicsLayer {
                                                val s = heartScale.value
                                                scaleX = s
                                                scaleY = s
                                            }
                                    )
                                }

                                Text(text = "📌", fontSize = if (isShort) 14.sp else 16.sp)
                            }

                            Spacer(modifier = Modifier.height(if (isShort) 4.dp else 8.dp))

                            // Animated Reflection Body
                            AnimatedContent(
                                targetState = currentSample,
                                transitionSpec = {
                                    (fadeIn(animationSpec = tween(200)) + slideInHorizontally { it / 6 })
                                        .togetherWith(fadeOut(animationSpec = tween(160)) + slideOutHorizontally { -it / 6 })
                                },
                                label = "VibeSampleContent"
                            ) { sample ->
                                Text(
                                    text = sample.sampleText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    lineHeight = noteLineHeight,
                                    fontSize = noteTextSize
                                )
                            }

                            Spacer(modifier = Modifier.height(if (isShort) 6.dp else 10.dp))

                            // Context Row: Attached Memory Badge + Pin Badge
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = currentSample.mood.pillBgColor.copy(alpha = 0.6f)
                                ) {
                                    Text(
                                        text = currentSample.memoryTag,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = currentSample.mood.pillTextColor,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                        fontSize = if (isShort) 10.sp else 11.sp
                                    )
                                }

                                Text(
                                    text = "📌 Pinned to board",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                    fontWeight = FontWeight.Medium,
                                    fontSize = if (isShort) 10.sp else 11.sp
                                )
                            }
                        }
                    }

                    // Subtle Divider inside Card
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        thickness = 0.8.dp,
                        modifier = Modifier.padding(horizontal = 2.dp)
                    )

                    // Integrated Pin Info Bar (The 3 Core Pillars)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = if (isVeryShort) 2.dp else if (isShort) 4.dp else 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CoreFeatureItem(
                            icon = Icons.Outlined.EditNote,
                            title = "Micro-Notes",
                            subtitle = "30-sec entries",
                            isShort = isShort,
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .height(if (isShort) 22.dp else 26.dp)
                                .width(1.dp)
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                        )
                        CoreFeatureItem(
                            icon = Icons.Outlined.CameraAlt,
                            title = "Visual Board",
                            subtitle = "Photos & vibes",
                            isShort = isShort,
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .height(if (isShort) 22.dp else 26.dp)
                                .width(1.dp)
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                        )
                        CoreFeatureItem(
                            icon = Icons.Outlined.Lock,
                            title = "100% Private",
                            subtitle = "Only for you",
                            isShort = isShort,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 3. ACTION & AUTHENTICATION SECTION
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(if (isShort) 6.dp else 8.dp)
            ) {
            // Google Sign-In Button (Hero CTA)
            Button(
                onClick = onGoogleSignInClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (isShort) 44.dp else 50.dp),
                shape = RoundedCornerShape(if (isShort) 14.dp else 20.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.onPrimary,
                            trackColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.25f),
                            strokeCap = StrokeCap.Round,
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.5.dp
                        )
                        Text(text = "Connecting...", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    } else {
                        Box(
                            modifier = Modifier
                                .size(if (isShort) 20.dp else 24.dp)
                                .clip(CircleShape)
                                .background(Color.White),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "G",
                                fontWeight = FontWeight.Black,
                                color = Color(0xFF4285F4),
                                fontSize = if (isShort) 13.sp else 15.sp
                            )
                        }
                        Text(
                            text = "Continue with Google",
                            fontSize = if (isShort) 14.sp else 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Error Message (if any)
            if (!errorMessage.isNullOrBlank() && !showEmailAuth) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }

            // Email Login Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(1.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                )
                Text(
                    text = if (showEmailAuth) "Hide Email Login" else "Or use Email & Password",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            showEmailAuth = !showEmailAuth
                            onClearError()
                        }
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(1.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                )
            }

            // Expandable Email form
            AnimatedVisibility(visible = showEmailAuth) {
                EmailAuthCard(
                    onSignIn = onEmailSignIn,
                    onSignUp = onEmailSignUp,
                    isLoading = isLoading,
                    errorMessage = errorMessage,
                    onClearError = onClearError
                )
            }

            // Guest / Demo Mode Button (Instant testing on emulators)
            TextButton(
                onClick = onGuestSignIn,
                modifier = Modifier.height(34.dp)
            ) {
                Text(
                    text = "Continue as Guest / Demo Mode ✨",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }

            // Reassurance footnote
            Text(
                text = "🔒 Your reflections are private & encrypted • Free to reflect & grow",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                textAlign = TextAlign.Center,
                fontSize = if (isShort) 10.sp else 11.sp,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
        }
    }
}
}

@Composable
private fun CoreFeatureItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    isShort: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(if (isShort) 13.dp else 15.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = if (isShort) 11.sp else 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
            fontSize = if (isShort) 9.sp else 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
