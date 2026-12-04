package com.evertahumanics.sefine

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.KeyEvent
import android.view.View
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.ImageView
import android.widget.RatingBar
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AppCompatActivity
import androidx.browser.customtabs.CustomTabsIntent
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdLoader
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.nativead.MediaView
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.nativead.NativeAdView
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import com.evertahumanics.sefine.databinding.ActivityMainBinding

/**
 * Memuat app web Sefine (WebView) + AdMob native.
 * UI identik 100% dengan web; update fitur cukup redeploy web.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var consentInformation: ConsentInformation

    /**
     * Single source of truth for the WebView. It cannot be read from `binding`
     * because the instance is replaced when its renderer process dies.
     */
    private lateinit var webView: WebView

    /** UMP gate: ads are only requested once consent allows it. */
    private var adsAllowed = false

    private var interstitialAd: InterstitialAd? = null

    /** In-memory so "per session" resets when the process restarts. */
    private var interstitialShowsThisSession = 0

    private var nativeAd: NativeAd? = null
    private var nativeAdLoading = false

    private var filePathCallback: ValueCallback<Array<Uri>>? = null

    // --- Load recovery state ---
    private var loadAttempts = 0
    private var showingErrorPage = false

    /** Last real page, so a rebuilt WebView can return the user to their place. */
    private var lastUrl: String? = null

    private val fileChooserLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val callback = filePathCallback ?: return@registerForActivityResult
            filePathCallback = null
            // Always answer the WebView, otherwise the page's file input hangs forever.
            callback.onReceiveValue(
                WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data)
            )
        }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        if (BuildConfig.DEBUG) WebView.setWebContentsDebuggingEnabled(true)

        webView = binding.webview
        configureWebView(webView)

        setupTopBanner()
        requestConsentThenLoadAds()
        handleDeepLink(intent)
    }

    // ===================== WebView =====================

    @SuppressLint("SetJavaScriptEnabled")
    private fun configureWebView(view: WebView) {
        view.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true            // localStorage (tema, dll.)
            cacheMode = WebSettings.LOAD_DEFAULT
            setSupportZoom(false)
            userAgentString = (userAgentString ?: "") + " SefineAndroid/1.0"
        }
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(view, true)

        // Ask Android to keep the renderer alive while we are on screen instead of
        // killing it first under memory pressure. Its death is what surfaced as
        // "Channel is unrecoverably broken and will be disposed!". API 26+.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            view.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
        }

        view.webViewClient = SefineWebViewClient()
        view.webChromeClient = SefineWebChromeClient()
        view.addJavascriptInterface(WebBridge(), "Android")
        view.loadUrl(BuildConfig.WEB_URL)
    }

    private inner class SefineWebViewClient : WebViewClient() {

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
            handleUrl(request.url)

        /** Pre-API-24 devices only; the Uri overload handles 24+. */
        @Deprecated("Superseded by shouldOverrideUrlLoading(WebView, WebResourceRequest)")
        @Suppress("OVERRIDE_DEPRECATION")
        override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean =
            handleUrl(Uri.parse(url))

        /**
         * The renderer is a separate process that Android can kill under memory
         * pressure. Left unhandled the whole app is torn down with
         * "Channel is unrecoverably broken and will be disposed!". Returning true
         * claims the failure, then we rebuild a working WebView in its place.
         */
        /**
         * The callback itself only exists from API 26, so on 24/25 there is
         * nothing to hook — but those are also pre-isolation WebViews where this
         * failure mode does not arise.
         */
        @RequiresApi(Build.VERSION_CODES.O)
        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            // Without a log this path is invisible: the app stays up, so the
            // failure never reaches Play Console as a crash.
            Log.w(TAG, "Renderer died (crashed=${detail.didCrash()}) — rebuilding WebView")
            if (view !== webView) return true
            rebuildWebViewAfterCrash()
            return true
        }

        override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
            if (url != ERROR_PAGE) showingErrorPage = false
        }

        override fun onPageFinished(view: WebView, url: String) {
            // Only a successfully loaded app page proves the network is healthy.
            if (!url.startsWith(ERROR_PAGE)) loadAttempts = 0
        }

        override fun onReceivedError(
            view: WebView,
            request: WebResourceRequest,
            error: WebResourceError,
        ) {
            if (!request.isForMainFrame) return
            // ERROR_UNKNOWN also covers navigations we cancel ourselves (e.g. the
            // deep-link load replacing the in-flight one) — not a real failure.
            if (error.errorCode == WebViewClient.ERROR_UNKNOWN) return
            if (request.url.toString().startsWith(ERROR_PAGE)) return
            recoverFromLoadFailure(view)
        }
    }

    private inner class SefineWebChromeClient : WebChromeClient() {

        override fun onShowFileChooser(
            webView: WebView,
            callback: ValueCallback<Array<Uri>>,
            params: FileChooserParams,
        ): Boolean {
            filePathCallback?.onReceiveValue(null)
            filePathCallback = callback
            return try {
                fileChooserLauncher.launch(params.createIntent())
                true
            } catch (e: ActivityNotFoundException) {
                filePathCallback = null
                callback.onReceiveValue(null)
                false
            }
        }
    }

    /**
     * A cold start often races the network coming up, so a single failure is not
     * proof of being offline. Retry a few times before admitting defeat —
     * otherwise a moment of bad signal looks like a broken app.
     */
    private fun recoverFromLoadFailure(view: WebView) {
        if (showingErrorPage) return
        if (loadAttempts >= MAX_LOAD_ATTEMPTS - 1) {
            showingErrorPage = true
            view.loadUrl(ERROR_PAGE)
            return
        }
        loadAttempts++
        val delay = RETRY_BASE_DELAY_MS * loadAttempts
        view.postDelayed({
            if (!isFinishing && !isDestroyed) view.reload()
        }, delay)
    }

    /** Replaces the dead WebView with a fresh one, keeping the user's place. */
    private fun rebuildWebViewAfterCrash() {
        val container = binding.webviewContainer
        container.removeAllViews()

        runCatching { webView.destroy() }

        val fresh = WebView(this)
        container.addView(fresh)

        webView = fresh
        loadAttempts = 0
        showingErrorPage = false

        configureWebView(fresh)

        // A replayed /callback would re-exchange a spent auth code, so fall back
        // to the app entry point in that case.
        val restore = lastUrl?.takeIf { !it.contains("/callback") }
        if (restore != null) fresh.loadUrl(restore)
    }

    /**
     * Routing rules:
     *  - the app's own origin stays in the WebView (this includes /callback?code=…,
     *    which must run here so the Supabase session cookie lands in the WebView);
     *  - non-http schemes (tel:, mailto:, sms:, whatsapp:) go to the OS;
     *  - everything else — notably the Supabase auth host and accounts.google.com —
     *    opens in a Custom Tab, because Google refuses OAuth inside embedded WebViews.
     */
    private fun handleUrl(uri: Uri): Boolean {
        val scheme = uri.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") {
            openExternally(uri)
            return true
        }
        if (isAppUrl(uri)) {
            lastUrl = uri.toString()
            return false
        }
        return openInCustomTab(uri)
    }

    private fun isAppUrl(uri: Uri): Boolean {
        val appHost = Uri.parse(BuildConfig.WEB_URL).host ?: return false
        return uri.host.equals(appHost, ignoreCase = true)
    }

    private fun openInCustomTab(uri: Uri): Boolean {
        return try {
            CustomTabsIntent.Builder().build().launchUrl(this, uri)
            true
        } catch (e: ActivityNotFoundException) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, uri))
                true
            } catch (e2: ActivityNotFoundException) {
                true // nothing can handle it; swallow so the WebView doesn't error
            }
        }
    }

    private fun openExternally(uri: Uri) {
        val intent = if (uri.scheme.equals("tel", ignoreCase = true)) {
            Intent(Intent.ACTION_DIAL, uri)
        } else {
            Intent(Intent.ACTION_VIEW, uri)
        }
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            // no dialer/mail client installed — ignore
        }
    }

    // ===================== Google OAuth deep link =====================

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDeepLink(intent)
    }

    /**
     * Catches `sefine://callback?code=…` returned by the Custom Tab that ran the
     * Google OAuth flow, and replays it through the WebView so the web route
     * (`/callback`) exchanges the code and writes the session cookie HERE.
     */
    private fun handleDeepLink(intent: Intent?) {
        val data = intent?.data ?: return
        if (!data.scheme.equals(DEEP_LINK_SCHEME, ignoreCase = true)) return
        val code = data.getQueryParameter("code")
        if (code.isNullOrBlank()) return
        if (!::webView.isInitialized) return

        // Reset recovery state: this load deliberately cancels the previous one.
        loadAttempts = 0
        showingErrorPage = false
        webView.loadUrl("${BuildConfig.WEB_URL}/callback?code=${Uri.encode(code)}")
    }

    // ===================== Consent (UMP) =====================

    private fun requestConsentThenLoadAds() {
        consentInformation = UserMessagingPlatform.getConsentInformation(this)
        val params = ConsentRequestParameters.Builder().build()

        consentInformation.requestConsentInfoUpdate(
            this,
            params,
            {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(this) {
                    onConsentSettled()
                }
            },
            { onConsentSettled() },
        )
    }

    /** The web app loads regardless of consent — only ad requests are gated. */
    private fun onConsentSettled() {
        adsAllowed = consentInformation.canRequestAds()
        if (adsAllowed) runOnUiThread {
            setupBottomBanner()
            loadInterstitial()
        }
    }

    // ===================== Banner ads =====================

    private fun setupBottomBanner() {
        binding.adView.apply {
            adUnitId = BuildConfig.BANNER_UNIT_ID
            setAdSize(AdSize.BANNER)
            loadAd(AdRequest.Builder().build())
        }
    }

    private fun setupTopBanner() {
        binding.topAdView.apply {
            adUnitId = BuildConfig.BANNER_UNIT_ID
            setAdSize(AdSize.BANNER)
        }
    }

    private fun showTopBanner() {
        if (!adsAllowed) return
        binding.topAdView.apply {
            visibility = View.VISIBLE
            loadAd(AdRequest.Builder().build())
        }
    }

    private fun hideTopBanner() {
        binding.topAdView.visibility = View.GONE
    }

    // ===================== Native ad =====================

    private fun showNativeAd() {
        if (!adsAllowed) return
        binding.nativeAdContainer.visibility = View.VISIBLE
        val loaded = nativeAd
        if (loaded != null) populateNativeAd(loaded) else loadNativeAd()
    }

    private fun hideNativeAd() {
        binding.nativeAdContainer.visibility = View.GONE
    }

    private fun loadNativeAd() {
        if (nativeAd != null || nativeAdLoading || !adsAllowed) return
        nativeAdLoading = true
        AdLoader.Builder(this, BuildConfig.NATIVE_UNIT_ID)
            .forNativeAd { ad ->
                nativeAdLoading = false
                if (isFinishing || isDestroyed) {
                    ad.destroy()
                    return@forNativeAd
                }
                nativeAd?.destroy()
                nativeAd = ad
                // Only attach while visible — a GONE NativeAdView never reports.
                if (binding.nativeAdContainer.visibility == View.VISIBLE) populateNativeAd(ad)
            }
            .withAdListener(object : AdListener() {
                override fun onAdFailedToLoad(error: LoadAdError) {
                    nativeAdLoading = false
                }
            })
            .build()
            .loadAd(AdRequest.Builder().build())
    }

    /**
     * Native creatives legitimately omit most fields, so every slot is null-guarded
     * and hidden rather than left blank. setNativeAd() is what registers the
     * impression — without it the ad renders but never earns.
     */
    private fun populateNativeAd(ad: NativeAd) {
        val container = binding.nativeAdContainer
        container.removeAllViews()

        val adView = layoutInflater.inflate(R.layout.native_ad, container, false) as NativeAdView

        adView.headlineView = adView.findViewById<TextView>(R.id.adHeadline).apply {
            text = ad.headline
        }

        adView.bodyView = adView.findViewById<TextView>(R.id.adBody).apply {
            val body = ad.body
            text = body
            visibility = if (body.isNullOrBlank()) View.GONE else View.VISIBLE
        }

        adView.callToActionView = adView.findViewById<Button>(R.id.adCallToAction).apply {
            val cta = ad.callToAction
            text = cta
            visibility = if (cta.isNullOrBlank()) View.GONE else View.VISIBLE
            isClickable = false // the SDK handles clicks on the whole NativeAdView
        }

        adView.iconView = adView.findViewById<ImageView>(R.id.adIcon).apply {
            val icon = ad.icon
            if (icon != null) {
                setImageDrawable(icon.drawable)
                visibility = View.VISIBLE
            } else {
                visibility = View.GONE
            }
        }

        adView.priceView = adView.findViewById<TextView>(R.id.adPrice).apply {
            val price = ad.price
            text = price
            visibility = if (price.isNullOrBlank()) View.GONE else View.VISIBLE
        }

        adView.storeView = adView.findViewById<TextView>(R.id.adStore).apply {
            val store = ad.store
            text = store
            visibility = if (store.isNullOrBlank()) View.GONE else View.VISIBLE
        }

        adView.starRatingView = adView.findViewById<RatingBar>(R.id.adStarRating).apply {
            val stars = ad.starRating
            if (stars != null) {
                rating = stars.toFloat()
                visibility = View.VISIBLE
            } else {
                visibility = View.GONE
            }
        }

        val media = ad.mediaContent
        val mediaView = adView.findViewById<MediaView>(R.id.adMedia)
        if (media != null) {
            mediaView.mediaContent = media
            adView.mediaView = mediaView
        } else {
            mediaView.visibility = View.GONE
        }

        // AdChoices overlay is rendered by the SDK itself on modern versions —
        // there is nothing to wire up here.

        container.addView(adView)
        adView.setNativeAd(ad)
    }

    // ===================== Interstitial (frequency capped) =====================

    private fun loadInterstitial() {
        if (!adsAllowed || interstitialAd != null) return
        InterstitialAd.load(
            this,
            BuildConfig.INTERSTITIAL_UNIT_ID,
            AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    interstitialAd = ad
                    ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                        override fun onAdDismissedFullScreenContent() {
                            interstitialAd = null
                            loadInterstitial()
                        }

                        override fun onAdFailedToShowFullScreenContent(error: AdError) {
                            interstitialAd = null
                            loadInterstitial()
                        }
                    }
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    interstitialAd = null
                }
            },
        )
    }

    /**
     * Called by the web app on every tap of the "Saya" nav item, so it is capped:
     * at most [MAX_INTERSTITIAL_PER_SESSION] shows per run, and never more often
     * than [MIN_INTERSTITIAL_INTERVAL_MS].
     */
    private fun showInterstitial() {
        if (!adsAllowed) return
        if (interstitialShowsThisSession >= MAX_INTERSTITIAL_PER_SESSION) {
            loadInterstitial()
            return
        }

        val now = System.currentTimeMillis()
        val last = prefs.getLong(KEY_LAST_INTERSTITIAL_AT, 0L)
        if (now - last < MIN_INTERSTITIAL_INTERVAL_MS) {
            loadInterstitial()
            return
        }

        val ad = interstitialAd
        if (ad == null) {
            loadInterstitial()
            return
        }

        interstitialShowsThisSession++
        prefs.edit().putLong(KEY_LAST_INTERSTITIAL_AT, now).apply()
        interstitialAd = null
        ad.show(this)
    }

    private val prefs by lazy { getSharedPreferences(PREFS_NAME, MODE_PRIVATE) }

    // ===================== JS bridge =====================

    /**
     * The web page can call these at any time, including while the activity is
     * going away — touching a destroyed WebView from here would crash the app.
     */
    private fun onWebViewReady(block: () -> Unit) {
        runOnUiThread {
            if (isFinishing || isDestroyed) return@runOnUiThread
            if (!::webView.isInitialized) return@runOnUiThread
            block()
        }
    }

    inner class WebBridge {
        @JavascriptInterface
        fun isNativeApp(): Boolean = true

        // Each of these must qualify with this@MainActivity — an unqualified call
        // would resolve to the bridge method itself and recurse forever.
        @JavascriptInterface
        fun showInterstitial(): Unit = onWebViewReady { this@MainActivity.showInterstitial() }

        @JavascriptInterface
        fun showTopBanner(): Unit = onWebViewReady { this@MainActivity.showTopBanner() }

        @JavascriptInterface
        fun hideTopBanner(): Unit = onWebViewReady { this@MainActivity.hideTopBanner() }

        @JavascriptInterface
        fun showNativeAd(): Unit = onWebViewReady { this@MainActivity.showNativeAd() }

        @JavascriptInterface
        fun hideNativeAd(): Unit = onWebViewReady { this@MainActivity.hideNativeAd() }

        /** Used by the offline page's "Coba lagi" button. */
        @JavascriptInterface
        fun reload(): Unit = onWebViewReady {
            loadAttempts = 0
            showingErrorPage = false
            webView.loadUrl(BuildConfig.WEB_URL)
        }
    }

    // ===================== Lifecycle =====================

    /** Tombol back: mundur dulu di riwayat WebView, baru keluar app. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK && webView.canGoBack()) {
            webView.goBack()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onPause() {
        webView.onPause()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        webView.onResume()
        CookieManager.getInstance().flush()
    }

    override fun onDestroy() {
        nativeAd?.destroy()
        nativeAd = null
        webView.destroy()
        super.onDestroy()
    }

    private companion object {
        const val TAG = "SefineMain"
        const val DEEP_LINK_SCHEME = "sefine"
        const val ERROR_PAGE = "file:///android_asset/error.html"
        const val PREFS_NAME = "sefine_ads"
        const val KEY_LAST_INTERSTITIAL_AT = "last_interstitial_at"
        const val MAX_INTERSTITIAL_PER_SESSION = 2
        const val MIN_INTERSTITIAL_INTERVAL_MS = 30_000L

        /** Attempts before showing the offline page (1 initial + retries). */
        const val MAX_LOAD_ATTEMPTS = 3
        const val RETRY_BASE_DELAY_MS = 1_200L
    }
}
