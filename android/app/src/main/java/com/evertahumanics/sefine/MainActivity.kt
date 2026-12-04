package com.evertahumanics.sefine

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.evertahumanics.sefine.core.ui.theme.SefineTheme
import com.evertahumanics.sefine.core.ui.theme.ThemeMode
import com.evertahumanics.sefine.core.ui.theme.ThemePreference
import com.evertahumanics.sefine.feature.ads.AdsManager
import com.evertahumanics.sefine.navigation.SefineNavHost

/**
 * Compose host. The app is a single activity; navigation, the shell and every
 * screen are Compose.
 *
 * This replaced the WebView wrapper entirely — no WebView remains.
 */
class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val themePreference = ThemePreference(this)

        // Ads are gated on UMP consent; the SDK only initialises once that settles
        // (and only when consent actually permits requesting ads).
        AdsManager.requestConsent(this) { allowed ->
            if (allowed) AdsManager.initialize(this)
        }

        setContent {
            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (themePreference.themeMode) {
                ThemeMode.Light -> false
                ThemeMode.Dark -> true
                ThemeMode.System -> systemDark
            }

            SefineTheme(
                darkTheme = darkTheme,
                hideAmounts = themePreference.hideAmounts,
            ) {
                androidx.compose.runtime.CompositionLocalProvider(
                    com.evertahumanics.sefine.core.ui.theme.LocalThemePreference provides themePreference,
                ) {
                    Box(Modifier.fillMaxSize()) {
                        SefineNavHost(
                            themePreference = themePreference,
                            darkTheme = darkTheme,
                        )
                    }
                }
            }
        }
    }
}
