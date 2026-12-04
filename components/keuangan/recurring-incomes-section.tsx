"use client";

import * as React from "react";
import { useActionState, useTransition } from "react";
import {
  CheckIcon,
  PlusIcon,
  SkipForwardIcon,
  Trash2Icon,
  TrendingUpIcon,
} from "lucide-react";
import { toast } from "sonner";

import { Button } from "@/components/ui/button";
import { SubmitButton } from "@/components/ui/submit-button";
import { Input } from "@/components/ui/input";
import { MoneyInput } from "@/components/ui/money-input";
import { Label } from "@/components/ui/label";
import { Badge } from "@/components/ui/badge";
import { GlassCard } from "@/components/glass/glass-card";
import {
  Sheet,
  SheetContent,
  SheetDescription,
  SheetHeader,
  SheetTitle,
} from "@/components/ui/sheet";
import { Picker } from "@/components/ui/picker";
import { DatePicker } from "@/components/ui/date-picker";
import { AmountInput } from "@/components/transactions/amount-input";
import { ConfirmDialog } from "@/components/ui/confirm-dialog";
import { createClient } from "@/utils/supabase/client";
import {
  createRecurringIncome,
  deleteRecurringIncome,
  receiveRecurringIncome,
  skipRecurringIncome,
} from "@/app/actions/recurring";
import { formatCurrency, formatDate, formatRelativeDay, toYmd } from "@/lib/format";
import { cn } from "@/lib/utils";
import { CollapsibleGroup } from "@/components/keuangan/collapsible-group";
import { currentYearMonth, defaultGroupOpen, groupByMonthYear, UNDATED_KEY } from "@/lib/keuangan-groups";

export type RecurringIncome = {
  id: string;
  name: string;
  amount: number;
  currency: string;
  frequency: string;
  next_due_date: string;
  end_date: string | null;
  is_active: boolean;
  is_amount_variable: boolean;
  account: { id: string; name: string } | null;
  category: { id: string; name: string } | null;
  /** Occurrence date (base = next_due_date; projected = a future month). */
  date?: string;
  /** A projected future occurrence (read-only, no Terima/Lewati/Hapus). */
  isProjected?: boolean;
};

const FREQ: Record<string, string> = {
  once: "Sekali",
  weekly: "Mingguan",
  monthly: "Bulanan",
  yearly: "Tahunan",
};

function dueStatus(next: string) {
  const today = new Date();
  today.setHours(0, 0, 0, 0);
  const d = new Date(next + "T00:00:00");
  const diff = Math.round((d.getTime() - today.getTime()) / 86_400_000);
  if (diff < 0) return { label: "Terlambat", tone: "rose" as const };
  if (diff === 0) return { label: "Hari ini", tone: "amber" as const };
  if (diff <= 7) return { label: `${diff} hari lagi`, tone: "amber" as const };
  return { label: formatRelativeDay(next), tone: "muted" as const };
}

/** Max occurrences generated per series (the real next one + projections). */
const PROJECTION_MAX = 12;

/** Advance a YYYY-MM-DD date by one period of the given frequency. */
function advancePeriod(freq: string, dateStr: string): string {
  const d = new Date(dateStr + "T00:00:00");
  if (freq === "weekly") d.setDate(d.getDate() + 7);
  else if (freq === "monthly") d.setMonth(d.getMonth() + 1);
  else if (freq === "yearly") d.setFullYear(d.getFullYear() + 1);
  else return dateStr; // once / unknown — no advancement
  return toYmd(d);
}

/**
 * Expand an active recurring income into its upcoming occurrences: the real
 * next due date plus projected future periods (so a monthly salary shows up
 * under every month going forward). Stops at `end_date` or {@link PROJECTION_MAX}.
 * The first occurrence is actionable; the rest are read-only projections.
 */
function projectIncome(i: RecurringIncome): RecurringIncome[] {
  const recurring =
    i.frequency === "weekly" || i.frequency === "monthly" || i.frequency === "yearly";
  if (!recurring) {
    return [{ ...i, date: i.next_due_date, isProjected: false }];
  }
  const out: RecurringIncome[] = [];
  let cur = i.next_due_date;
  for (let n = 0; n < PROJECTION_MAX; n++) {
    if (i.end_date && cur > i.end_date) break;
    out.push({ ...i, date: cur, isProjected: n > 0 });
    cur = advancePeriod(i.frequency, cur);
  }
  return out.length ? out : [{ ...i, date: i.next_due_date, isProjected: false }];
}

export function RecurringIncomesSection({
  incomes,
  currency,
  canManage,
  canAct,
  activeOrgId,
}: {
  incomes: RecurringIncome[];
  currency: string;
  canManage: boolean;
  canAct: boolean;
  activeOrgId: string;
}) {
  const [pending, start] = useTransition();
  const [addOpen, setAddOpen] = React.useState(false);
  const [receiveTarget, setReceiveTarget] = React.useState<RecurringIncome | null>(null);
  const [detail, setDetail] = React.useState<RecurringIncome | null>(null);
  // How many future-month groups are visible before "load more".
  const [visibleFuture, setVisibleFuture] = React.useState(3);

  const dateOf = (i: RecurringIncome) => i.date ?? i.next_due_date;
  const activeIncomes = incomes.filter((i) => i.is_active);
  // Expand each active recurring income into its upcoming occurrences so a
  // monthly salary, for example, appears under every future month.
  const active = activeIncomes
    .flatMap(projectIncome)
    .slice()
    .sort((a, b) => dateOf(a).localeCompare(dateOf(b)));
  const done = incomes.filter((i) => !i.is_active);
  const groups = groupByMonthYear(active, dateOf);
  // Per-month totals for header + footer.
  const groupTotals = new Map(
    groups.map((g) => [
      g.key,
      g.items.reduce((sum, i) => sum + Number(i.amount), 0),
    ]),
  );
  // Received per month: inactive schedules whose due date falls there.
  const groupPaid = new Map<string, number>();
  for (const i of done) {
    const date = dateOf(i);
    if (!date) continue;
    const key = date.slice(0, 7);
    groupPaid.set(key, (groupPaid.get(key) ?? 0) + Number(i.amount));
  }

  // Paginate future month groups (current/past months + undated always shown).
  const curYm = currentYearMonth();
  const futureKeys = groups
    .filter((g) => g.key !== UNDATED_KEY && g.key > curYm)
    .map((g) => g.key)
    .sort();
  const visibleFutureKeys = new Set(futureKeys.slice(0, visibleFuture));
  const visibleGroups = groups.filter(
    (g) => g.key === UNDATED_KEY || g.key <= curYm || visibleFutureKeys.has(g.key),
  );
  const hasMoreFuture = futureKeys.length > visibleFuture;

  return (
    <div className="space-y-3">
      <div className="flex items-center justify-between">
        <h1 className="font-heading text-xl font-semibold">Pendapatan</h1>
        {canManage && (
          <Button size="sm" onClick={() => setAddOpen(true)}>
            <PlusIcon className="size-4" /> Tambah
          </Button>
        )}
      </div>

      {active.length === 0 ? (
        <GlassCard className="p-8 text-center text-sm text-muted-foreground">
          Belum ada pendapatan berulang.{" "}
          {canManage ? "Ketuk +Tambah (mis. gaji bulanan)." : ""}
        </GlassCard>
      ) : (
        <div className="space-y-4">
          {visibleGroups.map((g) => (
            <CollapsibleGroup
              key={g.key}
              title={g.label}
              count={g.items.length}
              noun="pendapatan"
              defaultOpen={defaultGroupOpen(g.key)}
              storageKey={`sefine:pendapatan:group:${g.key}`}
              paid={formatCurrency(groupPaid.get(g.key) ?? 0, currency)}
              total={formatCurrency(groupTotals.get(g.key) ?? 0, currency)}
            >
              {g.items.map((i) => {
            const dateStr = i.date ?? i.next_due_date;
            const status = dueStatus(dateStr);
            const d = new Date(dateStr + "T00:00:00");
            const monthShort = new Intl.DateTimeFormat("id-ID", { month: "short" }).format(d);
            return (
              <GlassCard key={`${i.id}-${dateStr}`} variant="subtle" className="p-3">
                <button
                  type="button"
                  onClick={() => setDetail(i)}
                  className="flex w-full cursor-pointer items-center gap-3 rounded-lg text-left transition hover:bg-muted/40 focus-visible:ring-3 focus-visible:ring-ring/50"
                >
                  <div className="grid w-11 shrink-0 place-items-center rounded-lg border border-emerald-500/30 bg-emerald-500/10 py-1 text-center text-emerald-600 dark:text-emerald-400">
                    <span className="text-base leading-none font-bold">{d.getDate()}</span>
                    <span className="text-[0.6rem] uppercase tracking-wide">{monthShort}</span>
                  </div>
                  <div className="min-w-0 flex-1">
                    <div className="flex flex-wrap items-center gap-1.5">
                      <p className="truncate text-sm font-medium">{i.name}</p>
                      <Badge variant="secondary" className="text-[0.55rem]">
                        Pendapatan
                      </Badge>
                      {i.isProjected && (
                        <Badge variant="secondary" className="text-[0.55rem] text-muted-foreground">
                          Proyeksi
                        </Badge>
                      )}
                    </div>
                    <p className="truncate text-xs text-muted-foreground">
                      {i.account?.name ?? "Tanpa akun"}
                      {i.category ? ` · ${i.category.name}` : ""} ·{" "}
                      {FREQ[i.frequency] ?? i.frequency}
                      {i.end_date ? ` · s/d ${i.end_date}` : ""}
                    </p>
                  </div>
                  <div className="shrink-0 text-right">
                    <p className="text-sm font-semibold tabular-nums text-emerald-600 dark:text-emerald-400">
                      {i.is_amount_variable ? "± " : "+"}
                      {formatCurrency(Number(i.amount), i.currency || currency)}
                    </p>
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
                  </div>
                </button>

                {!i.isProjected && canAct && (
                  <div className="mt-2 flex gap-2">
                    <Button
                      variant="outline"
                      size="sm"
                      className="flex-1"
                      disabled={pending}
                      onClick={() =>
                        i.is_amount_variable
                          ? setReceiveTarget(i)
                          : start(async () => {
                              const r = await receiveRecurringIncome(i.id);
                              if (r?.error) toast.error(r.error);
                              else toast.success("Pendapatan dicatat");
                            })
                      }
                    >
                      <CheckIcon className="size-4" /> Terima
                    </Button>
                    <Button
                      variant="ghost"
                      size="sm"
                      disabled={pending}
                      onClick={() =>
                        start(async () => {
                          const r = await skipRecurringIncome(i.id);
                          if (r?.error) toast.error(r.error);
                          else toast.success("Dilewati bulan ini");
                        })
                      }
                    >
                      <SkipForwardIcon className="size-4" /> Lewati
                    </Button>
                    {canManage && (
                      <ConfirmDialog
                        trigger={
                          <Button variant="ghost" size="icon-sm" aria-label="Hapus permanen">
                            <Trash2Icon className="size-4 text-destructive" />
                          </Button>
                        }
                        title="Hapus pendapatan ini permanen?"
                        description="Pendapatan berulang akan dihapus selamanya. Transaksi yang sudah dicatat tidak ikut terhapus."
                        confirmText="Hapus permanen"
                        onConfirm={async () => {
                          const r = await deleteRecurringIncome(i.id);
                          if (r?.error) toast.error(r.error);
                          else toast.success("Dihapus permanen");
                        }}
                      />
                    )}
                  </div>
                )}
              </GlassCard>
                );
              })}
              <div className="flex items-center justify-between rounded-lg bg-emerald-500/10 px-3 py-2 text-xs">
                <span className="text-muted-foreground">Total {g.label}</span>
                <span className="font-semibold tabular-nums text-emerald-600 dark:text-emerald-400">
                  +{formatCurrency(groupTotals.get(g.key) ?? 0, currency)}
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
              Muat bulan berikutnya ({futureKeys.length - visibleFuture} bulan lagi)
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
            {done.map((i) => (
              <GlassCard key={i.id} variant="subtle" className="p-3">
                <button
                  type="button"
                  onClick={() => setDetail(i)}
                  className="flex w-full cursor-pointer items-center gap-3 rounded-lg text-left transition hover:bg-muted/40 focus-visible:ring-3 focus-visible:ring-ring/50"
                >
                  <span className="grid size-9 shrink-0 place-items-center rounded-full bg-emerald-500/15 text-emerald-600 dark:text-emerald-400">
                    <TrendingUpIcon className="size-5" />
                  </span>
                  <div className="min-w-0 flex-1">
                    <p className="truncate text-sm font-medium">{i.name}</p>
                    <p className="text-xs text-muted-foreground">
                      {FREQ[i.frequency] ?? i.frequency} · selesai
                    </p>
                  </div>
                  <span className="shrink-0 text-sm font-semibold tabular-nums text-emerald-600 dark:text-emerald-400">
                    +{formatCurrency(Number(i.amount), i.currency || currency)}
                  </span>
                </button>
              </GlassCard>
            ))}
          </div>
        </div>
      )}

      <ReceiveIncomeSheet
        income={receiveTarget}
        currency={currency}
        onOpenChange={(o) => !o && setReceiveTarget(null)}
      />
      <IncomeDetailSheet
        income={detail}
        currency={currency}
        onOpenChange={(o) => !o && setDetail(null)}
      />
      <AddRecurringIncomeSheet open={addOpen} onOpenChange={setAddOpen} activeOrgId={activeOrgId} />
    </div>
  );
}

function AddRecurringIncomeSheet({
  open,
  onOpenChange,
  activeOrgId,
}: {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  activeOrgId: string;
}) {
  const [accountId, setAccountId] = React.useState<string | null>(null);
  const [categoryId, setCategoryId] = React.useState<string | null>(null);
  const [frequency, setFrequency] = React.useState("monthly");
  const [startDate, setStartDate] = React.useState<string | null>(null);
  const [endDate, setEndDate] = React.useState<string | null>(null);
  const [variable, setVariable] = React.useState(false);
  const [accounts, setAccounts] = React.useState<{ value: string; label: string }[]>([]);
  const [catOptions, setCatOptions] = React.useState<{ value: string; label: string }[]>([]);
  const [state, action] = useActionState(createRecurringIncome, { error: undefined });

  React.useEffect(() => {
    if (state?.error) toast.error(state.error);
  }, [state]);
  React.useEffect(() => {
    if (state?.ok) {
      toast.success("Pendapatan berulang ditambahkan");
      onOpenChange(false);
    }
  }, [state, onOpenChange]);

  React.useEffect(() => {
    if (!open || !activeOrgId) return;
    const supabase = createClient();
    void (async () => {
      const [a, c] = await Promise.all([
        supabase.from("accounts").select("id,name").eq("organization_id", activeOrgId).eq("is_archived", false).order("name"),
        supabase.from("categories").select("id,name").eq("organization_id", activeOrgId).eq("type", "income").order("name"),
      ]);
      setAccounts((a.data ?? []).map((x: { id: string; name: string }) => ({ value: x.id, label: x.name })));
      setCatOptions((c.data ?? []).map((x: { id: string; name: string }) => ({ value: x.id, label: x.name })));
      setAccountId((prev) => prev ?? (a.data ?? [])[0]?.id ?? null);
    })();
  }, [open, activeOrgId]);

  const today = toYmd(new Date());

  return (
    <Sheet open={open} onOpenChange={onOpenChange}>
      <SheetContent
        side="bottom"
        className="glass-strong inset-x-0 mx-auto max-h-[92dvh] max-w-md overflow-y-auto rounded-b-none rounded-t-3xl p-0"
      >
        <SheetHeader className="px-5 pt-5">
          <SheetTitle className="text-lg">Tambah pendapatan berulang</SheetTitle>
          <SheetDescription>
            Catat pemasukan rutin (mis. gaji). Saat diterima, ketuk “Terima”
            untuk menambahkan otomatis.
          </SheetDescription>
        </SheetHeader>
        <form action={action} className="space-y-3 px-5 pb-8 pt-2">
          <div className="space-y-1.5">
            <Label htmlFor="ri-name">Nama</Label>
            <Input id="ri-name" name="name" required placeholder="cth. Gaji bulanan" className="h-11" />
          </div>
          <div className="space-y-1.5">
            <Label htmlFor="ri-amount">Nominal</Label>
            <MoneyInput id="ri-amount" name="amount" required />
          </div>
          <button
            type="button"
            onClick={() => setVariable((v) => !v)}
            className={cn(
              "flex w-full items-start gap-3 rounded-lg border p-3 text-left transition",
              variable ? "border-primary bg-primary/5" : "border-border",
            )}
          >
            <span
              className={cn(
                "mt-0.5 grid size-5 shrink-0 place-items-center rounded-md border",
                variable
                  ? "border-primary bg-primary text-primary-foreground"
                  : "border-input",
              )}
            >
              {variable && <CheckIcon className="size-3.5" />}
            </span>
            <span className="flex-1">
              <span className="block text-sm font-medium">Nominal bisa berubah</span>
              <span className="block text-xs text-muted-foreground">
                Jumlah tiap periode bisa beda (mis. freelance/komisi). Saat
                menekan Terima, Anda isi jumlah sebenarnya.
              </span>
            </span>
          </button>
          <input type="hidden" name="is_amount_variable" value={variable ? "true" : "false"} />
          <div className="space-y-1.5">
            <Label className="text-xs text-muted-foreground">Masuk ke akun</Label>
            <Picker value={accountId} placeholder="Pilih akun" options={accounts} onChange={setAccountId} />
            <input type="hidden" name="account_id" value={accountId ?? ""} />
          </div>
          <div className="space-y-1.5">
            <Label className="text-xs text-muted-foreground">Kategori (opsional)</Label>
            <Picker value={categoryId} placeholder="Tanpa kategori" options={catOptions} onChange={setCategoryId} />
            <input type="hidden" name="category_id" value={categoryId ?? ""} />
          </div>
          <div className="space-y-1.5">
            <Label className="text-xs text-muted-foreground">Frekuensi</Label>
            <Picker
              value={frequency}
              placeholder="Frekuensi"
              options={[
                { value: "monthly", label: "Bulanan" },
                { value: "weekly", label: "Mingguan" },
                { value: "yearly", label: "Tahunan" },
                { value: "once", label: "Sekali" },
              ]}
              onChange={setFrequency}
            />
            <input type="hidden" name="frequency" value={frequency} />
          </div>
          <div className="grid grid-cols-2 gap-3">
            <div className="space-y-1.5">
              <Label className="text-xs text-muted-foreground">Jatuh tempo</Label>
              <DatePicker value={startDate} onChange={setStartDate} placeholder={today} />
              <input type="hidden" name="start_date" value={startDate ?? ""} />
            </div>
            {frequency !== "once" && (
              <div className="space-y-1.5">
                <Label className="text-xs text-muted-foreground">Sampai (opsional)</Label>
                <DatePicker value={endDate} onChange={setEndDate} />
                <input type="hidden" name="end_date" value={endDate ?? ""} />
              </div>
            )}
          </div>
          <SubmitButton size="lg" className="h-12 w-full">Simpan</SubmitButton>
        </form>
      </SheetContent>
    </Sheet>
  );
}

function ReceiveIncomeSheet({
  income,
  currency,
  onOpenChange,
}: {
  income: RecurringIncome | null;
  currency: string;
  onOpenChange: (open: boolean) => void;
}) {
  const [amt, setAmt] = React.useState<number | null>(null);
  const [pending, start] = useTransition();

  React.useEffect(() => {
    setAmt(income?.amount ?? null);
  }, [income]);

  if (!income) return null;

  return (
    <Sheet open={!!income} onOpenChange={onOpenChange}>
      <SheetContent
        side="bottom"
        className="glass-strong inset-x-0 mx-auto max-w-md rounded-b-none rounded-t-3xl p-0"
      >
        <SheetHeader className="px-5 pt-5">
          <SheetTitle className="text-lg">Terima {income.name}</SheetTitle>
          <SheetDescription>
            Nominal pendapatan ini bisa berubah. Masukkan jumlah sebenarnya yang
            diterima periode ini.
          </SheetDescription>
        </SheetHeader>
        <div className="space-y-3 px-5 pb-8 pt-2">
          <AmountInput value={amt} onValueChange={setAmt} />
          <Button
            className="h-12 w-full"
            disabled={pending || !amt}
            onClick={() =>
              start(async () => {
                const r = await receiveRecurringIncome(income.id, amt ?? undefined);
                if (r?.error) toast.error(r.error);
                else {
                  toast.success("Pendapatan dicatat");
                  onOpenChange(false);
                }
              })
            }
          >
            {pending
              ? "Menyimpan…"
              : `Terima${amt ? ` ${formatCurrency(amt, income.currency || currency)}` : ""}`}
          </Button>
        </div>
      </SheetContent>
    </Sheet>
  );
}

function IncomeDetailSheet({
  income,
  currency,
  onOpenChange,
}: {
  income: RecurringIncome | null;
  currency: string;
  onOpenChange: (open: boolean) => void;
}) {
  if (!income) return null;
  const occDate = income.date ?? income.next_due_date;
  const status = dueStatus(occDate);
  const remaining = income.end_date
    ? formatDate(income.end_date)
    : "Tanpa batas";

  return (
    <Sheet open={!!income} onOpenChange={onOpenChange}>
      <SheetContent
        side="bottom"
        className="glass-strong inset-x-0 mx-auto max-h-[92dvh] max-w-md overflow-y-auto rounded-b-none rounded-t-3xl p-0"
      >
        <SheetHeader className="px-5 pt-5">
          <div className="flex flex-wrap items-center gap-1.5">
            <Badge variant="secondary" className="text-[0.6rem]">
              Pendapatan
            </Badge>
            {!income.is_active ? (
              <Badge className="bg-muted text-[0.6rem] text-muted-foreground">
                Selesai
              </Badge>
            ) : (
              <Badge
                variant="secondary"
                className={cn(
                  "text-[0.6rem]",
                  status.tone === "rose" && "bg-rose-500/15 text-rose-500",
                  status.tone === "amber" &&
                    "bg-amber-500/15 text-amber-600 dark:text-amber-400",
                )}
              >
                {status.label}
              </Badge>
            )}
          </div>
          <SheetTitle className="text-lg">{income.name}</SheetTitle>
        </SheetHeader>

        <div className="px-5 pb-8 pt-2">
          <p className="text-xs text-muted-foreground">Jumlah</p>
          <p className="font-heading text-3xl font-semibold tabular-nums text-emerald-600 dark:text-emerald-400">
            {income.is_amount_variable ? "± " : "+"}
            {formatCurrency(Number(income.amount), income.currency || currency)}
          </p>

          <div className="mt-4">
            <DetailRow label="Akun" value={income.account?.name ?? "—"} />
            <DetailRow label="Kategori" value={income.category?.name ?? "—"} />
            <DetailRow
              label="Frekuensi"
              value={FREQ[income.frequency] ?? income.frequency}
            />
            <DetailRow
              label="Nominal"
              value={income.is_amount_variable ? "Bisa berubah" : "Tetap"}
            />
            <DetailRow label="Jatuh tempo" value={formatDate(occDate)} />
            <DetailRow label="Berulang sampai" value={remaining} />
            <DetailRow
              label="Status"
              value={income.is_active ? "Aktif" : "Selesai"}
            />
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
