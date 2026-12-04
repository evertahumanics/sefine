"use client";

import * as React from "react";

import { Picker } from "@/components/ui/picker";
import { GlassCard } from "@/components/glass/glass-card";
import { AdBanner } from "@/components/ads/ad-banner";
import { AdNativeSlot } from "@/components/ads/ad-native-slot";
import {
  TransactionList,
  type TxRow,
} from "@/components/transactions/transaction-list";
import { cn } from "@/lib/utils";

const TABS = [
  { key: "all", label: "Semua" },
  { key: "expense", label: "Pengeluaran" },
  { key: "income", label: "Pemasukan" },
] as const;
type Tab = (typeof TABS)[number]["key"];

/** Sentinel value for the Picker meaning "no category filter". */
const ALL = "__all__";

/**
 * Transactions page shell: type tabs (Semua/Pengeluaran/Pemasukan) + a category
 * filter, both applied client-side to the already-fetched list. The list itself
 * (grouping, detail, edit, delete) is handled by <TransactionList>.
 */
export function TransactionsClient({
  transactions,
  canDelete,
}: {
  transactions: TxRow[];
  canDelete: boolean;
}) {
  const [tab, setTab] = React.useState<Tab>("all");
  const [categoryId, setCategoryId] = React.useState<string | null>(null);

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
    </div>
  );
}
