"use client";

import * as React from "react";
import { useRouter } from "next/navigation";
import { EyeIcon, EyeOffIcon, Loader2Icon } from "lucide-react";
import { toast } from "sonner";

import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { GlassCard } from "@/components/glass/glass-card";
import { createClient } from "@/utils/supabase/client";

/**
 * Change the account password while signed in. The active session authorises
 * `updateUser` directly — no current password needed; the logged-out recovery
 * flow at /reset-password covers the "can't sign in" case instead.
 */
export function PasswordSettings() {
  const router = useRouter();
  const supabase = React.useMemo(() => createClient(), []);

  const [next, setNext] = React.useState("");
  const [confirm, setConfirm] = React.useState("");
  const [show, setShow] = React.useState(false);
  const [loading, setLoading] = React.useState(false);

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    if (next.length < 6) {
      toast.error("Kata sandi baru minimal 6 karakter.");
      return;
    }
    if (next !== confirm) {
      toast.error("Konfirmasi kata sandi tidak cocok.");
      return;
    }

    setLoading(true);
    const { error } = await supabase.auth.updateUser({ password: next });
    setLoading(false);
    if (error) {
      toast.error(error.message);
      return;
    }
    toast.success("Kata sandi diperbarui.");
    setNext("");
    setConfirm("");
    router.refresh();
  }

  return (
    <GlassCard className="space-y-3 p-4">
      <div>
        <p className="text-sm font-medium">Ubah kata sandi</p>
        <p className="text-xs text-muted-foreground">
          Lupa kata sandi dan tidak bisa masuk? Gunakan &ldquo;Lupa kata
          sandi&rdquo; di halaman masuk.
        </p>
      </div>
      <form onSubmit={handleSubmit} className="space-y-3">
        <PasswordField
          id="pw-new"
          label="Kata sandi baru"
          value={next}
          onChange={setNext}
          show={show}
          onToggleShow={() => setShow((s) => !s)}
          autoComplete="new-password"
          placeholder="Minimal 6 karakter"
        />
        <PasswordField
          id="pw-confirm"
          label="Konfirmasi kata sandi baru"
          value={confirm}
          onChange={setConfirm}
          show={show}
          onToggleShow={() => setShow((s) => !s)}
          autoComplete="new-password"
        />
        <Button type="submit" size="lg" className="h-11 w-full" disabled={loading}>
          {loading && <Loader2Icon className="size-4 animate-spin" />}
          Simpan kata sandi baru
        </Button>
      </form>
    </GlassCard>
  );
}

function PasswordField({
  id,
  label,
  value,
  onChange,
  show,
  onToggleShow,
  autoComplete,
  placeholder,
}: {
  id: string;
  label: string;
  value: string;
  onChange: (v: string) => void;
  show: boolean;
  onToggleShow: () => void;
  autoComplete?: string;
  placeholder?: string;
}) {
  return (
    <div className="space-y-1.5">
      <Label htmlFor={id}>{label}</Label>
      <div className="relative">
        <Input
          id={id}
          type={show ? "text" : "password"}
          autoComplete={autoComplete}
          placeholder={placeholder}
          required
          className="h-11 pr-10"
          value={value}
          onChange={(e) => onChange(e.target.value)}
        />
        <button
          type="button"
          onClick={onToggleShow}
          className="absolute top-1/2 right-2 -translate-y-1/2 text-muted-foreground"
          aria-label={show ? "Sembunyikan sandi" : "Tampilkan sandi"}
        >
          {show ? <EyeOffIcon className="size-4" /> : <EyeIcon className="size-4" />}
        </button>
      </div>
    </div>
  );
}
