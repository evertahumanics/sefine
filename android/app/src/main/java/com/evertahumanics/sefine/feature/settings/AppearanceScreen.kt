package com.evertahumanics.sefine.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.evertahumanics.sefine.core.ui.component.SefineCard
import com.evertahumanics.sefine.core.ui.component.SettingsScaffold
import com.evertahumanics.sefine.core.ui.theme.SefineShapes
import com.evertahumanics.sefine.core.ui.theme.SefineTheme
import com.evertahumanics.sefine.core.ui.theme.ThemeMode
import com.evertahumanics.sefine.core.ui.theme.ThemePreference

/** Screen for the web's `/settings/appearance`. Stored on-device only. */
@Composable
fun AppearanceScreen(
    themePreference: ThemePreference,
    onBack: () -> Unit,
) {
    val options = listOf(
        Triple(ThemeMode.Light, "Terang", Icons.Filled.LightMode),
        Triple(ThemeMode.Dark, "Gelap", Icons.Filled.DarkMode),
        Triple(ThemeMode.System, "Sistem", Icons.Filled.Settings),
    )

    SettingsScaffold(title = "Tampilan", onBack = onBack) {
        SefineCard {
            Text("Tema", style = SefineTheme.text.sectionTitle)
            Text(
                text = "Pilih tampilan aplikasi (disimpan di perangkat ini).",
                style = SefineTheme.text.caption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEach { (mode, label, icon) ->
                    ThemeOption(
                        label = label,
                        icon = icon,
                        active = themePreference.themeMode == mode,
                        onClick = { themePreference.updateThemeMode(mode) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemeOption(
    label: String,
    icon: ImageVector,
    active: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(SefineShapes.control)
            .border(
                width = 1.dp,
                color = if (active) scheme.primary else scheme.outline,
                shape = SefineShapes.control,
            )
            .background(if (active) scheme.primary.copy(alpha = 0.10f) else androidx.compose.ui.graphics.Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) scheme.primary else scheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = label,
            style = SefineTheme.text.body,
            color = if (active) scheme.primary else scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
