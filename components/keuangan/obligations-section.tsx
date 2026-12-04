"use client";

import * as React from "react";
import { useTransition } from "react";
import {
  CalendarClockIcon,
  CheckIcon,
  CreditCardIcon,
  HandCoinsIcon,
  PlusIcon,
  PencilIcon,
  SearchIcon,
  Trash2Icon,
  XIcon,
} from "lucide-react";
import { toast } from "sonner";

import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Badge } from "@/components/ui/badge";
import { GlassCard } from "@/components/glass/glass-card";
import { ConfirmDialog } from "@/components/ui/confirm-dialog";
import { AddObligationSheet } from "@/components/keuangan/add-obligation-sheet";
import { EditBillSheet } from "@/components/keuangan/edit-bill-sheet";
import { CollapsibleGroup } from "@/components/keuangan/collapsible-group";
import { createClient } from "@/utils/supabase/client";
import { currentYearMonth, defaultGroupOpen, groupByMonthYear, UNDATED_KEY } from "@/lib/keuangan-groups";
import {
  Sheet,
  SheetContent,
  SheetHeader,
  SheetTitle,
} from "@/components/ui/sheet";
import {
  deleteBill,
  deleteInstallment,
  deleteLoan,
  payBill,
  payInstallment,
  setLoanStatus,
} from "@/app/actions/recurring";
import { formatCurrency, formatDate, formatRelativeDay } from "@/lib/format";
import { cn } from "@/lib/utils";
import type { Obligation } from "@/components/keuangan/keuangan-client";

const KIND_LABEL: Record<Obligation["kind"], string> = {
  bill: "Tagihan",
  installment: "Cicilan",
  loan: "Pinjaman",
};
const KIND_ICON: Record<Obligation["kind"], React.ComponentType<{ className?: string }>> = {
  bill: CalendarClockIcon,
  installment: CreditCardIcon,
  loan: HandCoinsIcon,
};
const FREQ: Record<string, string> = {
  once: "Sekali",
  weekly: "Mingguan",
  monthly: "Bulanan",
  yearly: "Tahunan",
};

function formatMonthYear(ym: string): string {
  const [y, m] = ym.split("-").map(Number);
  if (!y || !m) return ym;
  return new Intl.DateTimeFormat("id-ID", { month: "long", year: "numeric" }).format(
    new Date(y, m - 1, 1),
  );
}

function dueStatus(date: string | null, isPaid: boolean) {
  if (isPaid) return { label: "Lunas", tone: "muted" as const };
  if (!date) return { label: "—", tone: "muted" as const };
  const today = new Date();
  today.setHours(0, 0, 0, 0);
  const d = new Date(date + "T00:00:00");
  const diff = Math.round((d.getTime() - today.getTime()) / 86_400_000);
  if (diff < 0) return { label: "Terlambat", tone: "rose" as const };
  if (diff === 0) return { label: "Hari ini", tone: "amber" as const };
  if (diff <= 7) return { label: `${diff} hari lagi`, tone: "amber" as const };
  return { label: formatRelativeDay(date), tone: "muted" as const };
}

const FILTERS = ["all", "bill", "installment", "loan"] as const;
type Filter = (typeof FILTERS)[number];

export function ObligationsSection({
  obligations,
  currency,
  canManage,
  canPay,
  activeOrgId,
}: {
  obligations: Obligation[];
  currency: string;
  canManage: boolean;
  canPay: boolean;
  activeOrgId: string;
}) {
  const [filter, setFilter] = React.useState<Filter>("all");
  const [addOpen, setAddOpen] = React.useState(false);
  const [editBill, setEditBill] = React.useState<Obligation | null>(null);
  // Increments per open so the sheet remounts with a fresh useActionState —
  // a stale success flag would otherwise insta-close the next edit session.
  const [editNonce, setEditNonce] = React.useState(0);
  const [query, setQuery] = React.useState("");
  // How many future-month groups are visible before "load more".
  const [visibleFuture, setVisibleFuture] = React.useState(3);

  // Accounts/categories for the edit sheet (the add sheet fetches its own).
  const [accountOptions, setAccountOptions] = React.useState<{ value: string; label: string }[]>([]);
  const [categoryOptions, setCategoryOptions] = React.useState<{ value: string; label: string }[]>([]);
  React.useEffect(() => {
    const supabase = createClient();
    void (async () => {
      const [a, c] = await Promise.all([
        supabase
          .from("accounts")
          .select("id,name")
          .eq("organization_id", activeOrgId)
          .eq("is_archived", false)
          .order("name"),
        supabase
          .from("categories")
          .select("id,name")
          .eq("organization_id", activeOrgId)
          .eq("type", "expense")
          .order("name"),
      ]);
      setAccountOptions((a.data ?? []).map((x: { id: string; name: string }) => ({ value: x.id, label: x.name })));
      setCategoryOptions((c.data ?? []).map((x: { id: string; name: string }) => ({ value: x.id, label: x.name })));
    })();
  }, [activeOrgId]);

  const q = query.trim().toLowerCase();
  const matchesName = (o: Obligation) =>
    !q ||
    o.name.toLowerCase().includes(q) ||
    (o.counterparty ?? "").toLowerCase().includes(q);

  const inFilter = (o: Obligation) => filter === "all" || o.kind === filter;
  const base = obligations.filter(matchesName);
  const active = base
    .filter((o) => !o.isPaid && inFilter(o))
    .slice()
    .sort((a, b) => (a.date ?? "9999").localeCompare(b.date ?? "9999"));
  const done = base.filter((o) => o.isPaid && inFilter(o));
  const groups = groupByMonthYear(active, (o) => o.date);
  // Per-month totals for header + footer. Mixed currencies inside one month
  // are possible in theory; use the page currency as display currency.
  const groupTotals = new Map(
    groups.map((g) => [
      g.key,
      g.items.reduce((sum, o) => sum + Number(o.amount), 0),
    ]),
  );
  // Paid per month: settled items whose due date falls in that month — the
  // "Selesai" section has no month grouping, so bucket them here for the
  // header stats.
  const groupPaid = new Map<string, number>();
  for (const o of done) {
    if (!o.date) continue;
    const key = o.date.slice(0, 7);
    groupPaid.set(key, (groupPaid.get(key) ?? 0) + Number(o.amount));
  }
  // While searching, force every month group open so matches in collapsed
  // future months are actually visible.
  const searching = q.length > 0;

  // Paginate future month groups (current/past months + undated always shown).
  const curYm = currentYearMonth();
  const futureKeys = new Set(
    groups.filter((g) => g.key !== UNDATED_KEY && g.key > curYm).map((g) => g.key),
  );
  const futureList = [...futureKeys].sort();
  const visibleFutureKeys = new Set(
    (searching ? futureList : futureList.slice(0, visibleFuture)),
  );
  const visibleGroups = groups.filter(
    (g) => g.key === UNDATED_KEY || g.key <= curYm || visibleFutureKeys.has(g.key),
  );
  const hasMoreFuture = !searching && futureList.length > visibleFuture;

  return (
    <div className="space-y-3">
      <div className="flex items-center justify-between gap-2">
        <h1 className="font-heading text-xl font-semibold">Tagihan</h1>
        {canManage && (
          <Button size="sm" onClick={() => setAddOpen(true)}>
            <PlusIcon className="size-4" />
            Tambah
          </Button>
        )}
      </div>

      <div className="no-scrollbar flex gap-1.5 overflow-x-auto">
        {FILTERS.map((f) => (
          <button
            key={f}
            type="button"
            onClick={() => setFilter(f)}
            className={cn(
              "shrink-0 rounded-full px-3 py-1 text-xs font-medium transition",
              filter === f
                ? "bg-primary text-primary-foreground"
                : "bg-muted/60 text-muted-foreground",
            )}
          >
            {f === "all" ? "Semua" : KIND_LABEL[f]}
          </button>
        ))}
      </div>

      <div className="relative">
        <SearchIcon className="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-muted-foreground" />
        <Input
          type="text"
          value={query}
          onChange={(e) => setQuery(e.target.value)}
          placeholder="Cari tagihan…"
          className="h-10 pl-9 pr-9"
        />
        {query && (
          <button
            type="button"
            onClick={() => setQuery("")}
            aria-label="Hapus pencarian"
            className="absolute right-2 top-1/2 grid size-6 -translate-y-1/2 place-items-center rounded-md text-muted-foreground transition hover:bg-muted"
          >
            <XIcon className="size-4" />
          </button>
        )}
      </div>

      {active.length === 0 ? (
        // Hide the empty card when a search only matches paid ("Selesai")
        // items — those still render in the section below.
        done.length === 0 || !searching ? (
          <GlassCard className="p-8 text-center text-sm text-muted-foreground">
            {searching ? (
              <>Tidak ada tagihan cocok dengan “{query.trim()}”.</>
            ) : (
              <>
                Belum ada tagihan.{" "}
                {canManage ? "Ketuk +Tambah untuk membuat." : ""}
              </>
            )}
          </GlassCard>
        ) : null
      ) : (
        <div className="space-y-4">
          {visibleGroups.map((g) => (
            <CollapsibleGroup
              key={g.key}
              title={g.label}
              count={g.items.length}
              noun="tagihan"
              defaultOpen={defaultGroupOpen(g.key)}
              storageKey={`sefine:kewajiban:group:${g.key}`}
              forceOpen={searching || undefined}
              paid={formatCurrency(groupPaid.get(g.key) ?? 0, currency)}
              total={formatCurrency(groupTotals.get(g.key) ?? 0, currency)}
            >
              {g.items.map((o) => (
                <ObligationCard
                  key={`${o.kind}-${o.id}-${o.date ?? "x"}`}
                  o={o}
                  currency={currency}
                  canPay={canPay}
                  canManage={canManage}
                  onEditBill={(bill) => {
                    setEditNonce((n) => n + 1);
                    setEditBill(bill);
                  }}
                />
              ))}
              <div className="flex items-center justify-between rounded-lg bg-muted/40 px-3 py-2 text-xs">
                <span className="text-muted-foreground">Total {g.label}</span>
                <span className="font-semibold tabular-nums">
                  {formatCurrency(groupTotals.get(g.key) ?? 0, currency)}
                </span>
              </div>
            </CollapsibleGroup>
          ))}
          {hasMoreFuture && (
            <Button
              variant="outline"
              className="w-full"
              onClick={() => setVisibleFuture((v) => v + 3)}
            >
              Muat bulan berikutnya ({futureList.length - visibleFuture} bulan lagi)
            </Button>
          )}
        </div>
      )}

      {done.length > 0 && (
        <div className="space-y-2 pt-2">
          <div className="px-1 text-xs font-medium text-muted-foreground">
            Selesai ({done.length})
          </div>
          <div className="space-y-2 opacity-70">
            {done.map((o) => (
              <ObligationCard
                key={`${o.kind}-${o.id}`}
                o={o}
                currency={currency}
                canPay={false}
                canManage={canManage}
              />
            ))}
          </div>
        </div>
      )}

      <AddObligationSheet
        open={addOpen}
        onOpenChange={setAddOpen}
        activeOrgId={activeOrgId}
      />
      {editBill && (
        <EditBillSheet
          key={editNonce}
          bill={editBill}
          open
          onOpenChange={(o) => {
            if (!o) setEditBill(null);
          }}
          accounts={accountOptions}
          categories={categoryOptions}
        />
      )}
    </div>
  );
}

function ObligationCard({
  o,
  currency,
  canPay,
  canManage,
  onEditBill,
}: {
  o: Obligation;
  currency: string;
  canPay: boolean;
  canManage: boolean;
  /** Bills only — opens the edit sheet for the whole series. */
  onEditBill?: (bill: Obligation) => void;
}) {
  const [pending, start] = useTransition();
  const [detailOpen, setDetailOpen] = React.useState(false);
  const Icon = KIND_ICON[o.kind];
  const status = dueStatus(o.date, o.isPaid);
  const d = o.date ? new Date(o.date + "T00:00:00") : null;
  const monthShort = d
    ? new Intl.DateTimeFormat("id-ID", { month: "short" }).format(d)
    : "";

  function pay() {
    start(async () => {
      let r: { error?: string } = {};
      if (o.kind === "bill") r = await payBill(o.id);
      else if (o.kind === "installment") r = await payInstallment(o.id);
      else r = await setLoanStatus(o.id, "paid");
      if (r?.error) toast.error(r.error);
      else toast.success(o.kind === "loan" ? "Ditandai lunas" : "Dibayar & dicatat");
    });
  }

  let meta = "";
  if (o.kind === "bill") {
    meta = [
      o.accountName ?? "Tanpa akun",
      o.frequency ? FREQ[o.frequency] ?? o.frequency : "",
      o.endDate ? `s/d ${formatMonthYear(o.endDate.slice(0, 7))}` : "",
    ]
      .filter(Boolean)
      .join(" · ");
  } else if (o.kind === "installment") {
    meta = [
      o.counterparty,
      `${o.paidCount ?? 0}/${o.term ?? 0} cicil`,
    ]
      .filter(Boolean)
      .join(" · ");
  } else {
    meta = [
      o.counterparty,
      o.term ? `${o.term} bln` : "",
      o.rate ? `${o.rate}%/th` : "",
    ]
      .filter(Boolean)
      .join(" · ");
  }

  return (
    <GlassCard variant="subtle" className="p-3">
      <button
        type="button"
        onClick={() => setDetailOpen(true)}
        className="flex w-full cursor-pointer items-center gap-3 rounded-lg text-left transition hover:bg-muted/40 focus-visible:ring-3 focus-visible:ring-ring/50"
      >
        {o.kind === "loan" ? (
          <span
            className={cn(
              "grid size-10 shrink-0 place-items-center rounded-full",
              o.isLent
                ? "bg-emerald-500/15 text-emerald-500"
                : "bg-rose-500/15 text-rose-500",
            )}
          >
            <Icon className="size-5" />
          </span>
        ) : d ? (
          <div
            className={cn(
              "grid w-11 shrink-0 place-items-center rounded-lg border py-1 text-center",
              status.tone === "rose"
                ? "border-rose-500/30 bg-rose-500/10 text-rose-500"
                : status.tone === "amber"
                  ? "border-amber-500/30 bg-amber-500/10 text-amber-600 dark:text-amber-400"
                  : "border-border bg-muted/40 text-foreground",
            )}
          >
            <span className="text-base leading-none font-bold">{d.getDate()}</span>
            <span className="text-[0.6rem] uppercase tracking-wide">{monthShort}</span>
          </div>
        ) : null}

        <div className="min-w-0 flex-1">
          <div className="flex flex-wrap items-center gap-1.5">
            <p className="truncate text-sm font-medium">{o.name}</p>
            <Badge variant="secondary" className="text-[0.55rem]">
              {KIND_LABEL[o.kind]}
            </Badge>
            {o.isProjected && (
              <Badge variant="secondary" className="text-[0.55rem] text-muted-foreground">
                Proyeksi
              </Badge>
            )}
            {o.kind === "loan" && (
              <Badge variant={o.isLent ? "default" : "secondary"} className="text-[0.55rem]">
                {o.isLent ? "Meminjamkan" : "Dipinjam"}
              </Badge>
            )}
          </div>
          <p className="truncate text-xs text-muted-foreground">{meta}</p>
        </div>

        <div className="shrink-0 text-right">
          <p className="text-sm font-semibold tabular-nums">
            {formatCurrency(o.amount, o.currency || currency)}
          </p>
          {!o.isPaid && (
            <Badge
              variant="secondary"
              className={cn(
                "mt-0.5 text-[0.6rem]",
                status.tone === "rose" && "bg-rose-500/15 text-rose-500",
                status.tone === "amber" && "bg-amber-500/15 text-amber-600 dark:text-amber-400",
              )}
            >
              {status.label}
            </Badge>
          )}
        </div>
      </button>

      {!o.isProjected && (
        <div className="mt-2 flex gap-2">
          {!o.isPaid && canPay && (
            <ConfirmDialog
              trigger={
                <Button variant="outline" size="sm" className="flex-1" disabled={pending}>
                  <CheckIcon className="size-4" />
                  {o.kind === "loan" ? "Tandai lunas" : "Bayar"}
                </Button>
              }
              title={
                o.kind === "loan"
                  ? `Tandai lunas ${o.name}?`
                  : `Bayar ${o.name}?`
              }
              description={
                o.kind === "loan"
                  ? "Status pinjaman menjadi lunas."
                  : "Akan dicatat sebagai pengeluaran dari akun terkait."
              }
              confirmText={o.kind === "loan" ? "Tandai lunas" : "Bayar"}
              destructive={false}
              onConfirm={pay}
            />
          )}
          {o.kind === "bill" && canManage && onEditBill && (
            <Button
              variant="ghost"
              size="icon-sm"
              aria-label="Edit"
              onClick={() => onEditBill(o)}
            >
              <PencilIcon className="size-4" />
            </Button>
          )}
          {canManage && (
            <ConfirmDialog
              trigger={
                <Button variant="ghost" size="icon-sm" aria-label="Hapus">
                  <Trash2Icon className="size-4 text-destructive" />
                </Button>
              }
              title={`Hapus ${o.kind === "bill" ? "tagihan" : o.kind === "installment" ? "cicilan" : "pinjaman"} ini?`}
              description="Data akan dihapus permanen. Transaksi yang sudah dicatat tetap ada."
              onConfirm={async () => {
                let r: { error?: string } = {};
                if (o.kind === "bill") r = await deleteBill(o.id);
                else if (o.kind === "installment") r = await deleteInstallment(o.id);
                else r = await deleteLoan(o.id);
                if (r?.error) toast.error(r.error);
                else toast.success("Dihapus");
              }}
            />
          )}
        </div>
      )}

      <ObligationDetailSheet
        o={o}
        currency={currency}
        open={detailOpen}
        onOpenChange={setDetailOpen}
      />
    </GlassCard>
  );
}

function ObligationDetailSheet({
  o,
  currency,
  open,
  onOpenChange,
}: {
  o: Obligation;
  currency: string;
  open: boolean;
  onOpenChange: (open: boolean) => void;
}) {
  const status = dueStatus(o.date, o.isPaid);
  return (
    <Sheet open={open} onOpenChange={onOpenChange}>
      <SheetContent
        side="bottom"
        className="glass-strong inset-x-0 mx-auto max-h-[92dvh] max-w-md overflow-y-auto rounded-b-none rounded-t-3xl p-0"
      >
        <SheetHeader className="px-5 pt-5">
          <div className="flex flex-wrap items-center gap-1.5">
            <Badge variant="secondary" className="text-[0.6rem]">
              {KIND_LABEL[o.kind]}
            </Badge>
            {o.kind === "loan" && (
              <Badge variant={o.isLent ? "default" : "secondary"} className="text-[0.6rem]">
                {o.isLent ? "Meminjamkan" : "Dipinjam"}
              </Badge>
            )}
            {o.isPaid && (
              <Badge className="bg-emerald-500/15 text-[0.6rem] text-emerald-600 dark:text-emerald-400">
                Lunas
              </Badge>
            )}
          </div>
          <SheetTitle className="text-lg">{o.name}</SheetTitle>
        </SheetHeader>

        <div className="px-5 pb-8 pt-2">
          <p className="text-xs text-muted-foreground">
            {o.kind === "loan"
              ? o.isLent
                ? "Nilai piutang"
                : "Nilai utang"
              : "Jumlah"}
          </p>
          <p className="font-heading text-3xl font-semibold tabular-nums">
            {formatCurrency(o.amount, o.currency || currency)}
          </p>
          {!o.isPaid && o.date && (
            <Badge
              variant="secondary"
              className={cn(
                "mt-2 text-[0.6rem]",
                status.tone === "rose" && "bg-rose-500/15 text-rose-500",
                status.tone === "amber" &&
                  "bg-amber-500/15 text-amber-600 dark:text-amber-400",
              )}
            >
              {status.label}
            </Badge>
          )}

          <div className="mt-4">
            <DetailRow label="Akun" value={o.accountName ?? "—"} />
            {o.kind === "bill" && o.frequency && (
              <DetailRow label="Frekuensi" value={FREQ[o.frequency] ?? o.frequency} />
            )}
            {o.kind === "bill" &&
              (o.endDate ? (
                <DetailRow label="Berulang sampai" value={formatDate(o.endDate)} />
              ) : (
                <DetailRow label="Berulang" value="Tanpa batas" />
              ))}
            {o.kind === "installment" && o.counterparty && (
              <DetailRow label="Kepada" value={o.counterparty} />
            )}
            {o.kind === "installment" && (
              <DetailRow
                label="Progres"
                value={`${o.paidCount ?? 0} / ${o.term ?? 0} cicilan`}
              />
            )}
            {o.kind === "loan" && o.counterparty && (
              <DetailRow label={o.isLent ? "Kepada" : "Dari"} value={o.counterparty} />
            )}
            {o.kind === "loan" && o.term ? (
              <DetailRow label="Tenor" value={`${o.term} bulan`} />
            ) : null}
            {o.kind === "loan" && o.rate ? (
              <DetailRow label="Bunga" value={`${o.rate}% / tahun`} />
            ) : null}
            {o.date && (
              <DetailRow label="Jatuh tempo" value={formatDate(o.date)} />
            )}
          </div>
        </div>
      </SheetContent>
    </Sheet>
  );
}

function DetailRow({ label, value }: { label: string; value: string }) {
  return (
    <div className="flex items-center justify-between gap-3 border-b border-border/40 py-2.5 text-sm last:border-0">
      <span className="text-muted-foreground">{label}</span>
      <span className="text-right font-medium">{value}</span>
    </div>
  );
}
