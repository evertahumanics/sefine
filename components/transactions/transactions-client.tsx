"use client";

import * as React from "react";
import { Loader2Icon } from "lucide-react";

import { Picker } from "@/components/ui/picker";
import { GlassCard } from "@/components/glass/glass-card";
import { AdBanner } from "@/components/ads/ad-banner";
import { AdNativeSlot } from "@/components/ads/ad-native-slot";
import {
  TransactionList,
  type TxRow,
} from "@/components/transactions/transaction-list";
import { createClient } from "@/utils/supabase/client";
import { cn } from "@/lib/utils";

const TABS = [
  { key: "all", label: "Semua" },
  { key: "expense", label: "Pengeluaran" },
  { key: "income", label: "Pemasukan" },
] as const;
type Tab = (typeof TABS)[number]["key"];

/** Sentinel value for the Picker meaning "no category filter". */
const ALL = "__all__";

/** Must match the server page's query ordering. */
const PAGE_SIZE = 200;

const TX_COLUMNS =
  "id,type,amount,description,transaction_date,created_at,organization_id, account:accounts(id,name), category:categories(id,name,type)";

/**
 * Transactions page shell: type tabs (Semua/Pengeluaran/Pemasukan) + a category
 * filter, both applied client-side to the loaded list. The server renders the
 * first page; older pages load via infinite scroll in <TransactionList>.
 */
export function TransactionsClient({
  initialTransactions,
  canDelete,
}: {
  initialTransactions: TxRow[];
  canDelete: boolean;
}) {
  const [transactions, setTransactions] = React.useState(initialTransactions);
  const [tab, setTab] = React.useState<Tab>("all");
  const [categoryId, setCategoryId] = React.useState<string | null>(null);

  // ---- infinite scroll ----
  const [loadingMore, setLoadingMore] = React.useState(false);
  const [hasMore, setHasMore] = React.useState(
    initialTransactions.length >= PAGE_SIZE,
  );
  // Refs, not state: the observer callback must read fresh values without
  // re-subscribing on every render.
  const offsetRef = React.useRef(initialTransactions.length);
  const loadingRef = React.useRef(false);
  const sentinelRef = React.useRef<HTMLDivElement | null>(null);

  const loadMore = React.useCallback(async () => {
    if (loadingRef.current || !hasMore) return;
    loadingRef.current = true;
    setLoadingMore(true);
    try {
      const supabase = createClient();
      const { data } = await supabase
        .from("transactions")
        .select(TX_COLUMNS)
        .is("deleted_at", null)
        .in("type", ["income", "expense", "transfer_debit"])
        .order("transaction_date", { ascending: false })
        .order("created_at", { ascending: false })
        .range(offsetRef.current, offsetRef.current + PAGE_SIZE - 1);
      const rows = (data ?? []) as unknown as TxRow[];
      // De-dup defensively: a row edited elsewhere could shift ordering.
      setTransactions((prev) => {
        const seen = new Set(prev.map((t) => t.id));
        const fresh = rows.filter((t) => !seen.has(t.id));
        offsetRef.current += fresh.length;
        return [...prev, ...fresh];
      });
      if (rows.length < PAGE_SIZE) setHasMore(false);
    } catch {
      // Leave hasMore as-is; the sentinel stays mounted so scrolling
      // retried the fetch naturally.
    } finally {
      loadingRef.current = false;
      setLoadingMore(false);
    }
  }, [hasMore]);

  React.useEffect(() => {
    const el = sentinelRef.current;
    if (!el || !hasMore) return;
    const observer = new IntersectionObserver(
      (entries) => {
        if (entries.some((e) => e.isIntersecting)) void loadMore();
      },
      { rootMargin: "600px 0px" },
    );
    observer.observe(el);
    return () => observer.disconnect();
  }, [hasMore, loadMore, transactions.length]);

  // Categories that actually appear in the data (so the filter only offers
  // meaningful choices).
  const categories = React.useMemo(() => {
    const map = new Map<string, string>();
    for (const t of transactions) {
      if (t.category) map.set(t.category.id, t.category.name);
    }
    return Array.from(map.entries())
      .map(([id, name]) => ({ id, name }))
      .sort((a, b) => a.name.localeCompare(b.name));
  }, [transactions]);

  const filtered = React.useMemo(() => {
    return transactions.filter((t) => {
      if (tab === "income" && t.type !== "income") return false;
      if (tab === "expense" && t.type !== "expense") return false;
      if (categoryId && t.category?.id !== categoryId) return false;
      return true;
    });
  }, [transactions, tab, categoryId]);

  return (
    <div className="space-y-4">
      <AdBanner />
      <AdNativeSlot />
      <h1 className="font-heading text-xl font-semibold">Transaksi</h1>

      <div className="no-scrollbar flex gap-1.5 overflow-x-auto">
        {TABS.map((t) => (
          <button
            key={t.key}
            type="button"
            onClick={() => setTab(t.key)}
            className={cn(
              "shrink-0 rounded-full px-3 py-1 text-xs font-medium transition",
              tab === t.key
                ? "bg-primary text-primary-foreground"
                : "bg-muted/60 text-muted-foreground",
            )}
          >
            {t.label}
          </button>
        ))}
      </div>

      <Picker
        value={(categoryId ?? ALL) as string}
        placeholder="Semua kategori"
        options={[
          { value: ALL, label: "Semua kategori" },
          ...categories.map((c) => ({ value: c.id, label: c.name })),
        ]}
        onChange={(v) => setCategoryId(v === ALL ? null : v)}
      />

      {filtered.length === 0 ? (
        transactions.length === 0 ? (
          <TransactionList transactions={[]} canDelete={canDelete} />
        ) : (
          <GlassCard className="p-8 text-center text-sm text-muted-foreground">
            Tidak ada transaksi yang cocok dengan filter.
          </GlassCard>
        )
      ) : (
        <TransactionList transactions={filtered} canDelete={canDelete} />
      )}

      <div ref={sentinelRef} aria-hidden="true" className="h-1" />
      {loadingMore && (
        <div className="flex justify-center py-3">
          <Loader2Icon className="size-4 animate-spin text-muted-foreground" />
        </div>
      )}
    </div>
  );
}
