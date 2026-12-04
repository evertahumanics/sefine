package com.evertahumanics.sefine

import android.app.Application
import com.evertahumanics.sefine.feature.ads.AdsManager

/**
 * Application entry. AdMob is initialised here (once, at startup) and again only
 * when UMP consent settles to "may request ads" — the two are separate gates
 * because requesting ads without consent is the thing that must not happen.
 */
class App : Application() {
    override fun onCreate() {
        super.onCreate()
        AdsManager.initialize(this)
    }
}
