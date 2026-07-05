"use client";

import * as React from "react";
import { Loader2Icon, RefreshCwIcon } from "lucide-react";

import { Button } from "@/components/ui/button";
import { BUILD_ID } from "@/lib/build-version";

/**
 * Force update on new deployments.
 *
 * The build id baked into this bundle (`BUILD_ID`) is fixed for the deploy the
 * user is running; `/version.json` always reflects the *latest* deploy. When
 * they differ, a non-dismissible modal blocks the app until the user taps
 * "Perbarui sekarang" — which clears caches, unregisters the service worker,
 * and reloads (showing a loading state). Polled on mount, every 60s, and on
 * tab focus/visibility so a new deploy is caught quickly.
 */
export function ForceUpdate() {
  const [needsUpdate, setNeedsUpdate] = React.useState(false);
  const [updating, setUpdating] = React.useState(false);

  const check = React.useCallback(async () => {
    try {
      const res = await fetch(`/version.json?cb=${Date.now()}`, {
        cache: "no-store",
      });
      if (!res.ok) return;
      const data = (await res.json()) as { buildId?: string };
      const latest = data?.buildId;
      // Only trigger when there's a real, different build id — never in dev
      // (placeholder "dev") or if the signal is missing.
      if (!latest || latest === "dev") return;
      if (latest !== BUILD_ID) setNeedsUpdate(true);
    } catch {
      // /version.json unreachable — ignore (no offline false positives)
    }
  }, []);

  React.useEffect(() => {
    void check();
    const interval = window.setInterval(check, 60_000);
    const onVisible = () => {
      if (document.visibilityState === "visible") void check();
    };
    document.addEventListener("visibilitychange", onVisible);
    window.addEventListener("focus", check);
    return () => {
      window.clearInterval(interval);
      document.removeEventListener("visibilitychange", onVisible);
      window.removeEventListener("focus", check);
    };
  }, [check]);

  async function applyUpdate() {
    setUpdating(true);
    try {
      // Drop any cached HTML/JS and the old service worker so the reload
      // fetches the new bundle instead of serving stale content.
      if ("caches" in window) {
        const keys = await caches.keys();
        await Promise.all(keys.map((k) => caches.delete(k)));
      }
      if ("serviceWorker" in navigator) {
        const regs = await navigator.serviceWorker.getRegistrations();
        await Promise.all(regs.map((r) => r.unregister()));
      }
    } catch {
      // best effort
    }
    window.location.reload();
  }

  if (!needsUpdate) return null;

  return (
    <div
      className="fixed inset-0 z-[100] grid place-items-center bg-background/80 p-4 backdrop-blur-sm"
      role="dialog"
      aria-modal="true"
      aria-label="Pembaruan aplikasi"
    >
      <div className="glass-strong w-full max-w-sm rounded-3xl p-6 text-center">
        <div className="mx-auto mb-3 grid size-14 place-items-center rounded-2xl bg-primary/15 text-primary">
          {updating ? (
            <Loader2Icon className="size-7 animate-spin" />
          ) : (
            <RefreshCwIcon className="size-7" />
          )}
        </div>
        <h2 className="font-heading text-lg font-semibold">
          {updating ? "Memperbarui…" : "Versi baru tersedia"}
        </h2>
        <p className="mt-1 text-sm text-muted-foreground">
          {updating
            ? "Mohon tunggu, aplikasi sedang diperbarui ke versi terbaru."
            : "Ada pembaruan aplikasi Sefine. Anda harus memperbarui untuk melanjutkan."}
        </p>
        {!updating && (
          <Button size="lg" className="mt-5 h-12 w-full" onClick={applyUpdate}>
            <RefreshCwIcon className="size-4" />
            Perbarui sekarang
          </Button>
        )}
      </div>
    </div>
  );
}
