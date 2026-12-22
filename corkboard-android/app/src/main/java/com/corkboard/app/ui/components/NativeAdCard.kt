package com.corkboard.app.ui.components

import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.corkboard.app.BuildConfig
import com.corkboard.app.R
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdLoader
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.nativead.MediaView
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.nativead.NativeAdOptions
import com.google.android.gms.ads.nativead.NativeAdView

/**
 * Native Ad card styled to match the tactile Corkboard feed aesthetic.
 * Automatically loads a Native Ad and populates headline, body, media, and CTA button.
 * If the ad fails to load, the card gracefully hides without leaving empty gaps.
 */
@Composable
fun NativeAdCard(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var nativeAd by remember { mutableStateOf<NativeAd?>(null) }
    var adFailed by remember { mutableStateOf(false) }

    val adUnitId = if (BuildConfig.DEBUG) {
        "ca-app-pub-3940256099942544/2247696110" // Official Google Test Native Advanced Ad
    } else {
        "ca-app-pub-5109081999190590/1029673847" // Live Corkboard Production Native Ad Unit
    }

    LaunchedEffect(adUnitId) {
        val adLoader = AdLoader.Builder(context, adUnitId)
            .forNativeAd { loadedAd ->
                nativeAd = loadedAd
            }
            .withAdListener(object : AdListener() {
                override fun onAdFailedToLoad(error: LoadAdError) {
                    adFailed = true
                }
            })
            .withNativeAdOptions(
                NativeAdOptions.Builder()
                    .setAdChoicesPlacement(NativeAdOptions.ADCHOICES_TOP_RIGHT)
                    .build()
            )
            .build()

        adLoader.loadAd(AdRequest.Builder().build())
    }

    DisposableEffect(nativeAd) {
        onDispose {
            nativeAd?.destroy()
        }
    }

    if (adFailed || nativeAd == null) return

    val currentAd = nativeAd ?: return

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
    ) {
        AndroidView(
            modifier = Modifier.fillMaxWidth(),
            factory = { ctx ->
                val view = LayoutInflater.from(ctx).inflate(R.layout.view_native_ad_content, null, false) as NativeAdView
                populateNativeAd(currentAd, view)
                view.tag = currentAd
                view
            },
            update = { adView ->
                if (adView.tag !== currentAd) {
                    populateNativeAd(currentAd, adView)
                    adView.tag = currentAd
                }
            }
        )
    }
}

private fun populateNativeAd(nativeAd: NativeAd, adView: NativeAdView) {
    // Map views to NativeAdView properties
    val headlineView = adView.findViewById<TextView>(R.id.ad_headline)
    val bodyView = adView.findViewById<TextView>(R.id.ad_body)
    val callToActionView = adView.findViewById<Button>(R.id.ad_call_to_action)
    val iconView = adView.findViewById<ImageView>(R.id.ad_app_icon)
    val mediaView = adView.findViewById<MediaView>(R.id.ad_media)
    val advertiserView = adView.findViewById<TextView>(R.id.ad_advertiser)

    adView.headlineView = headlineView
    adView.bodyView = bodyView
    adView.callToActionView = callToActionView
    adView.iconView = iconView
    adView.mediaView = mediaView
    adView.advertiserView = advertiserView

    // Populate Headline
    headlineView.text = nativeAd.headline

    // Populate Body
    if (nativeAd.body == null) {
        bodyView.visibility = View.GONE
    } else {
        bodyView.visibility = View.VISIBLE
        bodyView.text = nativeAd.body
    }

    // Populate Call to Action
    if (nativeAd.callToAction == null) {
        callToActionView.visibility = View.GONE
    } else {
        callToActionView.visibility = View.VISIBLE
        callToActionView.text = nativeAd.callToAction
    }

    // Populate Icon
    val icon = nativeAd.icon
    if (icon == null) {
        iconView.visibility = View.GONE
    } else {
        iconView.setImageDrawable(icon.drawable)
        iconView.visibility = View.VISIBLE
    }

    // Populate Advertiser / Rating
    val advertiser = nativeAd.advertiser
    if (advertiser != null) {
        advertiserView.text = advertiser
        advertiserView.visibility = View.VISIBLE
    } else {
        advertiserView.visibility = View.GONE
    }

    // Populate MediaView
    if (mediaView != null) {
        mediaView.visibility = View.VISIBLE
    }

    adView.setNativeAd(nativeAd)
}
