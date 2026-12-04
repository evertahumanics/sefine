"use client";

import * as React from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { EyeIcon, EyeOffIcon, Loader2Icon } from "lucide-react";
import { toast } from "sonner";

import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { GlassCard } from "@/components/glass/glass-card";
import { createClient } from "@/utils/supabase/client";

/**
 * Password recovery, in two stages.
 *
 * Stage depends on whether a recovery session exists:
 *  - no session  → ask for the email and send the link
 *  - session     → a new password may be set (`updateUser` needs it)
 *
 * The link must be opened in the browser that requested it. Supabase uses
 * PKCE, so the code carries a verifier stored in this browser; opening it on
 * another device cannot work. The Android app covers that case with the
 * 6-digit code instead.
 */
type Stage = "checking" | "request" | "update";

export default function ResetPasswordPage() {
  const router = useRouter();
  const supabase = React.useMemo(() => createClient(), []);

  const [stage, setStage] = React.useState<Stage>("checking");
  const [email, setEmail] = React.useState("");
  const [sent, setSent] = React.useState(false);
  const [password, setPassword] = React.useState("");
  const [showPassword, setShowPassword] = React.useState(false);
  const [loading, setLoading] = React.useState(false);

  React.useEffect(() => {
    let active = true;

    supabase.auth.getSession().then(({ data }) => {
      if (active) setStage(data.session ? "update" : "request");
    });

    // A recovery link goes through /callback, which exchanges the code before
    // landing here — so the session can also appear just after mount.
    const { data } = supabase.auth.onAuthStateChange((_event, session) => {
      if (active && session) setStage("update");
    });

    return () => {
      active = false;
      data.subscription.unsubscribe();
    };
  }, [supabase]);

  async function handleRequest(e: React.FormEvent) {
    e.preventDefault();
    setLoading(true);
    const { error } = await supabase.auth.resetPasswordForEmail(email, {
      redirectTo: `${window.location.origin}/callback?next=/reset-password`,
    });
    setLoading(false);
    if (error) {
      toast.error(error.message);
      return;
    }
    setSent(true);
  }

  async function handleUpdate(e: React.FormEvent) {
    e.preventDefault();
    if (password.length < 6) {
      toast.error("Kata sandi minimal 6 karakter.");
      return;
    }
    setLoading(true);
    const { error } = await supabase.auth.updateUser({ password });
    setLoading(false);
    if (error) {
      toast.error(error.message);
      return;
    }
    toast.success("Kata sandi diperbarui.");
    router.push("/");
    router.refresh();
  }

  if (stage === "checking") {
    return (
      <GlassCard variant="strong" className="p-6">
        <div className="flex justify-center py-6">
          <Loader2Icon className="size-5 animate-spin text-muted-foreground" />
        </div>
      </GlassCard>
    );
  }

  if (stage === "update") {
    return (
      <GlassCard variant="strong" className="p-6">
        <div className="mb-5">
          <h2 className="font-heading text-lg font-semibold">Kata sandi baru</h2>
          <p className="text-sm text-muted-foreground">
            Masukkan kata sandi baru untuk akun Anda.
          </p>
        </div>

        <form onSubmit={handleUpdate} className="space-y-3">
          <div className="space-y-1.5">
            <Label htmlFor="password">Kata sandi baru</Label>
            <div className="relative">
              <Input
                id="password"
                type={showPassword ? "text" : "password"}
                autoComplete="new-password"
                placeholder="Minimal 6 karakter"
                required
                className="h-11 pr-10"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
              />
              <button
                type="button"
                onClick={() => setShowPassword((s) => !s)}
                className="absolute top-1/2 right-2 -translate-y-1/2 text-muted-foreground"
                aria-label={
                  showPassword ? "Sembunyikan sandi" : "Tampilkan sandi"
                }
              >
                {showPassword ? (
                  <EyeOffIcon className="size-4" />
                ) : (
                  <EyeIcon className="size-4" />
                )}
              </button>
            </div>
          </div>

          <Button type="submit" size="lg" className="h-11 w-full" disabled={loading}>
            {loading && <Loader2Icon className="size-4 animate-spin" />}
            Simpan kata sandi baru
          </Button>
        </form>
      </GlassCard>
    );
  }

  return (
    <GlassCard variant="strong" className="p-6">
      <div className="mb-5">
        <h2 className="font-heading text-lg font-semibold">Lupa kata sandi</h2>
        <p className="text-sm text-muted-foreground">
          {sent
            ? "Kami mengirim tautan dan kode ke email Anda. Buka di peramban ini, atau pakai kodenya di aplikasi."
            : "Masukkan email Anda. Kami akan mengirim tautan untuk mengatur ulang kata sandi."}
        </p>
      </div>

      <form onSubmit={handleRequest} className="space-y-3">
        <div className="space-y-1.5">
          <Label htmlFor="email">Email</Label>
          <Input
            id="email"
            type="email"
            inputMode="email"
            autoComplete="email"
            placeholder="kamu@email.com"
            required
            className="h-11"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            disabled={sent}
          />
        </div>

        <Button type="submit" size="lg" className="h-11 w-full" disabled={loading || sent}>
          {loading && <Loader2Icon className="size-4 animate-spin" />}
          Kirim tautan
        </Button>
      </form>

      <p className="mt-5 text-center text-sm text-muted-foreground">
        Ingat kata sandi Anda?{" "}
        <Link href="/login" className="font-medium text-primary hover:underline">
          Masuk
        </Link>
      </p>
    </GlassCard>
  );
}
