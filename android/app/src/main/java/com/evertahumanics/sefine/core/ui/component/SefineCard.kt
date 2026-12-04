package com.evertahumanics.sefine.core.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.evertahumanics.sefine.core.ui.theme.SefineShapes
import com.evertahumanics.sefine.core.ui.theme.SefineTheme

/**
 * Variants mirror the web's `glass` / `glass-strong` / `glass-subtle` utilities.
 */
enum class GlassVariant { Default, Strong, Subtle }

/**
 * The app's surface primitive — the web calls this `GlassCard`.
 *
 * The web achieves its look with `backdrop-filter: blur(16px) saturate(180%)`
 * over an animated blob background. Android cannot blur what sits behind a view
 * cheaply (`Modifier.blur` only blurs the composable's own content, and a real
 * backdrop blur needs `RenderEffect` on API 31+ with a per-frame cost). Since the
 * background is decorative. the glass is emulated instead: a translucent surface,
 * a hairline highlight border, and a soft shadow.
 */
@Composable
fun SefineCard(
    modifier: Modifier = Modifier,
    variant: GlassVariant = GlassVariant.Default,
    /** Diagonal highlight sweep, the web's `glass-sheen`. */
    sheen: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    shape: RoundedCornerShape = SefineShapes.glass,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = SefineTheme.colors
    val surface = when (variant) {
        GlassVariant.Default -> colors.glass
        GlassVariant.Strong -> colors.glassStrong
        GlassVariant.Subtle -> colors.glassSubtle
    }

    Box(
        modifier = modifier
            .shadow(elevation = 10.dp, shape = shape, clip = false)
            .clip(shape)
            // Opaque base coat. `Modifier.shadow` draws its blur *behind* the
            // card, and the glass tint is only 55-78% opaque, so without this
            // the shadow shows through the card as a grey wash over the content.
            .background(MaterialTheme.colorScheme.background)
            .background(surface)
            .border(width = 1.dp, color = colors.glassBorder, shape = shape),
    ) {
        if (sheen) {
            Box(
                Modifier
                    .matchParentSize()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.22f),
                                Color.White.copy(alpha = 0f),
                            ),
                        ),
                    ),
            )
        }
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}
