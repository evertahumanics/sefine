import {
  KeuanganClient,
  type Obligation,
} from "@/components/keuangan/keuangan-client";
import type { RecurringIncome } from "@/components/keuangan/recurring-incomes-section";
import type { BudgetRow } from "@/components/budgets/budgets-client";
import type { GoalRow } from "@/components/goals/goals-client";
import { requireActiveOrg } from "@/lib/session";
import { createClient } from "@/utils/supabase/server";
import { toYmd } from "@/lib/format";

/** How far forward to project the recurring schedule, and a per-item cap. */
const HORIZON_MONTHS = 12;
const MAX_OCCURRENCES = 12;

/** Next occurrence date (YYYY-MM-DD) after `dateStr` for a frequency, or null for 'once'. */
function stepDate(dateStr: string, frequency: string): string | null {
  const d = new Date(`${dateStr}T00:00:00`);
  if (frequency === "weekly") d.setDate(d.getDate() + 7);
  else if (frequency === "monthly") d.setMonth(d.getMonth() + 1);
  else if (frequency === "yearly") d.setFullYear(d.getFullYear() + 1);
  else return null;
  return toYmd(d);
}

export default async function KeuanganPage() {
  const ctx = await requireActiveOrg();
  const orgId = ctx.activeOrgId!;
  const active = ctx.memberships.find(
    (m) => m.organization_id === orgId,
  )!;
  const currency = active.organization.base_currency;

  const supabase = await createClient();
  const monthStart = new Date(
    new Date().getFullYear(),
    new Date().getMonth(),
    1,
  )
    .toISOString()
    .slice(0, 10);

  // Current + horizon months (local time) used to bound future projection.
  const today = new Date();
  const currentYm = `${today.getFullYear()}-${String(today.getMonth() + 1).padStart(2, "0")}`;
  const horizon = new Date(today.getFullYear(), today.getMonth() + HORIZON_MONTHS, 1);
  const horizonYm = `${horizon.getFullYear()}-${String(horizon.getMonth() + 1).padStart(2, "0")}`;

  const [billsRes, instRes, loansRes, riRes, budgetsRes, catsRes, txRes, goalsRes] =
    await Promise.all([
      supabase
        .from("bills")
        .select(
          "id,name,amount,currency,frequency,next_due_date,end_date,is_paid,account_id,category_id, account:accounts(name)",
        )
        .eq("organization_id", orgId)
        .order("next_due_date", { ascending: true }),
      supabase
        .from("installments")
        .select(
          "id,name,counterparty,installment_amount,currency,term_months,paid_count,next_due_date,status",
        )
        .eq("organization_id", orgId)
        .order("next_due_date", { ascending: true }),
      supabase
        .from("loans")
        .select(
          "id,direction,counterparty,principal,currency,interest_rate,term_months,start_date,status",
        )
        .eq("organization_id", orgId)
        .order("created_at", { ascending: false }),
      supabase
        .from("recurring_incomes")
        .select(
          "id,name,amount,currency,frequency,next_due_date,end_date,is_active,is_amount_variable, account:accounts(id,name), category:categories(id,name)",
        )
        .eq("organization_id", orgId)
        .order("next_due_date", { ascending: true }),
      supabase
        .from("budgets")
        .select("id,name,amount,category_id,period")
        .eq("organization_id", orgId)
        .eq("is_active", true),
      supabase
        .from("categories")
        .select("id,name")
        .eq("organization_id", orgId)
        .eq("type", "expense")
        .order("name"),
      supabase
        .from("transactions")
        .select("amount,category_id")
        .eq("organization_id", orgId)
        .eq("type", "expense")
        .is("deleted_at", null)
        .gte("transaction_date", monthStart),
      supabase
        .from("savings_goals")
        .select(
          "id,name,target_amount,current_amount,currency,target_date,is_completed",
        )
        .eq("organization_id", orgId)
        .order("is_completed", { ascending: true })
        .order("target_date", { ascending: true, nullsFirst: false }),
    ]);

  // ---- merged obligations (with forward projection for recurring items) ----
  const obligations: Obligation[] = [];
  for (const b of (billsRes.data ?? []) as unknown as Array<{
    id: string; name: string; amount: number; currency: string;
    frequency: string; next_due_date: string; end_date: string | null;
    is_paid: boolean; account_id: string | null; category_id: string | null;
    account: { name: string } | null;
  }>) {
    const base = {
      id: b.id, kind: "bill" as const, name: b.name, amount: Number(b.amount),
      currency: b.currency, isPaid: b.is_paid, accountName: b.account?.name ?? null,
      accountId: b.account_id, categoryId: b.category_id,
      frequency: b.frequency, endDate: b.end_date,
    };
    // Real next occurrence:
    obligations.push({ ...base, date: b.next_due_date, isProjected: false });
    // Projected future occurrences (skip 'once'):
    if (b.frequency !== "once") {
      let cur = b.next_due_date;
      for (let k = 0; k < MAX_OCCURRENCES; k++) {
        const next = stepDate(cur, b.frequency);
        if (!next) break;
        if (b.end_date && next > b.end_date) break;
        if (next.slice(0, 7) > horizonYm) break;
        if (next.slice(0, 7) > currentYm) {
          obligations.push({ ...base, date: next, isProjected: true });
        }
        cur = next;
      }
    }
  }
  for (const i of (instRes.data ?? []) as unknown as Array<{
    id: string; name: string; counterparty: string | null;
    installment_amount: number; currency: string; term_months: number;
    paid_count: number; next_due_date: string; status: string;
  }>) {
    const base = {
      id: i.id, kind: "installment" as const, name: i.name,
      amount: Number(i.installment_amount), currency: i.currency,
      isPaid: i.status === "paid", term: i.term_months, paidCount: i.paid_count,
      counterparty: i.counterparty,
    };
    obligations.push({ ...base, date: i.next_due_date, isProjected: false });
    if (i.status !== "paid") {
      const remaining = Math.max(0, i.term_months - i.paid_count);
      let cur = i.next_due_date;
      for (let k = 1; k < remaining && k <= MAX_OCCURRENCES; k++) {
        const next = stepDate(cur, "monthly");
        if (!next) break;
        if (next.slice(0, 7) > horizonYm) break;
        if (next.slice(0, 7) > currentYm) {
          obligations.push({ ...base, date: next, isProjected: true });
        }
        cur = next;
      }
    }
  }
  for (const l of (loansRes.data ?? []) as unknown as Array<{
    id: string; direction: "lent" | "borrowed"; counterparty: string | null;
    principal: number; currency: string; interest_rate: number | null;
    term_months: number | null; start_date: string; status: string;
  }>) {
    obligations.push({
      id: l.id, kind: "loan",
      name: l.counterparty || (l.direction === "lent" ? "Piutang" : "Pinjaman"),
      amount: Number(l.principal), currency: l.currency, date: l.start_date,
      isPaid: l.status !== "active", isLent: l.direction === "lent",
      term: l.term_months, rate: l.interest_rate, counterparty: l.counterparty,
    });
  }

  // ---- budgets with spent this month ----
  const spentByCat = new Map<string, number>();
  let totalExpense = 0;
  for (const t of (txRes.data ?? []) as Array<{
    amount: number; category_id: string | null;
  }>) {
    totalExpense += Number(t.amount);
    if (t.category_id) {
      spentByCat.set(
        t.category_id,
        (spentByCat.get(t.category_id) ?? 0) + Number(t.amount),
      );
    }
  }
  const catName = new Map(
    (catsRes.data ?? []).map((c: { id: string; name: string }) => [c.id, c.name]),
  );
  const budgetRows: BudgetRow[] = (budgetsRes.data ?? []).map(
    (b: {
      id: string; name: string | null; amount: number;
      category_id: string | null; period: string;
    }) => ({
      id: b.id, name: b.name, amount: Number(b.amount), period: b.period,
      category_name: b.category_id ? catName.get(b.category_id) ?? null : null,
      spent: b.category_id ? spentByCat.get(b.category_id) ?? 0 : totalExpense,
    }),
  );

  const goals = (goalsRes.data ?? []) as GoalRow[];
  // Recurring incomes are projected client-side (RecurringIncomesSection via
  // projectIncome), so pass the raw rows through — projecting here too would
  // double-expand every series.
  const incomes = (riRes.data ?? []) as unknown as RecurringIncome[];

  return (
    <KeuanganClient
      obligations={obligations}
      incomes={incomes}
      budgets={budgetRows}
      categories={(catsRes.data ?? []) as { id: string; name: string }[]}
      goals={goals}
      currency={currency}
      role={active.role}
      activeOrgId={orgId}
    />
  );
}
