package com.evertahumanics.sefine.feature.ads

import android.view.LayoutInflater
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.evertahumanics.sefine.BuildConfig
import com.evertahumanics.sefine.databinding.NativeAdBinding
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdLoader
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.nativead.NativeAdView

/** Banner ad, sized to the standard 320x50 slot. */
@Composable
fun BannerAd(
    modifier: Modifier = Modifier,
    adUnitId: String = BuildConfig.BANNER_UNIT_ID,
) {
    AndroidView(
        modifier = modifier.fillMaxWidth(),
        factory = { context ->
            AdView(context).apply {
                setAdSize(AdSize.BANNER)
                this.adUnitId = adUnitId
                loadAd(AdRequest.Builder().build())
            }
        },
    )
}

/**
 * Native ad rendered from `res/layout/native_ad.xml`.
 *
 * Two details here cause hard crashes rather than quiet failures if done in the
 * wrong order:
 *  - every view must be registered on the `NativeAdView` **before**
 *    `setNativeAd`, or the SDK throws;
 *  - the `AdLoader` is created once (`remember`) and the loaded `NativeAd` is
 *    destroyed on dispose, because `AndroidView` recycles the underlying View.
 */
@Composable
fun NativeAdSlot(
    modifier: Modifier = Modifier,
    adUnitId: String = BuildConfig.NATIVE_UNIT_ID,
) {
    val context = LocalContext.current
    var nativeAd by remember { mutableStateOf<NativeAd?>(null) }
    var failed by remember { mutableStateOf(false) }

    val binding = remember { NativeAdBinding.inflate(LayoutInflater.from(context)) }

    val adView: NativeAdView = remember(binding) {
        binding.root.apply {
            headlineView = binding.adHeadline
            bodyView = binding.adBody
            iconView = binding.adIcon
            callToActionView = binding.adCallToAction
            mediaView = binding.adMedia
            priceView = binding.adPrice
            storeView = binding.adStore
            starRatingView = binding.adStarRating
        }
    }

    val adLoader = remember(context, adUnitId, adView) {
        AdLoader.Builder(context, adUnitId)
            .forNativeAd { ad ->
                // A previous creative may still be attached.
                nativeAd?.destroy()
                nativeAd = ad
                adView.setNativeAd(ad)
            }
            .withAdListener(object : AdListener() {
                override fun onAdFailedToLoad(error: LoadAdError) {
                    failed = true
                }
            })
            .build()
    }

    LaunchedEffect(adLoader) {
        if (AdsManager.adsAllowed) {
            adLoader.loadAd(AdRequest.Builder().build())
        } else {
            failed = true
        }
    }

    DisposableEffect(adView) {
        onDispose {
            // The View is being recycled; releasing the ad prevents a leak.
            nativeAd?.destroy()
            nativeAd = null
        }
    }

    // Nothing to show — collapse instead of leaving a blank gap in the layout.
    if (failed && nativeAd == null) return
    if (nativeAd == null && !AdsManager.adsAllowed) return

    AndroidView(
        modifier = modifier.fillMaxWidth(),
        factory = { adView },
    )
}
