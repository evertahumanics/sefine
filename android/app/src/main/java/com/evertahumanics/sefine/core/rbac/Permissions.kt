package com.evertahumanics.sefine.core.rbac

/**
 * Port of the web app's `lib/rbac/permissions.ts`.
 *
 * This is the *UI* half of the permission model — it decides which controls are
 * shown or enabled. The real boundary is Postgres RLS plus the org RPCs, which
 * re-check the role server-side. Hiding a control here is a courtesy, not a
 * guarantee; never treat it as the security check.
 */
enum class Role(val wire: String) {
    Owner("owner"),
    Admin("admin"),
    Member("member"),
    Viewer("viewer"),
    ;

    companion object {
        /** Returns null for a role string the app does not know. */
        fun from(wire: String?): Role? =
            entries.firstOrNull { it.wire.equals(wire, ignoreCase = true) }
    }
}

/** The web's `ROLE_LABELS` — the human-facing name, in Indonesian. */
val Role.label: String
    get() = when (this) {
        Role.Owner -> "Owner"
        Role.Admin -> "Admin"
        Role.Member -> "Anggota"
        Role.Viewer -> "Pengamat"
    }

fun roleLabel(wire: String?): String = Role.from(wire)?.label ?: (wire ?: "-")

enum class Action {
    TransactionCreate,
    TransactionUpdateOwn,
    TransactionUpdateOthers,
    TransactionDelete,
    AccountManage,
    CategoryManage,
    BudgetManage,
    BillPay,
    LoanManage,
    MemberInvite,
    MemberManage,
    RoleManage,
    IntegrationManage,
    SettingsManage,
    ;

    companion object {
        val all: List<Action> = entries.toList()
    }
}

private val adminActions: Set<Action> =
    Action.all.filterNot { it == Action.RoleManage || it == Action.SettingsManage }.toSet()

/**
 * The default matrix. `owner` may do anything; `admin` may do anything except
 * managing roles and org-level settings; `member` may record their own activity
 * and manage budgets; `viewer` is read-only.
 */
val permissions: Map<Role, Set<Action>> = mapOf(
    Role.Owner to Action.all.toSet(),
    Role.Admin to adminActions,
    Role.Member to setOf(
        Action.TransactionCreate,
        Action.TransactionUpdateOwn,
        Action.BudgetManage,
        Action.BillPay,
    ),
    Role.Viewer to emptySet(),
)

fun can(role: String?, action: Action): Boolean {
    val resolved = Role.from(role) ?: return false
    return permissions[resolved]?.contains(action) == true
}

/** True when at least one membership in the list grants [action]. */
fun canAny(roles: List<String?>, action: Action): Boolean = roles.any { can(it, action) }
