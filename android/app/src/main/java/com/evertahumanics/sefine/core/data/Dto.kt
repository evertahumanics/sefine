package com.evertahumanics.sefine.core.data

import java.math.BigDecimal
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Row shapes mirroring the Postgres schema (see the numbered SQL files under
 * `supabase/migrations/`). Every field carries an explicit `@SerialName`
 * so the mapping does not depend on any camelCase↔snake_case conversion setting.
 *
 * `@Serializable(with = BigDecimalSerializer::class)` on money fields keeps
 * amounts exact — see that class for why Double is not acceptable here.
 */

// ---------------- identity & org ----------------

@Serializable
data class Profile(
    val id: String,
    val email: String? = null,
    @SerialName("full_name") val fullName: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("default_currency") val defaultCurrency: String = "IDR",
    @SerialName("active_organization_id") val activeOrganizationId: String? = null,
    @SerialName("is_super_admin") val isSuperAdmin: Boolean = false,
    @SerialName("passcode_hash") val passcodeHash: String? = null,
    @SerialName("passcode_reset_at") val passcodeResetAt: Instant? = null,
)

@Serializable
data class Organization(
    val id: String,
    val name: String,
    val slug: String,
    @SerialName("base_currency") val baseCurrency: String = "IDR",
    @SerialName("invite_code") val inviteCode: String? = null,
)

@Serializable
data class Membership(
    val id: String,
    @SerialName("organization_id") val organizationId: String,
    val role: String,
    val organization: Organization? = null,
)

/** Result of RPC `list_org_members`. */
@Serializable
data class OrgMember(
    val id: String,
    @SerialName("user_id") val userId: String,
    val role: String,
    val email: String? = null,
    @SerialName("full_name") val fullName: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("joined_at") val joinedAt: Instant? = null,
)

/** Row of the `accounts` table (for the category default-account picker). */
@Serializable
data class AccountRef(
    val id: String,
    val name: String,
)

/** Row of the `categories` table (full shape used by the settings screen). */
@Serializable
data class Category(
    val id: String,
    val name: String,
    val type: String,
    @SerialName("is_system") val isSystem: Boolean = false,
    @SerialName("default_account_id") val defaultAccountId: String? = null,
)

/** Result of RPC `reconcile_account`. */
@Serializable
data class ReconcileResult(
    @Serializable(with = BigDecimalSerializer::class)
    val recorded: BigDecimal,
    @Serializable(with = BigDecimalSerializer::class)
    val actual: BigDecimal,
    @Serializable(with = BigDecimalSerializer::class)
    val diff: BigDecimal,
    @SerialName("transaction_id") val transactionId: String? = null,
)

/** Row of `whatsapp_links` for the integrations screen. */
@Serializable
data class WhatsappLink(
    val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("phone_number") val phoneNumber: String? = null,
    @SerialName("is_verified") val isVerified: Boolean = false,
    @SerialName("verified_at") val verifiedAt: Instant? = null,
)

/** Safe AI config (secrets are never returned — only has-* flags). */
@Serializable
data class PlatformAiConfig(
    val provider: String? = null,
    val model: String? = null,
    @SerialName("base_url") val baseUrl: String? = null,
    @SerialName("has_api_key") val hasApiKey: Boolean = false,
)

/** A row of `platform_models`. */
@Serializable
data class PlatformModel(
    val id: String,
    val provider: String,
    @SerialName("model_id") val modelId: String,
    val label: String? = null,
    @SerialName("is_active") val isActive: Boolean = true,
)

/** Safe WhatsApp provider config — secrets stripped to has-* booleans. */
@Serializable
data class PlatformWaConfig(
    val provider: String? = null,
    val device: String? = null,
    @SerialName("phone_number_id") val phoneNumberId: String? = null,
    @SerialName("verify_token") val verifyToken: String? = null,
    @SerialName("has_token") val hasToken: Boolean = false,
    @SerialName("has_app_secret") val hasAppSecret: Boolean = false,
    @SerialName("has_webhook_secret") val hasWebhookSecret: Boolean = false,
)

/** Per-user AI usage row from RPC `ai_usage_summary`. */
@Serializable
data class AiUsageRow(
    @SerialName("user_id") val userId: String,
    val email: String? = null,
    @SerialName("total_credits") val totalCredits: Double = 0.0,
    @SerialName("total_input") val totalInput: Long = 0,
    @SerialName("total_output") val totalOutput: Long = 0,
    val calls: Long = 0,
)

// ---------------- finance ----------------

/** Row of the `account_balances` view. */
@Serializable
data class AccountBalance(
    val id: String,
    val name: String,
    val type: String = "cash",
    val currency: String = "IDR",
    val institution: String? = null,
    @SerialName("opening_balance")
    @Serializable(with = BigDecimalSerializer::class)
    val openingBalance: BigDecimal = BigDecimal.ZERO,
    @SerialName("current_balance")
    @Serializable(with = BigDecimalSerializer::class)
    val currentBalance: BigDecimal = BigDecimal.ZERO,
)

@Serializable
data class Transaction(
    val id: String,
    /** income | expense | transfer_debit | transfer_credit */
    val type: String,
    @Serializable(with = BigDecimalSerializer::class)
    val amount: BigDecimal,
    val description: String? = null,
    @SerialName("transaction_date") val transactionDate: LocalDate,
    @SerialName("created_at") val createdAt: Instant? = null,
    val account: AccountRef? = null,
    val category: Category? = null,
    /** manual | wa_assistant | import | recurring — the analysis needs this. */
    val source: String? = null,
    @SerialName("source_ref") val sourceRef: String? = null,
)

/**
 * Row of `bills`. `account` is the embedded join used by the Keuangan list and
 * the standalone bills page; the dashboard's projection query only needs
 * [AnalysisBillRow] instead.
 */
@Serializable
data class Bill(
    val id: String,
    val name: String,
    @Serializable(with = BigDecimalSerializer::class)
    val amount: BigDecimal,
    val currency: String = "IDR",
    @SerialName("next_due_date") val nextDueDate: LocalDate,
    val frequency: String = "monthly",
    @SerialName("is_paid") val isPaid: Boolean = false,
    /** Bills have no `is_active` column — they stop via `end_date`. */
    @SerialName("end_date") val endDate: LocalDate? = null,
    @SerialName("start_date") val startDate: LocalDate? = null,
    @SerialName("account_id") val accountId: String? = null,
    @SerialName("category_id") val categoryId: String? = null,
    val account: AccountName? = null,
)

/** Minimal embedded join: `account:accounts(name)`. */
@Serializable
data class AccountName(val name: String? = null)

/** Row of `installments` with the counterparty/date columns the list shows. */
@Serializable
data class Installment(
    val id: String,
    val name: String,
    val counterparty: String? = null,
    @SerialName("principal")
    @Serializable(with = BigDecimalSerializer::class)
    val principal: BigDecimal = BigDecimal.ZERO,
    @SerialName("installment_amount")
    @Serializable(with = BigDecimalSerializer::class)
    val installmentAmount: BigDecimal,
    val currency: String = "IDR",
    @SerialName("interest_rate")
    @Serializable(with = BigDecimalSerializer::class)
    val interestRate: BigDecimal? = null,
    @SerialName("paid_count") val paidCount: Int = 0,
    @SerialName("term_months") val termMonths: Int = 0,
    @SerialName("next_due_date") val nextDueDate: LocalDate? = null,
    val status: String = "active",
)

/**
 * Row of `loans`. `direction` is `lent` (we lent the money, a receivable) or
 * `borrowed` (we owe it); `status` is active/paid/written_off.
 */
@Serializable
data class Loan(
    val id: String,
    val direction: String,
    val counterparty: String? = null,
    @Serializable(with = BigDecimalSerializer::class)
    val principal: BigDecimal,
    val currency: String = "IDR",
    @SerialName("interest_rate")
    @Serializable(with = BigDecimalSerializer::class)
    val interestRate: BigDecimal? = null,
    @SerialName("term_months") val termMonths: Int? = null,
    @SerialName("start_date") val startDate: LocalDate? = null,
    val status: String = "active",
    @SerialName("account_id") val accountId: String? = null,
)

/** Row of `budgets`. `category` is the embedded join for the display name. */
@Serializable
data class Budget(
    val id: String,
    val name: String? = null,
    @Serializable(with = BigDecimalSerializer::class)
    val amount: BigDecimal,
    @SerialName("category_id") val categoryId: String? = null,
    val period: String = "monthly",
    @SerialName("is_active") val isActive: Boolean = true,
    val category: CategoryName? = null,
)

/** Row of `savings_goals`. */
@Serializable
data class SavingsGoal(
    val id: String,
    val name: String,
    @SerialName("target_amount")
    @Serializable(with = BigDecimalSerializer::class)
    val targetAmount: BigDecimal,
    @SerialName("current_amount")
    @Serializable(with = BigDecimalSerializer::class)
    val currentAmount: BigDecimal = BigDecimal.ZERO,
    val currency: String = "IDR",
    @SerialName("target_date") val targetDate: LocalDate? = null,
    @SerialName("is_completed") val isCompleted: Boolean = false,
)

@Serializable
data class RecurringIncome(
    val id: String,
    val name: String,
    @Serializable(with = BigDecimalSerializer::class)
    val amount: BigDecimal,
    val currency: String = "IDR",
    val frequency: String = "monthly",
    @SerialName("next_due_date") val nextDueDate: LocalDate,
    @SerialName("end_date") val endDate: LocalDate? = null,
    @SerialName("is_active") val isActive: Boolean = true,
    /** When true the received amount is prompted instead of taken from `amount`. */
    @SerialName("is_amount_variable") val isAmountVariable: Boolean = false,
    @SerialName("account_id") val accountId: String? = null,
    @SerialName("category_id") val categoryId: String? = null,
    @SerialName("start_date") val startDate: LocalDate? = null,
    val account: AccountRef? = null,
    val category: CategoryName? = null,
)

// ---------------- shapes used by the dashboard's month queries ----------------

/**
 * A current-month expense reduced to what budget progress needs: how much was
 * spent, and in which category (null = uncategorised, counted only against the
 * overall budget).
 */
@Serializable
data class BudgetSpendRow(
    @Serializable(with = BigDecimalSerializer::class)
    val amount: BigDecimal,
    @SerialName("category_id") val categoryId: String? = null,
)

// ---------------- ai chat ----------------

/** Row of `ai_conversations` — the chat history list. */
@Serializable
data class AiConversation(
    val id: String,
    val title: String? = null,
    @SerialName("updated_at") val updatedAt: Instant? = null,
)

/** Row of `ai_messages`. `content` is stored as `{"text": "..."}`. */
@Serializable
data class AiMessage(
    val id: String,
    val role: String,
    val content: AiMessageContent? = null,
    @SerialName("created_at") val createdAt: Instant? = null,
) {
    val text: String get() = content?.text.orEmpty()
}

@Serializable
data class AiMessageContent(val text: String? = null)

/** Response body of the `ai-chat` Edge Function. */
@Serializable
data class AiChatReply(
    val reply: String,
    @SerialName("conversation_id") val conversationId: String? = null,
    val usage: AiChatUsage? = null,
)

@Serializable
data class AiChatUsage(
    val input: Long = 0,
    val output: Long = 0,
) {
    val total: Long get() = input + output
}

/** Request body of the `ai-chat` Edge Function. */
@Serializable
data class AiChatRequest(
    val message: String,
    @SerialName("conversation_id") val conversationId: String? = null,
)

/** Month-to-date rows: only type/amount/category are needed for the totals. */
@Serializable
data class MonthTransaction(
    val type: String,
    @Serializable(with = BigDecimalSerializer::class)
    val amount: BigDecimal,
    val category: CategoryName? = null,
)

@Serializable
data class CategoryName(val name: String)

/**
 * `computeAnalysis` inputs. Separate from the full DTOs because the dashboard
 * selects only the columns the projection maths reads.
 */
@Serializable
data class AnalysisTxRow(
    val type: String,
    @Serializable(with = BigDecimalSerializer::class)
    val amount: BigDecimal,
    val source: String? = null,
    @SerialName("source_ref") val sourceRef: String? = null,
    @SerialName("transaction_date") val transactionDate: LocalDate,
)

@Serializable
data class AnalysisBillRow(
    @Serializable(with = BigDecimalSerializer::class)
    val amount: BigDecimal,
    val frequency: String,
    @SerialName("next_due_date") val nextDueDate: LocalDate,
    @SerialName("is_paid") val isPaid: Boolean = false,
    @SerialName("end_date") val endDate: LocalDate? = null,
    @SerialName("is_active") val isActive: Boolean = true,
)

@Serializable
data class AnalysisIncomeRow(
    @Serializable(with = BigDecimalSerializer::class)
    val amount: BigDecimal,
    val frequency: String,
    @SerialName("next_due_date") val nextDueDate: LocalDate,
    @SerialName("end_date") val endDate: LocalDate? = null,
    @SerialName("is_active") val isActive: Boolean = true,
)

@Serializable
data class AnalysisInstallmentRow(
    @SerialName("installment_amount")
    @Serializable(with = BigDecimalSerializer::class)
    val installmentAmount: BigDecimal,
    @SerialName("paid_count") val paidCount: Int = 0,
    @SerialName("term_months") val termMonths: Int = 0,
    val status: String = "active",
)
