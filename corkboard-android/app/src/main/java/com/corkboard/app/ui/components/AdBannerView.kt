package com.corkboard.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.corkboard.app.BuildConfig
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError

@Composable
fun AdBannerView(
    modifier: Modifier = Modifier,
    docked: Boolean = false
) {
    var adFailed by remember { mutableStateOf(false) }

    if (adFailed) return

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val displayMetrics = context.resources.displayMetrics
    val screenWidthDp = (displayMetrics.widthPixels / displayMetrics.density).toInt()
    val horizontalInsetDp = if (docked) 24 else 32
    val adWidth = (screenWidthDp - horizontalInsetDp).coerceAtLeast(320)
    val adaptiveAdSize = remember(adWidth) {
        AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, adWidth)
    }

    val adUnitId = if (BuildConfig.DEBUG) {
        "ca-app-pub-3940256099942544/6300978111" // Official Google Test Banner
    } else {
        "ca-app-pub-5109081999190590/8057993575" // Live Corkboard Production Banner
    }

    val adView = remember(adWidth, adUnitId) {
        AdView(context).apply {
            setAdSize(adaptiveAdSize)
            this.adUnitId = adUnitId
            adListener = object : AdListener() {
                override fun onAdLoaded() {
                    adFailed = false
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    adFailed = true
                }
            }
            loadAd(AdRequest.Builder().build())
        }
    }

    // Properly pause/resume/destroy the AdView WebView to prevent memory and CPU leaks
    DisposableEffect(lifecycleOwner, adView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> adView.resume()
                Lifecycle.Event.ON_PAUSE -> adView.pause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            adView.destroy()
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (docked) {
                    Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 0.dp)
                } else {
                    Modifier.padding(top = 6.dp, bottom = 8.dp)
                }
            )
            .clip(RoundedCornerShape(if (docked) 12.dp else 16.dp)),
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            modifier = Modifier.fillMaxWidth(),
            factory = { adView }
        )
    }
}
