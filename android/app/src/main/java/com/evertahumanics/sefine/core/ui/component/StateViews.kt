package com.evertahumanics.sefine.core.ui.component

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.evertahumanics.sefine.core.ui.theme.SefineShapes
import com.evertahumanics.sefine.core.ui.theme.SefineTheme

/**
 * Centred icon + title + hint inside a card — the shape every list screen in the
 * web app uses when it has nothing to show.
 */
@Composable
fun SefineEmptyState(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    hint: String? = null,
) {
    SefineCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp),
                )
            }
            Text(
                text = title,
                style = SefineTheme.text.caption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (hint != null) {
                Text(
                    text = hint,
                    style = SefineTheme.text.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/**
 * Failure state for a screen that could not load. The app is online-only, so a
 * retry is the only useful action.
 */
@Composable
fun SefineErrorState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    retrying: Boolean = false,
) {
    SefineCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.WarningAmber,
                contentDescription = null,
                tint = SefineTheme.colors.warning,
                modifier = Modifier.size(26.dp),
            )
            Text(
                text = message,
                style = SefineTheme.text.caption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            SefineTextButton(
                text = "Coba lagi",
                onClick = onRetry,
                loading = retrying,
                variant = SefineButtonVariant.Outline,
            )
        }
    }
}

/** A pulsing rounded block — mirrors the web's `animate-pulse` skeleton. */
@Composable
fun SefineSkeleton(
    modifier: Modifier = Modifier,
    width: Dp? = null,
    height: Dp = 16.dp,
) {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "skeleton-alpha",
    )
    val sized = if (width != null) Modifier.width(width) else Modifier.fillMaxWidth()
    Box(
        modifier = modifier
            .then(sized)
            .height(height)
            .clip(SefineShapes.md)
            .alpha(alpha)
            .background(MaterialTheme.colorScheme.surfaceVariant),
    )
}

/**
 * Placeholder shown while the dashboard loads: title line, two stat tiles, a
 * wide card, then list rows — the same silhouette as the real content.
 */
@Composable
fun DashboardSkeleton(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SefineSkeleton(width = 70.dp, height = 12.dp)
            SefineSkeleton(width = 190.dp, height = 30.dp)
            SefineSkeleton(width = 110.dp, height = 12.dp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SefineCard(modifier = Modifier.weight(1f), variant = GlassVariant.Subtle) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SefineSkeleton(width = 90.dp, height = 12.dp)
                    SefineSkeleton(width = 70.dp, height = 18.dp)
                }
            }
            SefineCard(modifier = Modifier.weight(1f), variant = GlassVariant.Subtle) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SefineSkeleton(width = 90.dp, height = 12.dp)
                    SefineSkeleton(width = 70.dp, height = 18.dp)
                }
            }
        }
        SefineCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SefineSkeleton(width = 140.dp, height = 14.dp)
                repeat(3) { SefineSkeleton(height = 12.dp) }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            repeat(4) { SefineSkeleton(height = 40.dp) }
            Spacer(Modifier.height(2.dp))
        }
    }
}
