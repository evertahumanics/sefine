package com.evertahumanics.sefine.feature.ads

import android.app.Activity
import android.content.Context
import android.util.Log
import com.evertahumanics.sefine.BuildConfig
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform

/**
 * Owns ad loading and the rules around it. Ported from the WebView build, where
 * the same frequency cap and UMP gate were already in place.
 *
 * Ads are gated behind consent: nothing loads until `canRequestAds()` is true,
 * which is what keeps the EEA/UK behaviour compliant.
 *
 * `MobileAds.initialize` is asynchronous, so initialisation is tracked with a
 * callback rather than assumed — an interstitial requested one frame after
 * startup would otherwise silently never load.
 */
object AdsManager {

    private const val TAG = "SefineAds"
    private const val PREFS = "sefine_ads"
    private const val KEY_LAST_INTERSTITIAL_AT = "last_interstitial_at"

    /** Screens the user has committed to seeing many times per session. */
    private const val MAX_INTERSTITIAL_PER_SESSION = 2
    private const val MIN_INTERSTITIAL_INTERVAL_MS = 30_000L

    private var initialised = false
    private var initCallbacks = mutableListOf<() -> Unit>()

    private var consentInformation: ConsentInformation? = null

    @Volatile
    var adsAllowed: Boolean = false
        private set

    private var interstitialAd: InterstitialAd? = null
    private var interstitialShowsThisSession = 0

    /** Runs `onReady` once the SDK is up; safe to call repeatedly. */
    fun initialize(context: Context, onReady: () -> Unit = {}) {
        if (initialised) {
            onReady()
            return
        }
        synchronized(this) {
            if (initialised) {
                onReady()
                return
            }
            initCallbacks.add(onReady)
        }

        MobileAds.initialize(context) {
            synchronized(this) {
                initialised = true
                val pending = initCallbacks.toList()
                initCallbacks.clear()
                pending.forEach { it() }
            }
        }
    }

    /**
     * UMP flow: refresh consent info, show the form when required, then record
     * whether ads may be requested. On failure ads stay disallowed — the safe
     * default, since requesting without consent is the thing that must not happen.
     */
    fun requestConsent(activity: Activity, onSettled: (allowed: Boolean) -> Unit) {
        val info = UserMessagingPlatform.getConsentInformation(activity)
        consentInformation = info

        val params = ConsentRequestParameters.Builder().build()
        info.requestConsentInfoUpdate(
            activity,
            params,
            {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) {
                    settle(info, onSettled)
                }
            },
            { error ->
                Log.w(TAG, "Consent info update failed: ${error.message}")
                settle(info, onSettled)
            },
        )
    }

    private fun settle(info: ConsentInformation, onSettled: (Boolean) -> Unit) {
        adsAllowed = info.canRequestAds()
        Log.i(TAG, "Ads allowed: $adsAllowed")
        onSettled(adsAllowed)
    }

    /**
     * Shows an interstitial when the user has not seen too many already.
     * The cap is per session and time-gated; both exist so a user tapping between
     * tabs does not get an ad every time.
     */
    fun showInterstitial(activity: Activity) {
        if (!adsAllowed) return
        if (interstitialShowsThisSession >= MAX_INTERSTITIAL_PER_SESSION) return

        val prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (now - prefs.getLong(KEY_LAST_INTERSTITIAL_AT, 0L) < MIN_INTERSTITIAL_INTERVAL_MS) return

        val ad = interstitialAd ?: run {
            loadInterstitial(activity)
            return
        }

        interstitialShowsThisSession++
        prefs.edit().putLong(KEY_LAST_INTERSTITIAL_AT, now).apply()
        interstitialAd = null

        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() = loadInterstitial(activity)
            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                Log.w(TAG, "Interstitial failed to show: ${error.message}")
                loadInterstitial(activity)
            }
        }
        ad.show(activity)
    }

    fun loadInterstitial(context: Context) {
        if (!adsAllowed) return
        InterstitialAd.load(
            context,
            BuildConfig.INTERSTITIAL_UNIT_ID,
            AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    interstitialAd = ad
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    Log.w(TAG, "Interstitial failed to load: ${error.message}")
                    interstitialAd = null
                }
            },
        )
    }
}
