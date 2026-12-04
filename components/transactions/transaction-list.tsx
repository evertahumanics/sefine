"use client";

import * as React from "react";
import {
  ArrowDownLeftIcon,
  ArrowLeftRightIcon,
  ArrowUpRightIcon,
  PencilIcon,
  Trash2Icon,
} from "lucide-react";
import { toast } from "sonner";

import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { GlassCard } from "@/components/glass/glass-card";
import { ConfirmDialog } from "@/components/ui/confirm-dialog";
import {
  Sheet,
  SheetContent,
  SheetHeader,
  SheetTitle,
} from "@/components/ui/sheet";
import { EditTransactionSheet } from "@/components/transactions/edit-transaction-sheet";
import { deleteTransaction } from "@/app/actions/finance";
import { formatCurrency, formatRelativeDay } from "@/lib/format";
import { Secret } from "@/components/privacy/secret";
import { cn } from "@/lib/utils";

export type TxRow = {
  id: string;
  type: "income" | "expense" | "transfer_debit";
  amount: number;
  description: string | null;
  transaction_date: string;
  created_at: string;
  organization_id: string;
  account: { id: string; name: string } | null;
  category: { id: string; name: string; type: string } | null;
};

/**
 * Tinted badge stat used in the month/day headers: icon + amount inside a soft
 * pill — green for income, red for expense. Transfers sum to zero and show
 * `Rp 0`.
 */
function MoneyStat({
  amount,
  tone,
}: {
  amount: number;
  tone: "income" | "expense";
}) {
  const Icon = tone === "income" ? ArrowDownLeftIcon : ArrowUpRightIcon;
  return (
    <span
      className={cn(
        "flex items-center gap-1 rounded-full px-2 py-0.5 text-[0.7rem] font-medium tabular-nums",
        tone === "income"
          ? "bg-emerald-500/10 text-emerald-500"
          : "bg-rose-500/10 text-rose-500",
      )}
    >
      <Icon className="size-3 shrink-0" />
      <Secret value={formatCurrency(amount)} />
    </span>
  );
}

/** `YYYY-MM-DD` → `YYYY-MM` (the transactions arrive newest-first). */
function monthKey(date: string): string {
  return date.slice(0, 7);
}

function monthLabel(ym: string): string {
  const [y, m] = ym.split("-").map(Number);
  if (!y || !m) return ym;
  return new Intl.DateTimeFormat("id-ID", { month: "long", year: "numeric" }).format(
    new Date(y, m - 1, 1),
  );
}

export function TransactionList({
  transactions,
  canDelete,
}: {
  transactions: TxRow[];
  canDelete: boolean;
}) {
  const [editing, setEditing] = React.useState<TxRow | null>(null);
  const [editOpen, setEditOpen] = React.useState(false);
  const [detail, setDetail] = React.useState<TxRow | null>(null);

  function openEdit(t: TxRow) {
    setEditing(t);
    setEditOpen(true);
  }

  // Month groups (newest first — the list arrives sorted desc), each holding
  // its day groups. `transaction_date` is a plain `YYYY-MM-DD`, so slicing is
  // timezone-safe.
  const monthGroups = React.useMemo(() => {
    const byMonth = new Map<string, TxRow[]>();
    for (const t of transactions) {
      const key = monthKey(t.transaction_date);
      const arr = byMonth.get(key) ?? [];
      arr.push(t);
      byMonth.set(key, arr);
    }
    return Array.from(byMonth.entries()).map(([ym, items]) => {
      const income = items
        .filter((t) => t.type === "income")
        .reduce((s, t) => s + Number(t.amount), 0);
      const expense = items
        .filter((t) => t.type === "expense")
        .reduce((s, t) => s + Number(t.amount), 0);
      const dayMap = new Map<string, TxRow[]>();
      for (const t of items) {
        const arr = dayMap.get(t.transaction_date) ?? [];
        arr.push(t);
        dayMap.set(t.transaction_date, arr);
      }
      return { ym, income, expense, days: Array.from(dayMap.entries()) };
    });
  }, [transactions]);

  if (transactions.length === 0) {
    return (
      <GlassCard className="flex flex-col items-center gap-2 p-10 text-center">
        <p className="text-sm font-medium">Belum ada transaksi</p>
        <p className="text-xs text-muted-foreground">
          Ketuk tombol + untuk mencatat transaksi pertama Anda.
        </p>
      </GlassCard>
    );
  }

  return (
    <div className="space-y-4">
      {monthGroups.map(({ ym, income, expense, days }) => {
        return (
          <div key={ym} className="cv-auto space-y-2">
            <div className="flex items-center justify-between gap-2 px-1 pt-1">
              <span className="text-sm font-semibold">{monthLabel(ym)}</span>
              <span className="flex items-center gap-3 whitespace-nowrap">
                <MoneyStat amount={income} tone="income" />
                <MoneyStat amount={expense} tone="expense" />
              </span>
            </div>

            {days.map(([date, items]) => {
              const dayIncome = items
                .filter((t) => t.type === "income")
                .reduce((s, t) => s + Number(t.amount), 0);
              const dayExpense = items
                .filter((t) => t.type === "expense")
                .reduce((s, t) => s + Number(t.amount), 0);
              return (
                <div key={date} className="space-y-2">
                  <div className="flex items-center justify-between gap-2 px-1">
                    <span className="text-xs font-medium text-muted-foreground">
                      {formatRelativeDay(date)}
                    </span>
                    <span className="flex items-center gap-3 whitespace-nowrap">
                      <MoneyStat amount={dayIncome} tone="income" />
                      <MoneyStat amount={dayExpense} tone="expense" />
                    </span>
                  </div>
                  <GlassCard className="p-0">
                    {items.map((t, i) => (
                      <Row
                        key={t.id}
                        t={t}
                        canDelete={canDelete}
                        last={i === items.length - 1}
                        onEdit={() => openEdit(t)}
                        onOpenDetail={() => setDetail(t)}
                      />
                    ))}
                  </GlassCard>
                </div>
              );
            })}
          </div>
        );
      })}

      <EditTransactionSheet
        tx={editing}
        open={editOpen}
        onOpenChange={setEditOpen}
      />

      <TransactionDetailSheet
        tx={detail}
        canDelete={canDelete}
        open={!!detail}
        onOpenChange={(o) => !o && setDetail(null)}
        onEdit={(t) => {
          setDetail(null);
          openEdit(t);
        }}
      />
    </div>
  );
}

function Row({
  t,
  canDelete,
  last,
  onEdit,
  onOpenDetail,
}: {
  t: TxRow;
  canDelete: boolean;
  last: boolean;
  onEdit: () => void;
  onOpenDetail: () => void;
}) {
  const isIncome = t.type === "income";
  const isExpense = t.type === "expense";
  const Icon = isIncome
    ? ArrowDownLeftIcon
    : isExpense
      ? ArrowUpRightIcon
      : ArrowLeftRightIcon;
  const title =
    t.description ||
    t.category?.name ||
    (isIncome ? "Pemasukan" : isExpense ? "Pengeluaran" : "Transfer");

  return (
    <div
      className={cn(
        "flex items-center gap-3 p-3",
        !last && "border-b border-border/50",
      )}
    >
      <button
        type="button"
        onClick={onOpenDetail}
        className="flex min-w-0 flex-1 items-center gap-3 rounded-lg text-left transition hover:bg-muted/40 focus-visible:ring-3 focus-visible:ring-ring/50"
      >
        <span
          className={cn(
            "grid size-9 shrink-0 place-items-center rounded-full",
            isIncome
              ? "bg-emerald-500/15 text-emerald-500"
              : isExpense
                ? "bg-rose-500/15 text-rose-500"
                : "bg-primary/15 text-primary",
          )}
        >
          <Icon className="size-4" />
        </span>
        <div className="min-w-0 flex-1">
          <p className="truncate text-sm font-medium">{title}</p>
          <p className="truncate text-xs text-muted-foreground">
            {t.account?.name}
            {t.category ? ` · ${t.category.name}` : ""}
          </p>
        </div>
        <span
          className={cn(
            "shrink-0 text-sm font-semibold tabular-nums",
            isIncome
              ? "text-emerald-500"
              : isExpense
                ? "text-rose-500"
                : "text-foreground",
          )}
        >
          <Secret value={`${isIncome ? "+" : isExpense ? "-" : ""}${formatCurrency(Number(t.amount))}`} />
        </span>
      </button>
      {canDelete && (
        <div className="flex shrink-0 items-center">
          <Button
            variant="ghost"
            size="icon-sm"
            aria-label="Edit transaksi"
            onClick={onEdit}
          >
            <PencilIcon className="size-4 text-muted-foreground" />
          </Button>
          <ConfirmDialog
            trigger={
              <Button
                variant="ghost"
                size="icon-sm"
                aria-label="Hapus transaksi"
              >
                <Trash2Icon className="size-4 text-muted-foreground" />
              </Button>
            }
            title="Hapus transaksi?"
            description="Tindakan ini tidak bisa dibatalkan."
            onConfirm={async () => {
              const r = await deleteTransaction(t.id);
              if (r?.error) toast.error(r.error);
              else toast.success("Transaksi dihapus");
            }}
          />
        </div>
      )}
    </div>
  );
}

function TransactionDetailSheet({
  tx,
  canDelete,
  open,
  onOpenChange,
  onEdit,
}: {
  tx: TxRow | null;
  canDelete: boolean;
  open: boolean;
  onOpenChange: (o: boolean) => void;
  onEdit: (t: TxRow) => void;
}) {
  const isIncome = tx?.type === "income";
  const isExpense = tx?.type === "expense";
  const typeLabel = isIncome ? "Pemasukan" : isExpense ? "Pengeluaran" : "Transfer";
  const title = tx ? tx.description || tx.category?.name || typeLabel : "";
  const dateLabel = tx
    ? new Intl.DateTimeFormat("id-ID", {
        day: "numeric",
        month: "long",
        year: "numeric",
      }).format(new Date(tx.transaction_date + "T00:00:00"))
    : "—";

  return (
    <Sheet open={open} onOpenChange={onOpenChange}>
      <SheetContent
        side="bottom"
        className="glass-strong inset-x-0 mx-auto max-w-md rounded-b-none rounded-t-3xl p-0"
      >
        <SheetHeader className="px-5 pt-5">
          <Badge variant="secondary" className="w-fit text-[0.6rem]">
            {typeLabel}
          </Badge>
          <SheetTitle className="text-lg">{title}</SheetTitle>
        </SheetHeader>

        <div className="px-5 pb-8 pt-2">
          <p className="text-xs text-muted-foreground">Jumlah</p>
          <p
            className={cn(
              "font-heading text-3xl font-semibold tabular-nums",
              isIncome && "text-emerald-500",
              isExpense && "text-rose-500",
            )}
          >
            <Secret value={`${isIncome ? "+" : isExpense ? "-" : ""}${tx ? formatCurrency(Number(tx.amount)) : ""}`} />
          </p>

          <div className="mt-4">
            <DetailRow label="Tanggal" value={dateLabel} />
            <DetailRow label="Rekening" value={tx?.account?.name ?? "—"} />
            <DetailRow label="Kategori" value={tx?.category?.name ?? "—"} />
            <DetailRow label="Keterangan" value={tx?.description?.trim() || "—"} />
          </div>

          {canDelete && tx && (
            <div className="mt-5 flex gap-2">
              <Button
                variant="outline"
                size="lg"
                className="h-11 flex-1"
                onClick={() => onEdit(tx)}
              >
                <PencilIcon className="size-4" /> Edit
              </Button>
              <ConfirmDialog
                trigger={
                  <Button
                    variant="ghost"
                    size="lg"
                    className="h-11 flex-1 text-destructive hover:text-destructive"
                  >
                    <Trash2Icon className="size-4" /> Hapus
                  </Button>
                }
                title="Hapus transaksi?"
                description="Tindakan ini tidak bisa dibatalkan."
                onConfirm={async () => {
                  if (!tx) return;
                  const r = await deleteTransaction(tx.id);
                  if (r?.error) toast.error(r.error);
                  else {
                    toast.success("Transaksi dihapus");
                    onOpenChange(false);
                  }
                }}
              />
            </div>
          )}
        </div>
      </SheetContent>
    </Sheet>
  );
}

function DetailRow({ label, value }: { label: string; value: string }) {
  return (
    <div className="flex items-center justify-between gap-3 border-b border-border/40 py-2.5 text-sm last:border-0">
      <span className="text-muted-foreground">{label}</span>
      <span className="max-w-[65%] truncate text-right font-medium">{value}</span>
    </div>
  );
}
