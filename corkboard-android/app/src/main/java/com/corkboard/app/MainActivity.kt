package com.corkboard.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.corkboard.app.data.repository.BillingRepository
import com.corkboard.app.theme.CorkboardTheme
import com.corkboard.app.theme.ThemeMode
import com.corkboard.app.ui.auth.OnboardingAuthScreen
import com.corkboard.app.ui.main.MainScreen
import com.corkboard.app.ui.main.MainViewModel
import com.corkboard.app.worker.DailyReminderWorker
import com.corkboard.app.worker.NotificationPreferences
import com.corkboard.app.worker.ReminderMode
import com.google.android.gms.ads.MobileAds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Permission result handled */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val appContext = applicationContext

        // Offload heavy SDK & WorkManager initialization off the main thread for instant cold startup
        lifecycleScope.launch(Dispatchers.IO) {
            // Skip AdMob SDK startup entirely for cached ad-free supporters
            if (!BillingRepository.isAdFreeCached(appContext)) {
                MobileAds.initialize(appContext) {}
            }

            // Schedule daily reflection reminder
            DailyReminderWorker.schedule(appContext)

            // Dismiss active reminder notification if already journaled today
            if (DailyReminderWorker.hasJournaledTodayLocally(appContext)) {
                DailyReminderWorker.cancelReminderNotification(appContext)
            }
        }

        // Request notification permission on Android 13+ (TIRAMISU) if reminders are enabled
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            NotificationPreferences.getReminderMode(this) != ReminderMode.OFF
        ) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        setContent {
            val viewModel: MainViewModel = viewModel()
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
            val isDynamicColor by viewModel.isDynamicColorEnabled.collectAsStateWithLifecycle()
            val isSystemDark = isSystemInDarkTheme()
            val darkTheme = when (themeMode) {
                ThemeMode.SYSTEM -> isSystemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            CorkboardTheme(
                darkTheme = darkTheme,
                dynamicColor = isDynamicColor
            ) {
                val isAuthReady by viewModel.isAuthReady.collectAsStateWithLifecycle()
                val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
                val isDemoMode by viewModel.isDemoMode.collectAsStateWithLifecycle()
                val isAuthLoading by viewModel.isAuthLoading.collectAsStateWithLifecycle()
                val authError by viewModel.authError.collectAsStateWithLifecycle()

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AnimatedContent(
                        targetState = isAuthReady to (currentUser != null || isDemoMode),
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "AuthFlow"
                    ) { (ready, isAuthenticated) ->
                        if (!ready) {
                            SplashScreen()
                        } else if (!isAuthenticated) {
                            OnboardingAuthScreen(
                                onGoogleSignInClick = { viewModel.signInWithGoogle(this@MainActivity) },
                                onEmailSignIn = { email, pass -> viewModel.signInWithEmail(email, pass) },
                                onEmailSignUp = { email, pass, name, emoji -> viewModel.signUpWithEmail(email, pass, name, emoji) },
                                onGuestSignIn = { viewModel.signInAnonymously() },
                                isLoading = isAuthLoading,
                                errorMessage = authError,
                                onClearError = { viewModel.clearAuthError() }
                            )
                        } else {
                            MainScreen(viewModel = viewModel)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SplashScreen(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_corkboard_raw),
                contentDescription = "Corkboard App Icon",
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(72.dp)
            )

            Spacer(modifier = Modifier.height(24.dp))

            CircularProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                strokeCap = StrokeCap.Round,
                strokeWidth = 3.dp,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}


