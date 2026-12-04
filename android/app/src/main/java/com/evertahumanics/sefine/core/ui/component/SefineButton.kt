package com.evertahumanics.sefine.core.ui.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.evertahumanics.sefine.core.ui.theme.SefineShapes
import com.evertahumanics.sefine.core.ui.theme.SefineTheme

/** Matches the web button's `cva` variants. */
enum class SefineButtonVariant { Default, Outline, Secondary, Ghost, Destructive }

/** The web's control heights (`h-6/h-7/h-8/h-9`, plus `h-11` for form fields). */
enum class SefineButtonSize(val height: Dp) {
    Xs(24.dp),
    Sm(28.dp),
    Md(32.dp),
    Lg(36.dp),
    Form(44.dp),
}

/**
 * Button built on `Surface` rather than Material's `Button` so the exact control
 * height and horizontal padding from the web can be honoured — Material's button
 * enforces its own 40dp minimum, which would make every control taller than the web.
 */
@Composable
fun SefineButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: SefineButtonVariant = SefineButtonVariant.Default,
    size: SefineButtonSize = SefineButtonSize.Md,
    enabled: Boolean = true,
    loading: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(horizontal = 10.dp),
    shape: RoundedCornerShape = SefineShapes.control,
    content: @Composable RowScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val interactive = enabled && !loading

    val container = when (variant) {
        SefineButtonVariant.Default -> scheme.primary
        SefineButtonVariant.Outline -> Color.Transparent
        SefineButtonVariant.Secondary -> scheme.secondary
        SefineButtonVariant.Ghost -> Color.Transparent
        // The web tints destructive buttons rather than filling them.
        SefineButtonVariant.Destructive -> scheme.error.copy(alpha = 0.10f)
    }
    val contentColor = when (variant) {
        SefineButtonVariant.Default -> scheme.onPrimary
        SefineButtonVariant.Outline -> scheme.onBackground
        SefineButtonVariant.Secondary -> scheme.onSecondary
        SefineButtonVariant.Ghost -> scheme.onBackground
        SefineButtonVariant.Destructive -> scheme.error
    }
    val border = when (variant) {
        SefineButtonVariant.Outline -> BorderStroke(1.dp, scheme.outline)
        else -> null
    }

    // An explicit `color` overrides Surface's own disabled variant, so a disabled
    // primary button would still look fully tappable. Fade it explicitly.
    val effectiveContainer = if (interactive) container else container.copy(alpha = 0.38f)
    val effectiveContent = if (interactive) contentColor else contentColor.copy(alpha = 0.55f)

    Surface(
        onClick = onClick,
        modifier = modifier.height(size.height),
        enabled = interactive,
        shape = shape,
        color = effectiveContainer,
        contentColor = effectiveContent,
        border = border,
    ) {
        Row(
            modifier = Modifier.padding(contentPadding),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = effectiveContent,
                )
            }
            content()
        }
    }
}

/** Icon-only button (`size-8` in the web). */
@Composable
fun SefineIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.onBackground,
    content: @Composable () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.size(32.dp),
        enabled = enabled,
        shape = SefineShapes.control,
        color = Color.Transparent,
        contentColor = tint,
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) { content() }
    }
}

/** A button whose label is text — the overwhelmingly common case. */
@Composable
fun SefineTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: SefineButtonVariant = SefineButtonVariant.Default,
    size: SefineButtonSize = SefineButtonSize.Md,
    enabled: Boolean = true,
    loading: Boolean = false,
    fullWidth: Boolean = false,
) {
    SefineButton(
        onClick = onClick,
        modifier = if (fullWidth) modifier.fillMaxWidth() else modifier,
        variant = variant,
        size = size,
        enabled = enabled,
        loading = loading,
        contentPadding = PaddingValues(
            horizontal = if (size == SefineButtonSize.Form) 16.dp else 10.dp,
        ),
    ) {
        Text(text = text, style = SefineTheme.text.sectionTitle)
    }
}
