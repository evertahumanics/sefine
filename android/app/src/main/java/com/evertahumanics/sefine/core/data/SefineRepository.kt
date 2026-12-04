package com.evertahumanics.sefine.core.data

import com.evertahumanics.sefine.core.format.Money
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.functions.functions
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.query.filter.FilterOperator
import io.github.jan.supabase.postgrest.result.PostgrestResult
import io.ktor.client.request.header
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import java.math.BigDecimal
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.datetime.Clock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** Page size for the paged transaction list (matches the web's 200). */
const val TRANSACTIONS_PAGE_SIZE = 200

/**
 * All Supabase access goes through here. Query shapes mirror the web app's
 * server components and server actions so the two clients see identical data.
 */
class SefineRepository(private val db: SupabaseClient = Supabase.client) {

    private val auth get() = db.auth

    // ===================== session =====================

    /** Mirrors `getSessionContext()` in the web app's lib/session.ts. */
    suspend fun loadSession(): SessionContext {
        // `Auth` reads the persisted session from storage in a background coroutine
        // when the client is created. Without this wait, `currentUserOrNull()` is
        // null for the first few frames of every cold start, so a signed-in user
        // gets bounced to the login screen and has to sign in again.
        auth.awaitInitialization()

        val user = auth.currentUserOrNull()
        if (user == null) {
            return SessionContext.Unauthenticated
        }

        val profile = db.from("profiles")
            .select { filter { eq("id", user.id) } }
            .decodeSingleOrNull<Profile>()

        // The embedded `organization:organizations(...)` is what supplies each
        // membership's org name/currency. Selecting `*` (the default) returns the
        // bare join column `organization_id` only, so `MembershipRow.organization`
        // stays null and every screen falls back to the placeholder "Sefine".
        // Mirrors the web's `getSessionContext()` select list exactly.
        val memberships = db.from("organization_members")
            .select(
                Columns.raw(
                    "id, organization_id, role, " +
                        "organization:organizations(id, name, slug, base_currency, invite_code)",
                ),
            ) {
                filter { eq("user_id", user.id) }
            }
            .decodeList<MembershipRow>()

        val activeOrgId = profile?.activeOrganizationId
            ?: memberships.firstOrNull()?.organizationId

        return SessionContext.Authenticated(
            userId = user.id,
            email = user.email,
            profile = profile,
            memberships = memberships,
            activeOrgId = activeOrgId,
        )
    }

    suspend fun signIn(email: String, password: String) {
        auth.signInWith(io.github.jan.supabase.auth.providers.builtin.Email) {
            this.email = email
            this.password = password
        }
    }

    suspend fun signUp(email: String, password: String) {
        auth.signUpWith(io.github.jan.supabase.auth.providers.builtin.Email) {
            this.email = email
            this.password = password
        }
    }

    suspend fun signOut() = auth.signOut()

    /**
     * Whether a session exists right now. Sign-up returns no session when the
     * project requires email confirmation, and the UI has to tell the user that
     * instead of dropping them into an app they cannot load data in.
     */
    fun hasSession(): Boolean = auth.currentSessionOrNull() != null

    suspend fun loadOrganization(id: String): Organization? =
        db.from("organizations").select { filter { eq("id", id) } }
            .decodeSingleOrNull<Organization>()

    suspend fun setActiveOrganization(orgId: String) = rpcVoid(
        "set_active_organization",
        buildJsonObject { put("p_org", orgId) },
    )

    /** Creates the org and makes the caller its owner; the RPC also sets it active. */
    suspend fun createOrganization(name: String, currency: String = "IDR"): Organization =
        Supabase.json.decodeFromString(
            db.postgrest.rpc(
                "create_organization",
                buildJsonObject {
                    put("p_name", name)
                    put("p_currency", currency)
                },
            ).data,
        )

    suspend fun joinOrganization(inviteCode: String): Organization =
        Supabase.json.decodeFromString(
            db.postgrest.rpc(
                "join_organization",
                buildJsonObject { put("p_invite_code", inviteCode) },
            ).data,
        )

    // ===================== dashboard =====================

    /**
     * The dashboard needs eight independent reads; they run concurrently because
     * none depends on another.
     */
    suspend fun loadDashboard(orgId: String, currency: String): DashboardData = coroutineScope {
        val now = Clock.System.todayIn(TimeZone.currentSystemDefault())
        val monthStart = LocalDate(now.year, now.month, 1)
        val analysisStart = startOfMonthMonthsAgo(now, 2)

        val accountsDeferred = async {
            db.from("account_balances")
                .select {
                    filter {
                        eq("organization_id", orgId)
                        eq("is_archived", false)
                    }
                }
                .decodeList<AccountBalance>()
        }

        val monthTxDeferred = async {
            db.from("transactions")
                .select(Columns.raw("type,amount,category:categories(id,name)")) {
                    filter {
                        eq("organization_id", orgId)
                        exact("deleted_at", null)
                        gte("transaction_date", monthStart)
                    }
                }
                .decodeList<MonthTransaction>()
        }

        // Listing excludes transfer_credit: a transfer is stored as two legs and
        // only the debit side represents the movement.
        val recentDeferred = async {
            db.from("transactions")
                .select(
                    Columns.raw(
                        "id,type,amount,description,transaction_date,created_at,organization_id," +
                            "account:accounts(id,name)," +
                            "category:categories(id,name,type)",
                    ),
                ) {
                    filter {
                        eq("organization_id", orgId)
                        exact("deleted_at", null)
                        isIn("type", listOf("income", "expense", "transfer_debit"))
                    }
                    order("transaction_date", Order.DESCENDING)
                    order("created_at", Order.DESCENDING)
                    limit(5)
                }
                .decodeList<Transaction>()
        }

        val billsDeferred = async {
            db.from("bills")
                .select {
                    filter {
                        eq("organization_id", orgId)
                        eq("is_paid", false)
                    }
                    order("next_due_date", Order.ASCENDING)
                    limit(2)
                }
                .decodeList<Bill>()
        }

        // --- inputs for the 6-month analysis ---
        val pastTxDeferred = async {
            db.from("transactions")
                .select {
                    filter {
                        eq("organization_id", orgId)
                        exact("deleted_at", null)
                        gte("transaction_date", analysisStart)
                    }
                }
                .decodeList<AnalysisTxRow>()
        }
        val allBillsDeferred = async {
            db.from("bills")
                .select { filter { eq("organization_id", orgId) } }
                .decodeList<AnalysisBillRow>()
        }
        val incomesDeferred = async {
            db.from("recurring_incomes")
                .select {
                    filter {
                        eq("organization_id", orgId)
                        eq("is_active", true)
                    }
                }
                .decodeList<AnalysisIncomeRow>()
        }
        val installmentsDeferred = async {
            db.from("installments")
                .select { filter { eq("organization_id", orgId) } }
                .decodeList<AnalysisInstallmentRow>()
        }

        val accounts = accountsDeferred.await()
        val monthTx = monthTxDeferred.await()

        val income = monthTx.filter { it.type == "income" }
            .fold(BigDecimal.ZERO) { acc, t -> acc + t.amount }
        val expense = monthTx.filter { it.type == "expense" }
            .fold(BigDecimal.ZERO) { acc, t -> acc + t.amount }

        val spending = linkedMapOf<String, BigDecimal>()
        for (t in monthTx) {
            if (t.type != "expense") continue
            val key = t.category?.name ?: "Lainnya"
            spending[key] = (spending[key] ?: BigDecimal.ZERO) + t.amount
        }
        val topSpending = spending.entries
            .sortedByDescending { it.value }
            .take(5)
            .map { it.key to it.value }

        DashboardData(
            currency = currency,
            accounts = accounts,
            totalBalance = accounts.fold(BigDecimal.ZERO) { acc, a -> acc + a.currentBalance },
            monthIncome = income,
            monthExpense = expense,
            topSpending = topSpending,
            recentTransactions = recentDeferred.await(),
            upcomingBills = billsDeferred.await(),
            analysisInputs = AnalysisInputs(
                transactions = pastTxDeferred.await(),
                bills = allBillsDeferred.await(),
                incomes = incomesDeferred.await(),
                installments = installmentsDeferred.await(),
            ),
        )
    }

    // ===================== transactions =====================

    /**
     * Full list for the Transaksi screen. `type` filters are applied in Kotlin
     * (the web does the same) so switching tabs needs no extra round trip.
     */
    suspend fun loadTransactions(orgId: String): List<Transaction> =
        loadTransactionsPage(orgId, 0, TRANSACTIONS_PAGE_SIZE)

    /** Newest-first paging; mirrors the web's `.range(offset, offset+size-1)`. */
    suspend fun loadTransactionsPage(
        orgId: String,
        offset: Int,
        limit: Int,
    ): List<Transaction> =
        db.from("transactions")
            .select(
                Columns.raw(
                    "id,type,amount,description,transaction_date,created_at,organization_id," +
                        "account:accounts(id,name)," +
                        "category:categories(id,name,type)",
                ),
            ) {
                filter {
                    eq("organization_id", orgId)
                    exact("deleted_at", null)
                    isIn("type", listOf("income", "expense", "transfer_debit"))
                }
                order("transaction_date", Order.DESCENDING)
                order("created_at", Order.DESCENDING)
                range(offset.toLong(), (offset + limit - 1).toLong())
            }
            .decodeList()

    suspend fun loadCategories(orgId: String): List<Category> =
        db.from("categories")
            .select { filter { eq("organization_id", orgId) } }
            .decodeList()

    suspend fun loadAccounts(orgId: String): List<AccountBalance> =
        db.from("account_balances")
            .select {
                filter {
                    eq("organization_id", orgId)
                    eq("is_archived", false)
                }
            }
            .decodeList()

    suspend fun createTransaction(
        type: String,
        amount: BigDecimal,
        accountId: String,
        toAccountId: String? = null,
        categoryId: String? = null,
        description: String? = null,
        date: LocalDate? = null,
        source: String = "manual",
    ) = rpcVoid(
        "create_transaction",
        buildJsonObject {
            put("p_type", type)
            put("p_amount", amount.toPlainString())
            put("p_account_id", accountId)
            put("p_to_account_id", toAccountId)
            put("p_category_id", categoryId)
            put("p_description", description)
            put("p_date", date?.toString())
            put("p_source", source)
        },
    )

    suspend fun updateTransaction(
        id: String,
        amount: BigDecimal? = null,
        categoryId: String? = null,
        description: String? = null,
        date: LocalDate? = null,
    ) = rpcVoid(
        "update_transaction",
        buildJsonObject {
            put("p_id", id)
            put("p_amount", amount?.toPlainString())
            put("p_category_id", categoryId)
            put("p_description", description)
            put("p_date", date?.toString())
        },
    )

    suspend fun deleteTransaction(id: String) =
        rpcVoid("delete_transaction", buildJsonObject { put("p_id", id) })

    suspend fun ensureDefaultCategories(orgId: String) =
        rpcVoid("ensure_default_categories", buildJsonObject { put("p_org", orgId) })

    // ===================== accounts =====================

    /**
     * Writes go to the `accounts` table, but reads use the `account_balances`
     * VIEW (opening_balance + movement). Inserting into the view is not possible.
     * The table's `balance` column is what the view exposes as `opening_balance`.
     */
    suspend fun createAccount(
        orgId: String,
        name: String,
        type: String,
        openingBalance: BigDecimal,
        currency: String = "IDR",
        institution: String? = null,
    ) = db.from("accounts").insert(
        buildJsonObject {
            put("organization_id", orgId)
            put("name", name)
            put("type", type)
            put("balance", openingBalance.toPlainString())
            put("currency", currency.uppercase())
            put("institution", institution)
        },
    )

    /** Soft delete — archived accounts are filtered out of the list, rows stay. */
    suspend fun archiveAccount(id: String) = db.from("accounts").update(
        buildJsonObject { put("is_archived", true) },
    ) { filter { eq("id", id) } }

    suspend fun reconcileAccount(accountId: String, actual: BigDecimal): ReconcileResult =
        Supabase.json.decodeFromString(
            db.postgrest.rpc(
                "reconcile_account",
                buildJsonObject {
                    put("p_account", accountId)
                    put("p_actual", actual.toPlainString())
                },
            ).data,
        )

    // ===================== categories =====================

    /** Full row shape — the transaction pickers only need id/name/type. */
    suspend fun loadCategoriesFull(orgId: String): List<Category> =
        db.from("categories")
            .select(
                Columns.raw("id,name,type,is_system,default_account_id"),
            ) {
                filter { eq("organization_id", orgId) }
                order("type", Order.ASCENDING)
                order("sort_order", Order.ASCENDING)
                order("name", Order.ASCENDING)
            }
            .decodeList()

    suspend fun createCategory(orgId: String, name: String, type: String) =
        db.from("categories").insert(
            buildJsonObject {
                put("organization_id", orgId)
                put("name", name)
                put("type", type)
            },
        )

    /** `categories` has no `deleted_at` — this is permanent. */
    suspend fun deleteCategory(id: String) =
        deleteRow("categories", id, "Kategori")

    suspend fun setCategoryDefaultAccount(categoryId: String, accountId: String?) =
        db.from("categories").update(
            buildJsonObject { put("default_account_id", accountId) },
        ) { filter { eq("id", categoryId) } }

    /** The `accounts` TABLE, not the view — the picker wants unarchived names. */
    suspend fun loadAccountRefs(orgId: String): List<AccountRef> =
        db.from("accounts")
            .select(Columns.raw("id,name")) {
                filter {
                    eq("organization_id", orgId)
                    eq("is_archived", false)
                }
                order("name", Order.ASCENDING)
            }
            .decodeList()

    // ===================== members & organisations =====================

    suspend fun loadMembers(orgId: String): List<OrgMember> =
        Supabase.json.decodeFromString(
            db.postgrest.rpc(
                "list_org_members",
                buildJsonObject { put("p_org", orgId) },
            ).data,
        )

    suspend fun regenerateInviteCode(orgId: String): String =
        db.postgrest.rpc(
            "regenerate_invite_code",
            buildJsonObject { put("p_org", orgId) },
        ).data.trim('"')

    suspend fun addMemberByEmail(orgId: String, email: String, role: String = "member") =
        rpcVoid(
            "add_member_by_email",
            buildJsonObject {
                put("p_org", orgId)
                put("p_email", email)
                put("p_role", role)
            },
        )

    suspend fun updateMemberRole(memberId: String, role: String) = rpcVoid(
        "update_member_role",
        buildJsonObject {
            put("p_member", memberId)
            put("p_role", role)
        },
    )

    suspend fun removeMember(memberId: String) =
        rpcVoid("remove_member", buildJsonObject { put("p_member", memberId) })

    suspend fun leaveOrganization(orgId: String) =
        rpcVoid("leave_organization", buildJsonObject { put("p_org", orgId) })

    suspend fun deleteOrganization(orgId: String) =
        rpcVoid("delete_organization", buildJsonObject { put("p_org", orgId) })

    // ===================== passcode =====================
    //
    // Hashing happens in Postgres (bcrypt, cost 8) — the app sends the plain
    // 6-digit PIN and never stores or hashes it itself. `set_passcode` treats
    // null/empty as "clear".

    suspend fun setPasscode(passcode: String?) = rpcVoid(
        "set_passcode",
        buildJsonObject { put("p_passcode", passcode) },
    )

    /** Returns the RPC's bare boolean. */
    suspend fun verifyPasscode(passcode: String): Boolean =
        db.postgrest.rpc(
            "verify_passcode",
            buildJsonObject { put("p_passcode", passcode) },
        ).data.trim().toBooleanStrictOrNull() ?: false

    suspend fun requestPasscodeReset() = rpcVoid("request_passcode_reset", buildJsonObject {})

    // ===================== account password =====================

    /**
     * Swaps the password via the active session — no current password needed.
     * The logged-out recovery flow (web `/reset-password`) covers the "can't
     * sign in" case instead.
     */
    suspend fun changePassword(newPassword: String) {
        auth.updateUser {
            this.password = newPassword
        }
    }

    // ===================== integrations =====================

    suspend fun loadWhatsappLink(): WhatsappLink? =
        db.from("whatsapp_links").select { limit(1) }.decodeSingleOrNull()

    /** Asks the DB for a code and returns it; the caller sends it via `wa-send-otp`. */
    suspend fun requestWaVerification(phone: String): String =
        db.postgrest.rpc(
            "request_wa_verification",
            buildJsonObject { put("p_phone", phone) },
        ).data.trim('"')

    suspend fun verifyWa(phone: String, code: String): Boolean =
        db.postgrest.rpc(
            "verify_wa",
            buildJsonObject {
                put("p_phone", phone)
                put("p_code", code)
            },
        ).data.trim().toBooleanStrictOrNull() ?: false

    suspend fun loadPlatformAiConfig(): PlatformAiConfig? =
        Supabase.json.decodeFromString(
            db.postgrest.rpc("get_platform_ai_config_safe", buildJsonObject {}).data,
        )

    suspend fun loadPlatformModels(): List<PlatformModel> =
        db.from("platform_models")
            .select(Columns.raw("id,provider,model_id,label,is_active")) {
                filter { eq("is_active", true) }
            }
            .decodeList()

    /**
     * Every parameter is optional and omitting one preserves the stored value —
     * notably `p_api_key`, so the UI can save other fields without re-sending the
     * secret (it is never read back).
     */
    suspend fun setPlatformAiConfig(
        provider: String?,
        apiKey: String?,
        baseUrl: String?,
        model: String?,
    ) = rpcVoid(
        "set_platform_ai_config",
        buildJsonObject {
            put("p_provider", provider)
            put("p_api_key", apiKey)
            put("p_base_url", baseUrl)
            put("p_model", model)
        },
    )

    suspend fun loadPlatformWaConfig(): PlatformWaConfig? =
        Supabase.json.decodeFromString(
            db.postgrest.rpc("get_platform_wa_config_safe", buildJsonObject {}).data,
        )

    suspend fun setPlatformWaConfig(provider: String, token: String, config: JsonObject) =
        rpcVoid(
            "set_platform_wa_config",
            buildJsonObject {
                put("p_provider", provider)
                put("p_token", token)
                put("p_config", config)
            },
        )

    suspend fun upsertPlatformModel(provider: String, modelId: String, label: String?) =
        rpcVoid(
            "upsert_platform_model",
            buildJsonObject {
                put("p_provider", provider)
                put("p_model_id", modelId)
                put("p_label", label)
            },
        )

    // The SQL signature is `delete_platform_model(p_model uuid)` — not `p_id`.
    suspend fun deletePlatformModel(id: String) =
        rpcVoid("delete_platform_model", buildJsonObject { put("p_model", id) })

    suspend fun loadAiUsage(): List<AiUsageRow> =
        Supabase.json.decodeFromString(
            db.postgrest.rpc("ai_usage_summary", buildJsonObject {}).data,
        )

    // ===================== keuangan (bills / loans / installments) =====================
    //
    // These six tables have NO `deleted_at`, so reads need no soft-delete filter.
    // Writes are split deliberately and must not be "simplified" into table
    // writes: paying/receiving/contributing has to run through the RPC because
    // the RPC is what inserts the matching `transactions` row and steps
    // `next_due_date`. A direct insert would silently skip the ledger.

    suspend fun loadBills(orgId: String): List<Bill> =
        db.from("bills")
            .select(Columns.raw("id,name,amount,currency,frequency,next_due_date,end_date,start_date,account_id,category_id,is_paid,account:accounts(name)")) {
                filter { eq("organization_id", orgId) }
                order("next_due_date", Order.ASCENDING)
            }
            .decodeList()

    /** `create_bill` requires `p_account_id`; the DB raises otherwise. */
    suspend fun createBill(
        name: String,
        amount: BigDecimal,
        accountId: String,
        categoryId: String?,
        frequency: String,
        startDate: LocalDate?,
        endDate: LocalDate?,
    ) = rpcVoid(
        "create_bill",
        buildJsonObject {
            put("p_name", name)
            put("p_amount", amount.toPlainString())
            put("p_account_id", accountId)
            put("p_category_id", categoryId)
            put("p_frequency", frequency)
            put("p_start_date", startDate?.let { Money.toYmd(it) })
            put("p_end_date", endDate?.let { Money.toYmd(it) })
        },
    )

    suspend fun payBill(id: String) =
        rpcVoid("pay_bill", buildJsonObject { put("p_bill", id) })

    /** `update_bill` edits the source row — the whole projected series follows. */
    suspend fun updateBill(
        id: String,
        name: String,
        amount: BigDecimal,
        accountId: String?,
        categoryId: String?,
        frequency: String,
        nextDueDate: LocalDate?,
        endDate: LocalDate?,
    ) = rpcVoid(
        "update_bill",
        buildJsonObject {
            put("p_bill", id)
            put("p_name", name)
            put("p_amount", amount.toPlainString())
            put("p_account_id", accountId)
            put("p_category_id", categoryId)
            put("p_frequency", frequency)
            put("p_next_due_date", nextDueDate?.let { Money.toYmd(it) })
            put("p_end_date", endDate?.let { Money.toYmd(it) })
        },
    )

    /** `bills` has no soft delete; this is permanent (recorded transactions stay). */
    suspend fun deleteBill(id: String) =
        deleteRow("bills", id, "Tagihan")

    suspend fun loadInstallments(orgId: String): List<Installment> =
        db.from("installments")
            .select(Columns.raw("id,name,counterparty,principal,installment_amount,currency,interest_rate,paid_count,term_months,next_due_date,status")) {
                filter { eq("organization_id", orgId) }
                order("next_due_date", Order.ASCENDING)
            }
            .decodeList()

    suspend fun createInstallment(
        orgId: String,
        name: String,
        counterparty: String?,
        principal: BigDecimal,
        termMonths: Int,
        installmentAmount: BigDecimal,
        accountId: String?,
    ) = db.from("installments").insert(
        buildJsonObject {
            put("organization_id", orgId)
            put("name", name)
            put("counterparty", counterparty)
            put("principal", principal.toPlainString())
            put("term_months", termMonths)
            put("installment_amount", installmentAmount.toPlainString())
            put("account_id", accountId)
        },
    )

    suspend fun payInstallment(id: String) =
        rpcVoid("pay_installment", buildJsonObject { put("p_installment", id) })

    suspend fun deleteInstallment(id: String) =
        deleteRow("installments", id, "Cicilan")

    suspend fun loadLoans(orgId: String): List<Loan> =
        db.from("loans")
            .select(Columns.raw("id,direction,counterparty,principal,currency,interest_rate,term_months,start_date,status,account_id")) {
                filter { eq("organization_id", orgId) }
                order("created_at", Order.DESCENDING)
            }
            .decodeList()

    suspend fun createLoan(
        orgId: String,
        direction: String,
        counterparty: String?,
        principal: BigDecimal,
        interestRate: BigDecimal?,
        termMonths: Int?,
        accountId: String?,
    ) = db.from("loans").insert(
        buildJsonObject {
            put("organization_id", orgId)
            put("direction", direction)
            put("counterparty", counterparty)
            put("principal", principal.toPlainString())
            put("interest_rate", interestRate?.toPlainString())
            put("term_months", termMonths)
            put("account_id", accountId)
        },
    )

    suspend fun setLoanStatus(id: String, status: String) =
        db.from("loans").update(buildJsonObject { put("status", status) }) {
            filter { eq("id", id) }
        }

    suspend fun deleteLoan(id: String) =
        deleteRow("loans", id, "Pinjaman")

    // ===================== keuangan (budgets / goals / recurring income) =====================

    /** Only active budgets are listed, matching the web's `is_active = true` filter. */
    suspend fun loadBudgets(orgId: String): List<Budget> =
        db.from("budgets")
            .select(Columns.raw("id,name,amount,category_id,period,is_active,category:categories(name)")) {
                filter {
                    eq("organization_id", orgId)
                    eq("is_active", true)
                }
            }
            .decodeList()

    suspend fun createBudget(
        orgId: String,
        name: String?,
        categoryId: String?,
        period: String,
        amount: BigDecimal,
    ) = db.from("budgets").insert(
        buildJsonObject {
            put("organization_id", orgId)
            put("name", name)
            put("category_id", categoryId)
            put("period", period)
            put("amount", amount.toPlainString())
        },
    )

    suspend fun deleteBudget(id: String) =
        deleteRow("budgets", id, "Anggaran")

    /** Completed goals sort last; undated ones after those, per the web's ordering. */
    suspend fun loadSavingsGoals(orgId: String): List<SavingsGoal> =
        db.from("savings_goals")
            .select(Columns.raw("id,name,target_amount,current_amount,currency,target_date,is_completed")) {
                filter { eq("organization_id", orgId) }
                order("is_completed", Order.ASCENDING)
                order("target_date", Order.ASCENDING, nullsFirst = false)
            }
            .decodeList()

    suspend fun createSavingsGoal(
        orgId: String,
        name: String,
        targetAmount: BigDecimal,
        targetDate: LocalDate?,
    ) = db.from("savings_goals").insert(
        buildJsonObject {
            put("organization_id", orgId)
            put("name", name)
            put("target_amount", targetAmount.toPlainString())
            put("target_date", targetDate?.let { Money.toYmd(it) })
        },
    )

    /** Flips `is_completed` server-side once the total reaches the target. */
    suspend fun contributeToGoal(id: String, amount: BigDecimal) =
        rpcVoid(
            "contribute_to_goal",
            buildJsonObject {
                put("p_goal", id)
                put("p_amount", amount.toPlainString())
            },
        )

    suspend fun deleteSavingsGoal(id: String) =
        deleteRow("savings_goals", id, "Target")

    suspend fun loadRecurringIncomes(orgId: String): List<RecurringIncome> =
        db.from("recurring_incomes")
            .select(Columns.raw("id,name,amount,currency,frequency,next_due_date,end_date,start_date,is_active,is_amount_variable,account_id,category_id,account:accounts(id,name),category:categories(id,name)")) {
                filter { eq("organization_id", orgId) }
                order("next_due_date", Order.ASCENDING)
            }
            .decodeList()

    suspend fun createRecurringIncome(
        name: String,
        amount: BigDecimal,
        accountId: String,
        categoryId: String?,
        frequency: String,
        startDate: LocalDate?,
        endDate: LocalDate?,
        isAmountVariable: Boolean,
    ) = rpcVoid(
        "create_recurring_income",
        buildJsonObject {
            put("p_name", name)
            put("p_amount", amount.toPlainString())
            put("p_account_id", accountId)
            put("p_category_id", categoryId)
            put("p_frequency", frequency)
            put("p_start_date", startDate?.let { Money.toYmd(it) })
            put("p_end_date", endDate?.let { Money.toYmd(it) })
            put("p_is_amount_variable", isAmountVariable)
        },
    )

    /** `p_amount` overrides the stored amount for variable-income receipts. */
    suspend fun receiveRecurringIncome(id: String, amount: BigDecimal? = null) =
        rpcVoid(
            "receive_recurring_income",
            buildJsonObject {
                put("p_id", id)
                put("p_amount", amount?.toPlainString())
            },
        )

    suspend fun skipRecurringIncome(id: String) =
        rpcVoid("skip_recurring_income", buildJsonObject { put("p_id", id) })

    /** Unlike the other five, this one must go through the RPC (web does too). */
    suspend fun deleteRecurringIncome(id: String) =
        rpcVoid("delete_recurring_income", buildJsonObject { put("p_id", id) })

    /**
     * Expense transactions for the current month, used to compute how much of
     * each budget is spent. Only `amount`/`category_id` are needed.
     */
    suspend fun loadMonthExpenses(orgId: String, monthStart: LocalDate): List<BudgetSpendRow> =
        db.from("transactions")
            .select(Columns.raw("amount,category_id")) {
                filter {
                    eq("organization_id", orgId)
                    eq("type", "expense")
                    exact("deleted_at", null)
                    gte("transaction_date", Money.toYmd(monthStart))
                }
            }
            .decodeList()

    // ===================== ai chat =====================

    /** One conversation row of `ai_conversations` (the web's history list). */
    suspend fun loadAiConversations(limit: Int = 20): List<AiConversation> =
        db.from("ai_conversations")
            .select(Columns.raw("id,title,updated_at")) {
                order("updated_at", Order.DESCENDING)
                limit(limit.toLong())
            }
            .decodeList()

    suspend fun loadAiMessages(conversationId: String): List<AiMessage> =
        db.from("ai_messages")
            .select(Columns.raw("id,role,content,created_at")) {
                filter {
                    eq("conversation_id", conversationId)
                    isIn("role", listOf("user", "assistant"))
                }
                order("created_at", Order.ASCENDING)
                limit(100)
            }
            .decodeList()

    /**
     * Sends one turn to the `ai-chat` Edge Function, which owns the provider key
     * and the tool loop. The body is serialised here rather than through Ktor's
     * content negotiation so the wire format does not depend on how the shared
     * client happens to be configured.
     *
     * The function returns a single JSON reply (it does not stream) and persists
     * both turns into `ai_messages` server-side.
     */
    suspend fun sendAiChat(message: String, conversationId: String?): AiChatReply {
        val response = db.functions.invoke("ai-chat") {
            header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            setBody(
                Supabase.json.encodeToString(
                    AiChatRequest(message = message, conversationId = conversationId),
                ),
            )
        }
        val body = response.bodyAsText()
        if (!response.status.isSuccess()) {
            // The function reports failures as `{ "error": "..." }`.
            val detail = runCatching {
                Supabase.json.parseToJsonElement(body)
                    .jsonObject["error"]
                    ?.jsonPrimitive
                    ?.content
            }.getOrNull()
            error(detail ?: "Gagal menghubungi asisten (${response.status.value}).")
        }
        return Supabase.json.decodeFromString(body)
    }

    // ===================== plumbing =====================

    /**
     * Postgres functions that return void still come back as an empty body, and
     * supabase-kt has no `decodeUnit`, so the result is simply discarded. The
     * call throwing on a SQL error is the signal we care about.
     */
    /**
     * Deletes one row by id, failing loudly when nothing matched.
     *
     * A PostgREST delete that matches no rows still returns 200, so a bad id or a
     * restrictive policy looks exactly like success. Asking for the deleted row
     * back turns that silent no-op into an error the UI can show.
     */
    private suspend fun deleteRow(table: String, id: String, label: String) {
        val result = db.from(table).delete {
            filter { eq("id", id) }
            select()
        }
        require(result.data.isNotBlank() && result.data.trim() != "[]") {
            "$label tidak terhapus (id=$id). Response: ${result.data.take(300)}"
        }
    }

    /**
     * Invokes an RPC for its side effect, ignoring the payload.
     *
     * Several of these return the affected row — `create_bill`,
     * `create_transaction` and `create_recurring_income` all `returns public.<table>`
     * — so a non-empty body is expected, not an error. Asserting it empty here
     * used to fail *after* the write had already committed, which surfaced as
     * "save failed" while the row was in fact created.
     */
    private suspend fun rpcVoid(name: String, params: JsonObject): PostgrestResult =
        db.postgrest.rpc(name, params)

    private fun startOfMonthMonthsAgo(today: LocalDate, months: Int): LocalDate {
        val total = today.year * 12 + (today.monthNumber - 1) - months
        return LocalDate(total / 12, total % 12 + 1, 1)
    }
}

/** Result of the session bootstrap. */
sealed interface SessionContext {
    data object Unauthenticated : SessionContext

    data class Authenticated(
        val userId: String,
        val email: String?,
        val profile: Profile?,
        val memberships: List<MembershipRow>,
        val activeOrgId: String?,
    ) : SessionContext {
        val activeMembership: MembershipRow?
            get() = memberships.firstOrNull { it.organizationId == activeOrgId }

        val currency: String
            get() = activeMembership?.organization?.baseCurrency ?: "IDR"

        val orgName: String
            get() = activeMembership?.organization?.name ?: "Sefine"

        val isSuperAdmin: Boolean get() = profile?.isSuperAdmin == true

        /** The caller's role in the organisation they are currently in. */
        val role: String? get() = activeMembership?.role

        val hasPasscode: Boolean get() = !profile?.passcodeHash.isNullOrBlank()

        /**
         * A passcode reset was requested recently and not yet consumed. A fresh
         * sign-in during the window authorises clearing the PIN — see the web's
         * `consumePasscodeReset`.
         */
        val passcodeResetPending: Boolean
            get() {
                val resetAt = profile?.passcodeResetAt ?: return false
                if (!hasPasscode) return false
                val elapsed = Clock.System.now() - resetAt
                return elapsed < PASSCODE_RESET_WINDOW
            }
    }
}

/** Recovery window for "forgot passcode" (request → fresh sign-in → clear). */
val PASSCODE_RESET_WINDOW: kotlin.time.Duration = 10.minutes

/** `organization_members` joined with its organization. */
@kotlinx.serialization.Serializable
data class MembershipRow(
    val id: String,
    @kotlinx.serialization.SerialName("organization_id") val organizationId: String,
    val role: String,
    val organization: Organization? = null,
)

data class AnalysisInputs(
    val transactions: List<AnalysisTxRow>,
    val bills: List<AnalysisBillRow>,
    val incomes: List<AnalysisIncomeRow>,
    val installments: List<AnalysisInstallmentRow>,
)

data class DashboardData(
    val currency: String,
    val accounts: List<AccountBalance>,
    val totalBalance: BigDecimal,
    val monthIncome: BigDecimal,
    val monthExpense: BigDecimal,
    val topSpending: List<Pair<String, BigDecimal>>,
    val recentTransactions: List<Transaction>,
    val upcomingBills: List<Bill>,
    val analysisInputs: AnalysisInputs,
)
