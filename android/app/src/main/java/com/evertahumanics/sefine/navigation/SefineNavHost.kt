package com.evertahumanics.sefine.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.evertahumanics.sefine.BuildConfig
import com.evertahumanics.sefine.core.ui.component.AppBackground
import com.evertahumanics.sefine.core.ui.theme.ThemePreference
import com.evertahumanics.sefine.feature.auth.ForgotPasswordScreen
import com.evertahumanics.sefine.feature.auth.LoginScreen
import com.evertahumanics.sefine.feature.auth.RegisterScreen
import com.evertahumanics.sefine.feature.auth.WelcomeScreen
import com.evertahumanics.sefine.feature.chat.ChatScreen
import com.evertahumanics.sefine.feature.home.HomeScreen
import com.evertahumanics.sefine.feature.keuangan.BillsScreen
import com.evertahumanics.sefine.feature.keuangan.KeuanganScreen
import com.evertahumanics.sefine.feature.settings.AccountsScreen
import com.evertahumanics.sefine.feature.settings.AppearanceScreen
import com.evertahumanics.sefine.feature.settings.CategoriesScreen
import com.evertahumanics.sefine.feature.settings.CreditsScreen
import com.evertahumanics.sefine.feature.settings.IntegrationsScreen
import com.evertahumanics.sefine.feature.settings.MembersScreen
import com.evertahumanics.sefine.feature.settings.OrganizationsScreen
import com.evertahumanics.sefine.feature.settings.PasswordScreen
import com.evertahumanics.sefine.feature.settings.SecurityScreen
import com.evertahumanics.sefine.feature.settings.SettingsScreen
import com.evertahumanics.sefine.feature.shell.AppShell
import com.evertahumanics.sefine.feature.transactions.TransactionsScreen

/**
 * Resolved session state, mirroring the web's `getSessionContext()` gate:
 * signed out → login, signed in without an org → welcome, otherwise the app.
 */
enum class AuthGate { Loading, SignedOut, NeedsOrg, Ready }

/**
 * Shared chrome for a settings sub-screen: the background wash plus system-bar
 * insets, and the session values every sub-screen needs. Renders nothing while
 * the session is unresolved rather than passing nulls down.
 */
@Composable
private fun SettingsSubScreenHost(
    sessionViewModel: SessionViewModel,
    content: @Composable (orgId: String, role: String?, currency: String) -> Unit,
) {
    val session = sessionViewModel.session ?: return
    val orgId = session.activeOrgId ?: return

    Box(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        content(orgId, session.role, session.currency)
    }
}

@Composable
fun SefineNavHost(
    themePreference: ThemePreference,
    darkTheme: Boolean,
    sessionViewModel: SessionViewModel = viewModel(),
) {
    val navController = rememberNavController()
    val gate = sessionViewModel.gate

    // Enter the right part of the graph whenever the gate resolves or changes.
    LaunchedEffect(gate) {
        val target = when (gate) {
            AuthGate.Loading -> null
            // "Lupa kata sandi" stops here too: resetting happens in the browser,
            // so the app stays signed out until the user comes back and logs in.
            AuthGate.SignedOut -> Routes.LOGIN
            AuthGate.NeedsOrg -> Routes.WELCOME
            AuthGate.Ready -> Routes.HOME
        } ?: return@LaunchedEffect

        val current = navController.currentDestination?.route
        val alreadyThere = when (gate) {
            AuthGate.SignedOut ->
                current == Routes.LOGIN ||
                    current == Routes.REGISTER ||
                    current == Routes.FORGOT_PASSWORD
            AuthGate.NeedsOrg -> current == Routes.WELCOME
            AuthGate.Ready -> Routes.isAuthenticated(current)
            AuthGate.Loading -> true
        }
        if (!alreadyThere) {
            navController.navigate(target) {
                popUpTo(navController.graph.id) { inclusive = true }
                launchSingleTop = true
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        AppBackground()

        if (gate == AuthGate.Loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Box
        }

        NavHost(navController = navController, startDestination = Routes.LOGIN) {
            composable(Routes.LOGIN) {
                LoginScreen(
                    onSignedIn = { sessionViewModel.refresh() },
                    onGoToRegister = { navController.navigate(Routes.REGISTER) },
                    onGoToForgotPassword = { navController.navigate(Routes.FORGOT_PASSWORD) },
                )
            }
            composable(Routes.FORGOT_PASSWORD) {
                ForgotPasswordScreen(
                    onGoToLogin = { navController.popBackStack() },
                )
            }
            composable(Routes.REGISTER) {
                RegisterScreen(
                    onRegistered = { sessionViewModel.refresh() },
                    onGoToLogin = { navController.popBackStack() },
                )
            }
            composable(Routes.WELCOME) {
                WelcomeScreen(
                    onReady = { sessionViewModel.refresh() },
                    onSignOut = { sessionViewModel.signOut() },
                )
            }

            // The authenticated shell hosts the bottom-nav destinations.
            composable(Routes.HOME) {
                AppShell(
                    currentRoute = Routes.HOME,
                    onNavigate = { route ->
                        navController.navigate(route) {
                            popUpTo(Routes.HOME) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    sessionViewModel = sessionViewModel,
                    themePreference = themePreference,
                    darkTheme = darkTheme,
                ) {
                    HomeScreen(
                        sessionViewModel = sessionViewModel,
                        onOpenTransactions = { navController.navigate(Routes.TRANSACTIONS) },
                        onOpenBills = { navController.navigate(Routes.BILLS) },
                    )
                }
            }

            composable(Routes.TRANSACTIONS) {
                AppShell(
                    currentRoute = Routes.TRANSACTIONS,
                    onNavigate = { route ->
                        navController.navigate(route) {
                            popUpTo(Routes.HOME) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    sessionViewModel = sessionViewModel,
                    themePreference = themePreference,
                    darkTheme = darkTheme,
                ) {
                    TransactionsScreen(sessionViewModel = sessionViewModel)
                }
            }

            composable(Routes.SETTINGS) {
                AppShell(
                    currentRoute = Routes.SETTINGS,
                    onNavigate = { route ->
                        navController.navigate(route) {
                            popUpTo(Routes.HOME) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    sessionViewModel = sessionViewModel,
                    themePreference = themePreference,
                    darkTheme = darkTheme,
                ) {
                    SettingsScreen(
                        sessionViewModel = sessionViewModel,
                        themePreference = themePreference,
                        darkTheme = darkTheme,
                        onOpenAccounts = { navController.navigate(Routes.SETTINGS_ACCOUNTS) },
                        onOpenCategories = { navController.navigate(Routes.SETTINGS_CATEGORIES) },
                        onOpenOrganizations = { navController.navigate(Routes.SETTINGS_ORGS) },
                        onOpenMembers = { navController.navigate(Routes.SETTINGS_MEMBERS) },
                        onOpenSecurity = { navController.navigate(Routes.SETTINGS_SECURITY) },
                        onOpenPassword = { navController.navigate(Routes.SETTINGS_PASSWORD) },
                        onOpenIntegrations = { navController.navigate(Routes.SETTINGS_INTEGRATIONS) },
                        onOpenCredits = { navController.navigate(Routes.SETTINGS_CREDITS) },
                        onOpenAppearance = { navController.navigate(Routes.SETTINGS_APPEARANCE) },
                    )
                }
            }

            composable(Routes.KEUANGAN) {
                AppShell(
                    currentRoute = Routes.KEUANGAN,
                    onNavigate = { route ->
                        navController.navigate(route) {
                            popUpTo(Routes.HOME) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    sessionViewModel = sessionViewModel,
                    themePreference = themePreference,
                    darkTheme = darkTheme,
                ) {
                    KeuanganScreen(
                        sessionViewModel = sessionViewModel,
                        onOpenBills = { navController.navigate(Routes.BILLS) },
                    )
                }
            }

            // Chat is a full page, not a tab: it carries its own header and back
            // arrow, matching the web where `/chat` sits outside the shell.
            composable(Routes.CHAT) {
                SettingsSubScreenHost(sessionViewModel) { orgId, _, _ ->
                    ChatScreen(orgId = orgId, onBack = { navController.popBackStack() })
                }
            }

            composable(Routes.BILLS) {
                SettingsSubScreenHost(sessionViewModel) { orgId, role, currency ->
                    BillsScreen(
                        orgId = orgId,
                        role = role,
                        currency = currency,
                        onBack = { navController.popBackStack() },
                    )
                }
            }

            // ---- settings sub-screens ----
            //
            // These sit outside the shell: they carry their own back arrow and
            // hide the bottom nav, matching the web where each is its own page.
            composable(Routes.SETTINGS_ACCOUNTS) {
                SettingsSubScreenHost(sessionViewModel) { orgId, role, currency ->
                    AccountsScreen(
                        orgId = orgId,
                        role = role,
                        currency = currency,
                        onBack = { navController.popBackStack() },
                    )
                }
            }

            composable(Routes.SETTINGS_CATEGORIES) {
                SettingsSubScreenHost(sessionViewModel) { orgId, role, _ ->
                    CategoriesScreen(
                        orgId = orgId,
                        role = role,
                        onBack = { navController.popBackStack() },
                    )
                }
            }

            composable(Routes.SETTINGS_APPEARANCE) {
                SettingsSubScreenHost(sessionViewModel) { _, _, _ ->
                    AppearanceScreen(
                        themePreference = themePreference,
                        onBack = { navController.popBackStack() },
                    )
                }
            }

            composable(Routes.SETTINGS_ORGS) {
                val session = sessionViewModel.session
                if (session != null) {
                    SettingsSubScreenHost(sessionViewModel) { _, _, _ ->
                        OrganizationsScreen(
                            memberships = session.memberships,
                            activeOrgId = session.activeOrgId,
                            onBack = { navController.popBackStack() },
                            onSetActive = { sessionViewModel.switchOrganization(it) },
                            onDeleteOrg = { orgId ->
                                sessionViewModel.deleteOrganization(orgId) {
                                    navController.popBackStack()
                                }
                            },
                            onLeaveOrg = { orgId ->
                                sessionViewModel.leaveOrganization(orgId) {
                                    navController.popBackStack()
                                }
                            },
                        )
                    }
                }
            }

            composable(Routes.SETTINGS_MEMBERS) {
                val session = sessionViewModel.session
                if (session != null) {
                    SettingsSubScreenHost(sessionViewModel) { orgId, role, _ ->
                        MembersScreen(
                            orgId = orgId,
                            role = role,
                            userId = session.userId,
                            inviteCode = session.activeMembership?.organization?.inviteCode,
                            onBack = { navController.popBackStack() },
                            onLeaveOrg = {
                                sessionViewModel.leaveOrganization(orgId) {
                                    navController.popBackStack()
                                }
                            },
                        )
                    }
                }
            }

            composable(Routes.SETTINGS_INTEGRATIONS) {
                val session = sessionViewModel.session
                if (session != null) {
                    SettingsSubScreenHost(sessionViewModel) { _, _, _ ->
                        IntegrationsScreen(
                            isSuperAdmin = session.isSuperAdmin,
                            webhookUrl = BuildConfig.SUPABASE_URL +
                                "/functions/v1/whatsapp-webhook",
                            onBack = { navController.popBackStack() },
                        )
                    }
                }
            }

            composable(Routes.SETTINGS_CREDITS) {
                SettingsSubScreenHost(sessionViewModel) { _, _, _ ->
                    CreditsScreen(onBack = { navController.popBackStack() })
                }
            }

            composable(Routes.SETTINGS_SECURITY) {
                val session = sessionViewModel.session
                if (session != null) {
                    SettingsSubScreenHost(sessionViewModel) { _, _, _ ->
                        SecurityScreen(
                            hasPasscode = session.hasPasscode,
                            onBack = { navController.popBackStack() },
                            onChanged = { sessionViewModel.refresh() },
                        )
                    }
                }
            }

            composable(Routes.SETTINGS_PASSWORD) {
                SettingsSubScreenHost(sessionViewModel) { _, _, _ ->
                    PasswordScreen(
                        onBack = { navController.popBackStack() },
                    )
                }
            }
        }
    }
}
