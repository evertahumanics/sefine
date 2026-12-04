package com.evertahumanics.sefine.core.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import com.evertahumanics.sefine.core.ui.theme.BlobACyan
import com.evertahumanics.sefine.core.ui.theme.BlobAIndigo
import com.evertahumanics.sefine.core.ui.theme.BlobBTeal
import com.evertahumanics.sefine.core.ui.theme.BlobBViolet
import com.evertahumanics.sefine.core.ui.theme.BlobCBlue
import com.evertahumanics.sefine.core.ui.theme.BlobCLagoon
import com.evertahumanics.sefine.core.ui.theme.SefineTheme

/**
 * The web's `.sefine-bg`: the `--app-bg` wash plus three blurred blobs.
 *
 * Geometry below is a direct port of `.blob-a/b/c`, including the CSS unit: a
 * blob's width/height and its offsets are fractions of `vmax` (the *longer*
 * viewport side), not of width or height — that is what makes the layout hold up
 * as the viewport changes. Blob-c alone is placed in percentages.
 *
 * The blobs are drawn **static**, and without the web's `blur(64px)`. Repainting
 * an animated blurred layer every frame costs battery for something purely
 * decorative, and a radial gradient falling to zero alpha already reads as a
 * glow. This is the one deliberate deviation in the background.
 */
@Composable
fun AppBackground(modifier: Modifier = Modifier) {
    val stops = SefineTheme.colors.appBackground
    val blobOpacity = SefineTheme.colors.blobOpacity

    Canvas(modifier = modifier.fillMaxSize()) {
        // --app-bg is `radial-gradient(120% 120% at 80% -10%)` — an *ellipse*.
        // Brush.radialGradient only draws circles, so squash the canvas instead:
        // a circle drawn in the squashed space becomes the ellipse on screen.
        // Drawing it as a plain circle instead puts the gradient's falloff in the
        // wrong place, which washes out the whole top half.
        val squash = size.height / size.width
        scale(scaleX = 1f, scaleY = squash, pivot = Offset.Zero) {
            drawRect(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0f to stops[0],
                        0.45f to stops[1],
                        1f to stops[2],
                    ),
                    center = Offset(size.width * 0.8f, -size.width * 0.1f),
                    radius = size.width * 1.2f,
                ),
                topLeft = Offset.Zero,
                size = Size(size.width, size.height / squash),
            )
        }

        val vmax = size.maxDimension // CSS vmax == max(vw, vh)

        // .blob-a — 46vmax, top -14vmax, right -10vmax: the cyan glow bleeding in
        // from the top-right corner.
        drawBlob(
            boxSize = 0.46f * vmax,
            center = Offset(size.width - 0.13f * vmax, 0.09f * vmax),
            inner = BlobACyan,
            outer = BlobAIndigo,
            opacity = blobOpacity,
        )

        // .blob-b — 40vmax, bottom -12vmax, left -12vmax.
        drawBlob(
            boxSize = 0.40f * vmax,
            center = Offset(0.08f * vmax, size.height - 0.08f * vmax),
            inner = BlobBTeal,
            outer = BlobBViolet,
            opacity = blobOpacity,
        )

        // .blob-c — 30vmax, top 30%, left 40% (the only percentage-placed one).
        drawBlob(
            boxSize = 0.30f * vmax,
            center = Offset(size.width * 0.40f + 0.15f * vmax, size.height * 0.30f + 0.15f * vmax),
            inner = BlobCBlue,
            outer = BlobCLagoon,
            opacity = blobOpacity,
        )
    }
}

/**
 * One `.sefine-bg span`: a `radial-gradient` filling a circle, at [opacity].
 *
 * Stops mirror the CSS gradient's own interpolation — stop 1 opaque, stop 2 at
 * its declared alpha — so the falloff color matches rather than drifting toward
 * a washed-out midpoint.
 */
private fun DrawScope.drawBlob(
    boxSize: Float,
    center: Offset,
    inner: Color,
    outer: Color,
    opacity: Float,
) {
    val radius = boxSize / 2f
    val midAlpha = opacity * (inner.alpha + outer.alpha) / 2f

    // Fade to the blob's own colour at alpha 0, never to `Color.Transparent`.
    // The latter is transparent *black*; gradients that interpolate toward it
    // turn grey at the midpoint under non-premultiplied interpolation.
    drawCircle(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0f to inner.copy(alpha = opacity),
                0.55f to lerp(inner, outer, 0.5f).copy(alpha = midAlpha),
                1f to outer.copy(alpha = 0f),
            ),
            center = center,
            radius = radius,
        ),
        radius = radius,
        center = center,
    )
}
