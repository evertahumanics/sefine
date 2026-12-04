package com.evertahumanics.sefine.core.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.evertahumanics.sefine.core.ui.theme.SefineShapes
import com.evertahumanics.sefine.core.ui.theme.SefineTheme

/**
 * Form field matching the web's `Input` at `h-11`: 44dp tall, `rounded-lg`, a
 * hairline border, and a focus ring in the primary colour.
 *
 * This is a `BasicTextField` rather than an `OutlinedTextField` on purpose —
 * Material's outlined field enforces a 56dp minimum height, which made every form
 * noticeably taller than the web's.
 */
@Composable
fun SefineTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    error: String? = null,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    isPassword: Boolean = false,
    prefix: String? = null,
    minLines: Int = 1,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val scheme = MaterialTheme.colorScheme
    var revealed by remember { mutableStateOf(false) }

    val borderColor = when {
        error != null -> scheme.error
        focused -> scheme.primary
        // `--input`. The web's Input is `border border-input` and nothing else —
        // no fill. Any darker and the field reads as a filled grey box.
        else -> scheme.outlineVariant
    }

    Column(modifier = modifier.fillMaxWidth()) {
        if (label != null) {
            Text(
                text = label,
                style = SefineTheme.text.sectionTitle,
                color = scheme.onSurface,
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (minLines > 1) 88.dp else 44.dp)
                .clip(SefineShapes.control)
                // The web's input is `bg-transparent` — only the border defines it.
                .background(Color.Transparent)
                .border(width = if (focused || error != null) 1.5.dp else 1.dp, color = borderColor, shape = SefineShapes.control)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            prefix?.let {
                Text(text = it, style = SefineTheme.text.body, color = scheme.onSurfaceVariant)
            }

            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.weight(1f),
                enabled = enabled,
                singleLine = singleLine,
                minLines = minLines,
                textStyle = SefineTheme.text.body.copy(color = scheme.onSurface),
                cursorBrush = SolidColor(scheme.primary),
                interactionSource = interaction,
                keyboardOptions = KeyboardOptions(
                    // A password field must ask the IME for a password keyboard, or
                    // it offers autocorrect and suggestions over a secret. Only
                    // substitute the default when the caller did not pick one —
                    // forcing it unconditionally would override `NumberPassword`
                    // and hand a numeric PIN field an alphabetic keypad.
                    keyboardType = when {
                        isPassword && keyboardType == KeyboardType.Text -> KeyboardType.Password
                        else -> keyboardType
                    },
                    imeAction = imeAction,
                ),
                visualTransformation = if (isPassword && !revealed) {
                    PasswordVisualTransformation()
                } else {
                    VisualTransformation.None
                },
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (value.isEmpty() && placeholder != null) {
                            Text(
                                text = placeholder,
                                style = LocalTextStyle.current,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                        inner()
                    }
                },
            )

            // The web puts an eye toggle inside password fields (`pr-10`).
            if (isPassword) {
                SefineIconButton(
                    onClick = { revealed = !revealed },
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        imageVector = if (revealed) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = if (revealed) "Sembunyikan sandi" else "Tampilkan sandi",
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        if (error != null) {
            Text(
                text = error,
                style = SefineTheme.text.caption,
                color = scheme.error,
                modifier = Modifier.padding(start = 4.dp, top = 4.dp),
            )
        }
    }
}
