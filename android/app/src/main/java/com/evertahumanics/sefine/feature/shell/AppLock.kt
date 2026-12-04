package com.evertahumanics.sefine.feature.shell

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.evertahumanics.sefine.core.data.SefineRepository
import com.evertahumanics.sefine.core.ui.theme.SefineShapes
import com.evertahumanics.sefine.core.ui.theme.SefineTheme
import com.evertahumanics.sefine.feature.auth.BrandMark
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The web's `AppLock`: a 6-digit PIN gate over the whole app, shown once per
 * app session. "Lupa passcode" requests a reset and signs out — signing back in
 * proves mailbox ownership, which authorises the clear.
 *
 * `unlocked` is owned by the caller rather than remembered here: every bottom-nav
 * tab composes its own `AppShell`, so a local flag would reset on each tab switch
 * and re-lock the app. The caller keeps it at the activity scope, which survives
 * navigation but not process death — matching `sessionStorage` on the web.
 */
@Composable
fun AppLock(
    hasPasscode: Boolean,
    unlocked: Boolean,
    email: String?,
    onUnlocked: () -> Unit,
    onRequestReset: () -> Unit,
    resetJustConsumed: Boolean,
    onResetToastShown: () -> Unit,
    content: @Composable () -> Unit,
) {
    // A pending reset means the PIN has just been cleared server-side; skip the
    // gate and tell the user once.
    LaunchedEffect(resetJustConsumed) {
        if (resetJustConsumed) {
            onUnlocked()
            onResetToastShown()
        }
    }

    if (hasPasscode && !unlocked) {
        LockScreen(
            email = email,
            onUnlocked = onUnlocked,
            onForgot = onRequestReset,
        )
    } else {
        content()
    }
}

@Composable
private fun LockScreen(
    email: String?,
    onUnlocked: () -> Unit,
    onForgot: () -> Unit,
) {
    val repo = remember { SefineRepository() }
    val scope = rememberCoroutineScope()

    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }

    val shake by animateFloatAsState(if (error) 8f else 0f, label = "shake")

    // Submit as soon as the sixth digit lands, like the web.
    LaunchedEffect(pin) {
        if (pin.length < 6) return@LaunchedEffect
        checking = true
        val ok = runCatching { repo.verifyPasscode(pin) }.getOrDefault(false)
        checking = false
        if (ok) {
            onUnlocked()
        } else {
            error = true
            delay(650)
            pin = ""
            error = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            BrandMark(size = 40.dp)
            Spacer(Modifier.height(20.dp))
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.height(10.dp))
            Text("Masukkan PIN", style = SefineTheme.text.pageTitle)
            email?.let {
                Text(
                    text = it,
                    style = SefineTheme.text.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(24.dp))

            // Six dots
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(start = (shake * 2).dp),
            ) {
                repeat(6) { index ->
                    val filled = index < pin.length
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(SefineShapes.pill)
                            .background(
                                when {
                                    error -> MaterialTheme.colorScheme.error
                                    filled -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                },
                            ),
                    )
                }
            }

            Spacer(Modifier.height(28.dp))

            if (checking) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Memeriksa…",
                    style = SefineTheme.text.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Keypad(
                    onDigit = { d -> if (pin.length < 6) pin += d },
                    onDelete = { pin = pin.dropLast(1) },
                )
            }

            Spacer(Modifier.height(16.dp))
            Text(
                text = "Lupa passcode?",
                style = SefineTheme.text.body,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(SefineShapes.control)
                    .clickable(onClick = onForgot)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun Keypad(onDigit: (Char) -> Unit, onDelete: () -> Unit) {
    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
        listOf("", "0", "del"),
    )
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                row.forEach { key ->
                    when (key) {
                        "" -> Spacer(Modifier.width(64.dp).height(56.dp))
                        "del" -> KeyButton(onClick = onDelete) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Backspace,
                                contentDescription = "Hapus",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        else -> KeyButton(onClick = { onDigit(key.first()) }) {
                            Text(
                                text = key,
                                fontSize = 22.sp,
                                style = SefineTheme.text.body,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KeyButton(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .size(width = 64.dp, height = 56.dp)
            .clip(SefineShapes.control)
            .clickable(onClick = onClick)
            .alpha(1f),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}
