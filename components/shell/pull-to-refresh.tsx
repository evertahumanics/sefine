"use client";

import * as React from "react";
import { useRouter } from "next/navigation";
import { ArrowDownIcon, LoaderCircleIcon } from "lucide-react";

/**
 * Pull-to-refresh: drag the screen down from the very top to reload the
 * current route's server data. Mirrors the `router.refresh()` approach used
 * by `LiveRefresh` so client state (open sheets, scroll position) is kept
 * instead of doing a hard `window.location.reload()`.
 *
 * Touch-only — desktops keep their normal behaviour. The native
 * browser pull-to-refresh is suppressed via `overscroll-behavior-y` in
 * globals.css so it doesn't fire a full reload on top of ours.
 */
const TRIGGER = 72; // px the user must pull before a release refreshes
const MAX_PULL = 120; // rubber-band clamp
const REFRESH_HEIGHT = 44; // resting height of the indicator while loading
const REFRESH_MS = 800; // minimum spinner visibility (router.refresh is fire-and-forget)

export function PullToRefresh({ children }: { children: React.ReactNode }) {
  const router = useRouter();
  const containerRef = React.useRef<HTMLDivElement>(null);

  const [pull, setPull] = React.useState(0);
  const [pulling, setPulling] = React.useState(false);
  const [refreshing, setRefreshing] = React.useState(false);

  // Refs so the native (non-passive) touch handlers always read fresh values
  // without rebinding listeners on every animation frame.
  const pullRef = React.useRef(0);
  const refreshingRef = React.useRef(false);
  const startYRef = React.useRef<number | null>(null);
  const trackingRef = React.useRef(false);

  const atTop = () =>
    (window.scrollY ?? 0) <= 0 ||
    (document.documentElement.scrollTop ?? 0) <= 0;

  const trigger = React.useCallback(() => {
    refreshingRef.current = true;
    setRefreshing(true);
    setPulling(false);
    setPull(REFRESH_HEIGHT);
    router.refresh();
    window.setTimeout(() => {
      refreshingRef.current = false;
      setRefreshing(false);
      setPull(0);
    }, REFRESH_MS);
  }, [router]);

  React.useEffect(() => {
    // Only wire up on touch-primary devices; a mouse can't "drag the page".
    if (!window.matchMedia("(pointer: coarse)").matches) return;
    const el = containerRef.current;
    if (!el) return;

    const onTouchStart = (e: TouchEvent) => {
      if (refreshingRef.current) return;
      startYRef.current = atTop() ? e.touches[0].clientY : null;
      trackingRef.current = false;
    };

    const onTouchMove = (e: TouchEvent) => {
      if (startYRef.current === null || refreshingRef.current) return;
      const dy = e.touches[0].clientY - startYRef.current;
      if (dy <= 0) {
        if (trackingRef.current) {
          trackingRef.current = false;
          setPulling(false);
          pullRef.current = 0;
          setPull(0);
        }
        return;
      }
      if (!atTop()) return; // user scrolled away from the top mid-gesture
      trackingRef.current = true;
      setPulling(true);
      const damped = Math.min(MAX_PULL, dy * 0.5); // rubber-band resistance
      pullRef.current = damped;
      setPull(damped);
      e.preventDefault(); // block native overscroll / pull-to-refresh
    };

    const onTouchEnd = () => {
      const active = trackingRef.current;
      startYRef.current = null;
      trackingRef.current = false;
      setPulling(false);
      if (!active) return;
      if (pullRef.current >= TRIGGER) {
        trigger();
      } else {
        pullRef.current = 0;
        setPull(0);
      }
    };

    el.addEventListener("touchstart", onTouchStart, { passive: true });
    el.addEventListener("touchmove", onTouchMove, { passive: false });
    el.addEventListener("touchend", onTouchEnd, { passive: true });
    el.addEventListener("touchcancel", onTouchEnd, { passive: true });
    return () => {
      el.removeEventListener("touchstart", onTouchStart);
      el.removeEventListener("touchmove", onTouchMove);
      el.removeEventListener("touchend", onTouchEnd);
      el.removeEventListener("touchcancel", onTouchEnd);
    };
  }, [trigger]);

  const progress = Math.min(1, pull / TRIGGER);
  const reached = progress >= 1;

  return (
    <div ref={containerRef} className="relative">
      {/* Indicator — sits above the page, revealed as content is pulled down */}
      <div
        aria-hidden
        className="pointer-events-none absolute left-1/2 top-0 z-30"
        style={{
          transform: `translate(-50%, ${Math.max(0, pull - 24)}px)`,
          opacity: refreshing ? 1 : Math.max(0, Math.min(1, (pull - 8) / 32)),
        }}
      >
        <div className="glass-strong grid size-9 place-items-center rounded-full text-primary shadow-sm">
          {refreshing ? (
            <LoaderCircleIcon className="size-5 animate-spin" />
          ) : (
            <ArrowDownIcon
              className="size-5 transition-transform duration-200"
              style={{ transform: reached ? "rotate(180deg)" : "rotate(0deg)" }}
            />
          )}
        </div>
      </div>

      {/* Content — rubber-bands down with the gesture */}
      <div
        className="will-change-transform"
        style={{
          transform: `translateY(${pull}px)`,
          transition: pulling ? "none" : "transform 0.25s ease",
        }}
      >
        {children}
      </div>
    </div>
  );
}
