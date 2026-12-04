"use client";

import { useEffect } from "react";

import { hideNativeAd, isNativeApp, showNativeAd } from "@/lib/ads";

/**
 * Triggers the native ad slot (AdMob) on Android while this page is visible.
 * Hidden on web.
 *
 * The slot itself lives outside the WebView (a native ad is a real Android view
 * and cannot be interleaved into the page's DOM), so this only signals the app
 * to show or hide it — same pattern as <AdBanner>.
 */
export function AdNativeSlot() {
  useEffect(() => {
    if (isNativeApp()) showNativeAd();
    return () => {
      if (isNativeApp()) hideNativeAd();
    };
  }, []);
  return null;
}
