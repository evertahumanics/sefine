"use client";

import * as React from "react";
import { DeleteIcon, LoaderCircleIcon, LockIcon } from "lucide-react";
import { toast } from "sonner";

import { cn } from "@/lib/utils";
import { BrandMark } from "@/components/shell/top-bar";
import { verifyPasscode, requestPasscodeReset } from "@/app/actions/security";

const UNLOCKED_KEY = "sefine:app-unlocked";
const RESET_TOAST_COOKIE = "sefine_passcode_reset";

/**
 * Gates the (app) area behind a 6-digit PIN on first open. Once verified, an
 * "unlocked" marker in sessionStorage keeps it open for the tab session
 * (survives reloads, cleared when the tab/app closes → re-locks next open).
 *
 * When locked, ONLY the lock screen is rendered — the app shell (and its data)
 * is not mounted, so nothing sensitive is in the DOM.
 */
export function AppLock({
  hasPasscode,
  email,
  children,
}: {
  hasPasscode: boolean;
  email: string | null;
  children: React.ReactNode;
}) {
  const [unlocked, setUnlocked] = React.useState(!hasPasscode);

  React.useEffect(() => {
    if (hasPasscode && sessionStorage.getItem(UNLOCKED_KEY) === "1") {
      setUnlocked(true);
    }
  }, [hasPasscode]);

  React.useEffect(() => {
    if (unlocked) sessionStorage.setItem(UNLOCKED_KEY, "1");
  }, [unlocked]);

  // Toast once if the PIN was just cleared via "forgot passcode" recovery.
  React.useEffect(() => {
    if (typeof document === "undefined") return;
    if (document.cookie.includes(RESET_TOAST_COOKIE)) {
      document.cookie = `${RESET_TOAST_COOKIE}=; Max-Age=0; path=/`;
      toast.success("Passcode dinonaktifkan. Atur ulang di Pengaturan → Keamanan.");
    }
  }, []);

  if (!hasPasscode || unlocked) return <>{children}</>;
  return <LockScreen email={email} onUnlock={() => setUnlocked(true)} />;
}

function LockScreen({
  email,
  onUnlock,
}: {
  email: string | null;
  onUnlock: () => void;
}) {
  const [pin, setPin] = React.useState("");
  const [checking, setChecking] = React.useState(false);
  const [error, setError] = React.useState(false);
  const [shake, setShake] = React.useState(0);

  async function submit(value: string) {
    setChecking(true);
    setError(false);
    const ok = await verifyPasscode(value);
    if (ok) {
      onUnlock();
      return;
    }
    setChecking(false);
    setError(true);
    setShake((s) => s + 1);
    window.setTimeout(() => {
      setPin("");
      setError(false);
    }, 650);
  }

  // Auto-submit as soon as 6 digits are entered.
  React.useEffect(() => {
    if (pin.length === 6 && !checking) void submit(pin);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [pin, checking]);

  const press = (d: string) => {
    if (checking) return;
    setError(false);
    setPin((p) => (p.length >= 6 ? p : p + d));
  };
  const del = () => {
    if (checking) return;
    setError(false);
    setPin((p) => p.slice(0, -1));
  };

  return (
    <div className="fixed inset-0 z-50 flex flex-col items-center justify-center bg-background px-6 pt-[max(2rem,env(safe-area-inset-top))] pb-[max(2rem,env(safe-area-inset-bottom))]">
      <div className="flex flex-col items-center gap-3">
        <BrandMark className="size-12 rounded-2xl text-lg" />
        <div className="grid size-12 place-items-center rounded-full bg-primary/10 text-primary">
          <LockIcon className="size-6" />
        </div>
        <h1 className="font-heading text-xl font-semibold">Masukkan PIN</h1>
        <p className="text-xs text-muted-foreground">
          {email ?? "Buka kunci Sefine"}
        </p>
      </div>

      {/* 6 dots */}
      <div
        key={shake}
        className="mt-8 flex gap-3.5"
        style={shake > 0 ? { animation: "sefine-shake 0.4s ease" } : undefined}
      >
        {Array.from({ length: 6 }).map((_, i) => {
          const filled = i < pin.length;
          return (
            <span
              key={i}
              className={cn(
                "size-3.5 rounded-full border-2 transition-colors",
                error
                  ? "border-rose-500 bg-rose-500"
                  : filled
                    ? "border-primary bg-primary"
                    : "border-muted-foreground/40 bg-transparent",
              )}
            />
          );
        })}
      </div>

      {/* keypad */}
      <div className="glass-strong mt-10 grid w-full max-w-xs grid-cols-3 gap-2 rounded-3xl p-3">
        {["1", "2", "3", "4", "5", "6", "7", "8", "9"].map((d) => (
          <KeypadButton key={d} disabled={checking} onClick={() => press(d)}>
            {d}
          </KeypadButton>
        ))}
        <span className="h-16" />
        <KeypadButton key="0" disabled={checking} onClick={() => press("0")}>
          0
        </KeypadButton>
        <KeypadButton
          aria-label="Hapus"
          disabled={checking || pin.length === 0}
          onClick={del}
        >
          <DeleteIcon className="size-5" />
        </KeypadButton>
      </div>

      {checking ? (
        <div className="mt-7 flex items-center gap-2 text-sm text-muted-foreground">
          <LoaderCircleIcon className="size-4 animate-spin" />
          Memeriksa…
        </div>
      ) : (
        <button
          type="button"
          onClick={() => void requestPasscodeReset()}
          className="mt-7 text-sm text-muted-foreground transition hover:text-foreground"
        >
          Lupa passcode?
        </button>
      )}
    </div>
  );
}

function KeypadButton({
  children,
  onClick,
  disabled,
  ...rest
}: {
  children: React.ReactNode;
  onClick: () => void;
  disabled?: boolean;
} & React.ButtonHTMLAttributes<HTMLButtonElement>) {
  return (
    <button
      type="button"
      onClick={onClick}
      disabled={disabled}
      className="grid h-16 place-items-center rounded-2xl text-2xl font-semibold transition active:scale-95 disabled:opacity-40"
      {...rest}
    >
      {children}
    </button>
  );
}
