package com.evertahumanics.sefine.feature.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.evertahumanics.sefine.core.ui.theme.BrandGradientEnd
import com.evertahumanics.sefine.core.ui.theme.BrandGradientStart
import com.evertahumanics.sefine.core.ui.theme.SefineShapes
import com.evertahumanics.sefine.core.ui.theme.SefineTheme
import com.evertahumanics.sefine.navigation.Routes

/**
 * Mirror of the web's bottom nav: Beranda · Transaksi · [+ FAB] · Keuangan · Saya.
 * The FAB sits between the second and third links, exactly as the web slices
 * `navLinks` around it.
 */
@Composable
fun SefineBottomNav(
    currentRoute: String,
    onNavigate: (String) -> Unit,
    onQuickAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 448.dp)
                .align(Alignment.Center)
                .clip(SefineShapes.glass)
                .background(SefineTheme.colors.glassStrong)
                .border(1.dp, SefineTheme.colors.glassBorder, SefineShapes.glass)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NavItem(
                label = "Beranda",
                icon = Icons.Filled.Home,
                selected = currentRoute == Routes.HOME,
                onClick = { onNavigate(Routes.HOME) },
                modifier = Modifier.weight(1f),
            )
            NavItem(
                label = "Transaksi",
                icon = Icons.Filled.ReceiptLong,
                selected = currentRoute == Routes.TRANSACTIONS,
                onClick = { onNavigate(Routes.TRANSACTIONS) },
                modifier = Modifier.weight(1f),
            )

            // The FAB floats above the bar, so it needs its own space in the row.
            Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                QuickAddFab(onClick = onQuickAdd)
            }

            NavItem(
                label = "Keuangan",
                icon = Icons.Filled.GridView,
                selected = currentRoute == Routes.KEUANGAN,
                onClick = { onNavigate(Routes.KEUANGAN) },
                modifier = Modifier.weight(1f),
            )
            NavItem(
                label = "Saya",
                icon = Icons.Filled.Person,
                selected = currentRoute == Routes.SETTINGS,
                onClick = { onNavigate(Routes.SETTINGS) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun NavItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tint = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Column(
        modifier = modifier
            .clip(SefineShapes.control)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
        Text(text = label, style = SefineTheme.text.navLabel, color = tint)
    }
}

@Composable
private fun QuickAddFab(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .shadow(elevation = 10.dp, shape = RoundedCornerShape(percent = 50))
            .clip(RoundedCornerShape(percent = 50))
            .background(Brush.linearGradient(listOf(BrandGradientStart, Color(0xFF2563EB))))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Filled.Add,
            contentDescription = "Catat transaksi",
            tint = Color.White,
            modifier = Modifier.size(24.dp),
        )
    }
}
