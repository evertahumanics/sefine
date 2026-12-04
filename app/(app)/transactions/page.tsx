import { requireActiveOrg } from "@/lib/session";
import { createClient } from "@/utils/supabase/server";
import { can } from "@/lib/rbac/permissions";
import { TransactionsClient } from "@/components/transactions/transactions-client";
import type { TxRow } from "@/components/transactions/transaction-list";

export const PAGE_SIZE = 200;

export default async function TransactionsPage() {
  const ctx = await requireActiveOrg();
  const active = ctx.memberships.find(
    (m) => m.organization_id === ctx.activeOrgId,
  )!;

  const supabase = await createClient();
  const { data } = await supabase
    .from("transactions")
    .select(
      "id,type,amount,description,transaction_date,created_at,organization_id, account:accounts(id,name), category:categories(id,name,type)",
    )
    .eq("organization_id", ctx.activeOrgId)
    .is("deleted_at", null)
    .in("type", ["income", "expense", "transfer_debit"])
    .order("transaction_date", { ascending: false })
    .order("created_at", { ascending: false })
    .range(0, PAGE_SIZE - 1);

  return (
    <TransactionsClient
      initialTransactions={(data ?? []) as unknown as TxRow[]}
      canDelete={can(active.role, "transaction.delete")}
    />
  );
}
