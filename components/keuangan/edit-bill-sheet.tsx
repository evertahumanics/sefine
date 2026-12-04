"use client";

import * as React from "react";
import { useActionState, useEffect } from "react";

import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { MoneyInput } from "@/components/ui/money-input";
import { Label } from "@/components/ui/label";
import {
  Sheet,
  SheetContent,
  SheetDescription,
  SheetHeader,
  SheetTitle,
} from "@/components/ui/sheet";
import { Picker } from "@/components/ui/picker";
import { updateBill } from "@/app/actions/recurring";
import type { Obligation } from "@/components/keuangan/keuangan-client";

const FREQ_OPTIONS = [
  { value: "monthly", label: "Bulanan" },
  { value: "weekly", label: "Mingguan" },
  { value: "yearly", label: "Tahunan" },
  { value: "once", label: "Sekali" },
];

function Field({ label, children }: { label: string; children: React.ReactNode }) {
  return (
    <div className="space-y-1.5">
      <Label className="text-xs text-muted-foreground">{label}</Label>
      {children}
    </div>
  );
}

/**
 * Edit a bill's underlying record — one edit updates the whole series, since
 * every projected occurrence on the Keuangan page derives from this row.
 */
export function EditBillSheet({
  bill,
  open,
  onOpenChange,
  accounts,
  categories,
}: {
  /** The non-projected occurrence of the bill to edit. */
  bill: Obligation | null;
  open: boolean;
  onOpenChange: (open: boolean) => void;
  accounts: { value: string; label: string }[];
  categories: { value: string; label: string }[];
}) {
  const [state, formAction, pending] = useActionState(updateBill, {});

  // Close after a successful save (no error in the new state).
  useEffect(() => {
    if (open && !pending && state.ok) onOpenChange(false);
  }, [open, pending, state, onOpenChange]);

  return (
    <Sheet open={open} onOpenChange={onOpenChange}>
      <SheetContent
        side="bottom"
        className="glass-strong inset-x-0 mx-auto max-h-[92dvh] max-w-md overflow-y-auto rounded-b-none rounded-t-3xl p-0"
      >
        <SheetHeader className="px-5 pt-5">
          <SheetTitle className="text-lg">Edit tagihan</SheetTitle>
          <SheetDescription>
            Perubahan berlaku untuk seluruh tagihan ini — termasuk proyeksi
            bulan-bulan berikutnya.
          </SheetDescription>
        </SheetHeader>

        {bill && (
          <form action={formAction} className="space-y-3 px-5 pb-8 pt-2">
            <input type="hidden" name="id" value={bill.id} />
            <Field label="Nama">
              <Input name="name" required defaultValue={bill.name} className="h-11" />
            </Field>
            <Field label="Nominal">
              <MoneyInput name="amount" required defaultValue={bill.amount} />
            </Field>
            <Field label="Bayar dari akun">
              <AccountPicker bill={bill} accounts={accounts} />
            </Field>
            <Field label="Kategori (opsional)">
              <CategoryPicker bill={bill} categories={categories} />
            </Field>
            <Field label="Frekuensi">
              <FrequencyPicker bill={bill} />
            </Field>
            <div className="grid grid-cols-2 gap-3">
              <Field label="Jatuh tempo">
                <Input
                  name="next_due_date"
                  type="date"
                  defaultValue={bill.date ?? ""}
                  className="h-11"
                />
              </Field>
              <Field label="Sampai (opsional)">
                <Input
                  name="end_date"
                  type="date"
                  defaultValue={bill.endDate ?? ""}
                  className="h-11"
                />
              </Field>
            </div>
            <p className="-mt-1 text-[0.7rem] text-muted-foreground">
              Kosongkan tanggal akhir agar tagihan berulang tanpa batas.
            </p>
            {state.error && (
              <p className="text-xs text-destructive">{state.error}</p>
            )}
            <Button type="submit" size="lg" className="h-12 w-full" disabled={pending}>
              {pending ? "Menyimpan…" : "Simpan perubahan"}
            </Button>
          </form>
        )}
      </SheetContent>
    </Sheet>
  );
}

/** Pickers reset to the bill's value whenever a different bill is opened. */
function AccountPicker({
  bill,
  accounts,
}: {
  bill: Obligation;
  accounts: { value: string; label: string }[];
}) {
  const [value, setValue] = React.useState<string | null>(bill.accountId ?? null);
  React.useEffect(() => {
    setValue(bill.accountId ?? null);
  }, [bill.id, bill.accountId]);
  return (
    <>
      <Picker value={value} placeholder="Pilih akun" options={accounts} onChange={setValue} />
      <input type="hidden" name="account_id" value={value ?? ""} />
    </>
  );
}

function CategoryPicker({
  bill,
  categories,
}: {
  bill: Obligation;
  categories: { value: string; label: string }[];
}) {
  const [value, setValue] = React.useState<string | null>(bill.categoryId ?? null);
  React.useEffect(() => {
    setValue(bill.categoryId ?? null);
  }, [bill.id, bill.categoryId]);
  return (
    <>
      <Picker value={value} placeholder="Tanpa kategori" options={categories} onChange={setValue} />
      <input type="hidden" name="category_id" value={value ?? ""} />
    </>
  );
}

function FrequencyPicker({ bill }: { bill: Obligation }) {
  const [value, setValue] = React.useState(bill.frequency ?? "monthly");
  React.useEffect(() => {
    setValue(bill.frequency ?? "monthly");
  }, [bill.id, bill.frequency]);
  return (
    <>
      <Picker value={value} placeholder="Frekuensi" options={FREQ_OPTIONS} onChange={setValue} />
      <input type="hidden" name="frequency" value={value} />
    </>
  );
}
