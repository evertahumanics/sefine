package com.evertahumanics.sefine.feature.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.evertahumanics.sefine.core.ui.theme.BrandGradientEnd
import com.evertahumanics.sefine.core.ui.theme.BrandGradientStart
import com.evertahumanics.sefine.core.ui.theme.GeistSans
import com.evertahumanics.sefine.core.ui.theme.SefineShapes
import com.evertahumanics.sefine.core.ui.theme.SefineTheme
import com.evertahumanics.sefine.core.data.MembershipRow

/**
 * The web's top bar is a floating glass pill: org switcher on the left, theme
 * toggle on the right.
 *
 * The web also has an AI shortcut here. It is deliberately absent from this
 * build: the `ai-chat` backend still needs work, so only the entry point is
 * withheld — `ChatScreen` and `Routes.CHAT` remain intact and this button is
 * all that has to come back.
 */
@Composable
fun SefineTopBar(
    memberships: List<MembershipRow>,
    activeOrgId: String?,
    onSelectOrg: (String) -> Unit,
    darkTheme: Boolean,
    onToggleTheme: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val active = memberships.firstOrNull { it.organizationId == activeOrgId }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .clip(SefineShapes.glass)
                .background(SefineTheme.colors.glassStrong)
                .border(1.dp, SefineTheme.colors.glassBorder, SefineShapes.glass)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            OrgSwitcher(
                active = active,
                memberships = memberships,
                expanded = menuOpen,
                onExpandedChange = { menuOpen = it },
                onSelectOrg = onSelectOrg,
            )

            Row(Modifier.weight(1f)) {}

            ThemeToggle(darkTheme = darkTheme, onToggle = onToggleTheme)
        }
    }
}

@Composable
private fun OrgSwitcher(
    active: MembershipRow?,
    memberships: List<MembershipRow>,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onSelectOrg: (String) -> Unit,
) {
    Box {
        Row(
            modifier = Modifier
                .clip(SefineShapes.control)
                .clickable { onExpandedChange(true) }
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            OrgAvatar(name = active?.organization?.name ?: "Sefine")
            Column {
                Text(
                    text = active?.organization?.name ?: "Sefine",
                    style = SefineTheme.text.sectionTitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                active?.role?.let {
                    Text(
                        text = it.replaceFirstChar { c -> c.uppercase() },
                        style = SefineTheme.text.tinyLabel,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Icon(
                imageVector = Icons.Filled.KeyboardArrowDown,
                contentDescription = "Ganti organisasi",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
        }

        DropdownMenu(expanded = expanded, onDismissRequest = { onExpandedChange(false) }) {
            Text(
                text = "Organisasi Anda",
                style = SefineTheme.text.tinyLabel,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
            memberships.forEach { m ->
                DropdownMenuItem(
                    text = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(m.organization?.name ?: "-", style = SefineTheme.text.body)
                            if (m.organizationId == active?.organizationId) {
                                Text(
                                    text = "•",
                                    color = MaterialTheme.colorScheme.primary,
                                    style = SefineTheme.text.body,
                                )
                            }
                        }
                    },
                    onClick = {
                        onSelectOrg(m.organizationId)
                        onExpandedChange(false)
                    },
                )
            }
        }
    }
}

/** Two-letter initials on a gradient square — the web's org avatar. */
@Composable
fun OrgAvatar(name: String, modifier: Modifier = Modifier, size: androidx.compose.ui.unit.Dp = 28.dp) {
    val initials = name.trim()
        .split(" ")
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercase() }
        .ifBlank { "S" }

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(11.52.dp))
            .background(Brush.linearGradient(listOf(BrandGradientStart, BrandGradientEnd))),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initials,
            fontFamily = GeistSans,
            fontWeight = FontWeight.Bold,
            fontSize = 9.6.sp,
            color = Color.White,
        )
    }
}

@Composable
private fun ThemeToggle(darkTheme: Boolean, onToggle: () -> Unit) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(SefineShapes.control)
            .clickable(onClick = onToggle),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (darkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
            contentDescription = if (darkTheme) "Mode terang" else "Mode gelap",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}
