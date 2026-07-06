"use client";

import * as React from "react";
import { EyeIcon, EyeOffIcon } from "lucide-react";

import { Button } from "@/components/ui/button";
import { cn } from "@/lib/utils";

/**
 * Privacy toggle for amounts on the home dashboard. An eye icon flips a
 * "hidden" flag (persisted to localStorage) that <Secret> reads via context to
 * mask monetary values as "••••••" — like a banking app's hide-balance. When no
 * provider is present (e.g. the /transactions page) everything stays visible.
 */

type SecretCtx = { hidden: boolean; toggle: () => void };
const SecretContext = React.createContext<SecretCtx>({
  hidden: false,
  toggle: () => {},
});

const STORAGE_KEY = "sefine:hideAmounts";

export function SecretProvider({ children }: { children: React.ReactNode }) {
  const [hidden, setHidden] = React.useState(false);
  React.useEffect(() => {
    try {
      if (localStorage.getItem(STORAGE_KEY) === "1") setHidden(true);
    } catch {
      /* ignore */
    }
  }, []);
  const toggle = React.useCallback(() => {
    setHidden((h) => {
      const next = !h;
      try {
        localStorage.setItem(STORAGE_KEY, next ? "1" : "0");
      } catch {
        /* ignore */
      }
      return next;
    });
  }, []);
  return (
    <SecretContext.Provider value={{ hidden, toggle }}>
      {children}
    </SecretContext.Provider>
  );
}

export const useSecret = () => React.useContext(SecretContext);

export function SecretToggle({ className }: { className?: string }) {
  const { hidden, toggle } = useSecret();
  return (
    <Button
      variant="ghost"
      size="icon-sm"
      className={className}
      aria-label={hidden ? "Tampilkan nominal" : "Sembunyikan nominal"}
      aria-pressed={hidden}
      onClick={toggle}
    >
      {hidden ? <EyeOffIcon className="size-4" /> : <EyeIcon className="size-4" />}
    </Button>
  );
}

/** Renders `value`, or "••••••" while the privacy toggle is on. */
export function Secret({ value, className }: { value: string; className?: string }) {
  const { hidden } = useSecret();
  return (
    <span className={cn("tabular-nums", className)}>
      {hidden ? "••••••" : value}
    </span>
  );
}
