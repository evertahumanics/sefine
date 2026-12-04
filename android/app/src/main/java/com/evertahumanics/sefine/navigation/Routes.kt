package com.evertahumanics.sefine.navigation

/**
 * Destinations. Auth, the org gate, the dashboard and transactions are the core;
 * the settings sub-screens mirror the web's settings pages.
 */
object Routes {
    // auth
    const val LOGIN = "login"
    const val REGISTER = "register"
    const val FORGOT_PASSWORD = "forgot-password"
    const val WELCOME = "welcome"

    // shell
    const val HOME = "home"
    const val TRANSACTIONS = "transactions"
    const val KEUANGAN = "keuangan"
    const val SETTINGS = "settings"
    const val CHAT = "chat"
    const val BILLS = "bills"

    // settings sub-screens
    const val SETTINGS_ACCOUNTS = "settings/accounts"
    const val SETTINGS_CATEGORIES = "settings/categories"
    const val SETTINGS_ORGS = "settings/organizations"
    const val SETTINGS_MEMBERS = "settings/members"
    const val SETTINGS_SECURITY = "settings/security"
    const val SETTINGS_PASSWORD = "settings/password"
    const val SETTINGS_INTEGRATIONS = "settings/integrations"
    const val SETTINGS_CREDITS = "settings/credits"
    const val SETTINGS_APPEARANCE = "settings/appearance"

    /** The four bottom-nav tab routes, which the shell treats as tabs. */
    val tabs = listOf(HOME, TRANSACTIONS, KEUANGAN, SETTINGS)

    /**
     * True for any destination that requires a resolved session with an active
     * org. Used by the auth gate to decide whether it is already in the right
     * part of the graph — matching on an exact route would bounce a user sitting
     * on a settings sub-screen back to the dashboard on every recomposition.
     */
    fun isAuthenticated(route: String?): Boolean =
        route != null &&
            (route in tabs || route == CHAT || route == BILLS || route.startsWith("settings/"))
}
