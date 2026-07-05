"use client";

import * as React from "react";
import { useActionState } from "react";
import { toast } from "sonner";

import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { SubmitButton } from "@/components/ui/submit-button";
import { GlassCard } from "@/components/glass/glass-card";
import { setPasscode, disablePasscode } from "@/app/actions/security";

export function PasscodeSettings({ hasPasscode }: { hasPasscode: boolean }) {
  if (!hasPasscode) return <EnableForm />;
  return (
    <div className="space-y-4">
      <ChangeForm />
      <DisableForm />
    </div>
  );
}

function useActionResult(
  state: { error?: string; ok?: boolean } | undefined,
  okMessage: string,
) {
  React.useEffect(() => {
    if (state?.error) toast.error(state.error);
  }, [state]);
  React.useEffect(() => {
    if (state?.ok) toast.success(okMessage);
  }, [state, okMessage]);
}

function EnableForm() {
  const [state, action] = useActionState(setPasscode, { error: undefined });
  useActionResult(state, "Passcode diaktifkan");
  return (
    <GlassCard className="space-y-3 p-4">
      <div>
        <p className="text-sm font-medium">Aktifkan passcode</p>
        <p className="text-xs text-muted-foreground">
          Minta PIN 6 digit setiap kali app pertama dibuka.
        </p>
      </div>
      <form action={action} className="space-y-3">
        <PinField id="pc-new" label="PIN baru" name="passcode" autoFocus />
        <PinField id="pc-confirm" label="Konfirmasi PIN" name="confirm" />
        <SubmitButton className="h-11 w-full">Aktifkan</SubmitButton>
      </form>
    </GlassCard>
  );
}

function ChangeForm() {
  const [state, action] = useActionState(setPasscode, { error: undefined });
  useActionResult(state, "Passcode diperbarui");
  return (
    <GlassCard className="space-y-3 p-4">
      <p className="text-sm font-medium">Ubah passcode</p>
      <form action={action} className="space-y-3">
        <PinField id="pc-current" label="PIN saat ini" name="current" autoFocus />
        <PinField id="pc-new" label="PIN baru" name="passcode" />
        <PinField id="pc-confirm" label="Konfirmasi PIN baru" name="confirm" />
        <SubmitButton className="h-11 w-full">Ubah</SubmitButton>
      </form>
    </GlassCard>
  );
}

function DisableForm() {
  const [state, action] = useActionState(disablePasscode, {
    error: undefined,
  });
  useActionResult(state, "Passcode dimatikan");
  return (
    <GlassCard className="space-y-3 p-4">
      <p className="text-sm font-medium">Nonaktifkan passcode</p>
      <form action={action} className="space-y-3">
        <PinField id="pc-del" label="PIN saat ini" name="current" autoFocus />
        <SubmitButton variant="destructive" className="h-11 w-full">
          Nonaktifkan
        </SubmitButton>
      </form>
    </GlassCard>
  );
}

function PinField({
  id,
  label,
  name,
  autoFocus,
}: {
  id: string;
  label: string;
  name: string;
  autoFocus?: boolean;
}) {
  return (
    <div className="space-y-1.5">
      <Label htmlFor={id}>{label}</Label>
      <Input
        id={id}
        name={name}
        type="password"
        inputMode="numeric"
        autoComplete="off"
        pattern="\d{6}"
        maxLength={6}
        required
        autoFocus={autoFocus}
        placeholder="••••••"
        className="h-11 text-base tracking-[0.4em]"
      />
    </div>
  );
}
