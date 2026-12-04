"use client";

import * as React from "react";
import { ChevronDownIcon } from "lucide-react";

import { cn } from "@/lib/utils";

function readStored(key: string): boolean | null {
  if (typeof window === "undefined") return null;
  try {
    const raw = window.localStorage.getItem(key);
    if (raw === null) return null;
    return raw === "true";
  } catch {
    return null;
  }
}

/**
 * A collapsible section with a month/year header. The open state is persisted
 * per `storageKey` in localStorage so a user's choice survives reloads.
 *
 * SSR-safe: initial render is always open (deterministic, identical on server
 * and client), then resolves to the stored choice or `defaultOpen` after mount
 * — so a server/client timezone difference around a month boundary can't cause
 * a hydration mismatch.
 */
export function CollapsibleGroup({
  title,
  count,
  noun = "item",
  paid,
  total,
  defaultOpen,
  storageKey,
  forceOpen,
  children,
}: {
  title: string;
  count?: number;
  noun?: string;
  /** Pre-formatted paid amount — rendered green inside the progress pill. */
  paid?: string;
  /** Pre-formatted total amount — rendered muted inside the progress pill. */
  total?: string;
  defaultOpen: boolean;
  storageKey: string;
  /** When set, overrides the persisted/collapsed state — used to reveal all
   * groups while a search filter is active. */
  forceOpen?: boolean;
  children: React.ReactNode;
}) {
  const [open, setOpen] = React.useState(true);
  const controlled = forceOpen !== undefined;

  React.useEffect(() => {
    if (controlled) return;
    const stored = readStored(storageKey);
    setOpen(stored !== null ? stored : defaultOpen);
  }, [storageKey, defaultOpen, controlled]);

  const effectiveOpen = controlled ? forceOpen : open;

  const toggle = React.useCallback(() => {
    if (controlled) return;
    setOpen((prev) => {
      const next = !prev;
      try {
        window.localStorage.setItem(storageKey, next ? "true" : "false");
      } catch {
        // localStorage unavailable — keep in-memory only.
      }
      return next;
    });
  }, [storageKey, controlled]);

  return (
    <div className="space-y-2">
      <button
        type="button"
        onClick={toggle}
        aria-expanded={effectiveOpen}
        className="flex w-full items-center justify-between rounded-lg px-1 py-1 text-left transition hover:bg-muted/40"
      >
        <span className="flex items-center gap-2">
          <span className="text-sm font-semibold">{title}</span>
          {typeof count === "number" && (
            <span className="text-xs text-muted-foreground">
              {count} {noun}
            </span>
          )}
        </span>
        {(paid || total) && (
          <span className="ml-auto mr-1 rounded-full bg-emerald-500/10 px-2 py-0.5 text-[0.65rem] font-medium tabular-nums whitespace-nowrap">
            <span className="text-emerald-500">{paid}</span>
            <span className="text-muted-foreground"> / {total}</span>
          </span>
        )}
        <ChevronDownIcon
          className={cn(
            "size-4 shrink-0 text-muted-foreground transition-transform",
            effectiveOpen && "rotate-180",
          )}
        />
      </button>
      {effectiveOpen && <div className="space-y-2">{children}</div>}
    </div>
  );
}
