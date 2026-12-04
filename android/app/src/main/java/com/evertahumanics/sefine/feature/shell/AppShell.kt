package com.evertahumanics.sefine.feature.shell

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.evertahumanics.sefine.core.ui.theme.ThemePreference
import com.evertahumanics.sefine.feature.ads.AdsManager
import com.evertahumanics.sefine.feature.transactions.TransactionSheet
import com.evertahumanics.sefine.feature.transactions.TransactionsViewModel
import com.evertahumanics.sefine.navigation.SessionViewModel

/**
 * Shared chrome for the authenticated screens: the floating top bar and the
 * bottom nav with its centre FAB, mirroring the web's `MobileShell`.
 *
 * The quick-add sheet lives here so the FAB can open it from any tab. It uses
 * its own view-model instance because the sheet needs a fresh account/category
 * list regardless of which screen is on top.
 */
@Composable
fun AppShell(
    currentRoute: String,
    onNavigate: (String) -> Unit,
    sessionViewModel: SessionViewModel,
    themePreference: ThemePreference,
    darkTheme: Boolean,
    content: @Composable () -> Unit,
) {
    val session = sessionViewModel.session
    val orgId = session?.activeOrgId
    var quickAddOpen by remember { mutableStateOf(false) }

    // The passcode gate wraps the whole authenticated app, like the web's layout
    // wrapping `MobileShell` in `<AppLock>`.
    AppLock(
        hasPasscode = session?.hasPasscode == true,
        unlocked = sessionViewModel.appUnlocked,
        email = session?.email,
        onUnlocked = { sessionViewModel.markAppUnlocked() },
        onRequestReset = { sessionViewModel.requestPasscodeReset() },
        resetJustConsumed = session?.passcodeResetPending == true,
        onResetToastShown = { sessionViewModel.consumePasscodeReset() },
    ) {

    // The interstitial fires on the *tap* that opens "Saya", exactly where the
    // web calls it. Deriving it from the route instead would also fire when
    // returning from a settings sub-screen, which is not a tab switch.
    val activity = LocalContext.current as? android.app.Activity

    // Hoisted out of the `if` below: viewModel() must not be called conditionally.
    val quickAddViewModel: TransactionsViewModel = viewModel()
    val quickAddState by quickAddViewModel.state.collectAsStateWithLifecycle()

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            SefineTopBar(
                memberships = session?.memberships.orEmpty(),
                activeOrgId = session?.activeOrgId,
                onSelectOrg = { sessionViewModel.switchOrganization(it) },
                darkTheme = darkTheme,
                onToggleTheme = { themePreference.toggleDark(darkTheme) },
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize(),
            ) {
                content()
            }

            SefineBottomNav(
                currentRoute = currentRoute,
                onNavigate = { route ->
                    // Only a genuine move onto "Saya" from another tab counts.
                    if (activity != null &&
                        route == com.evertahumanics.sefine.navigation.Routes.SETTINGS &&
                        currentRoute != route
                    ) {
                        // AdsManager enforces the per-session and interval caps.
                        AdsManager.showInterstitial(activity)
                    }
                    onNavigate(route)
                },
                onQuickAdd = { quickAddOpen = true },
                modifier = Modifier.navigationBarsPadding(),
            )
        }
    }

    if (quickAddOpen && orgId != null) {
        // The sheet needs its pickers populated before it is shown.
        LaunchedEffect(quickAddOpen, orgId) {
            quickAddViewModel.refresh(orgId)
        }

        TransactionSheet(
            accounts = quickAddState.accounts,
            categories = quickAddState.categories,
            currency = session?.currency ?: "IDR",
            saving = quickAddState.saving,
            onDismiss = { quickAddOpen = false },
            onSubmit = { type, amount, accountId, toAccountId, categoryId, description, date ->
                quickAddViewModel.create(
                    orgId = orgId,
                    type = type,
                    amount = amount,
                    accountId = accountId,
                    toAccountId = toAccountId,
                    categoryId = categoryId,
                    description = description,
                    date = date,
                    onSuccess = { quickAddOpen = false },
                )
            },
        )
    }
    }
}
