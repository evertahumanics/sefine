/**
 * Bridge to native Android AdMob (via window.Android JS interface).
 * No-op on regular web browsers.
 */

declare global {
  interface Window {
    Android?: {
      isNativeApp: () => boolean;
      showInterstitial: () => void;
      showTopBanner: () => void;
      hideTopBanner: () => void;
      showNativeAd: () => void;
      hideNativeAd: () => void;
      reload: () => void;
    };
  }
}

export function isNativeApp(): boolean {
  if (typeof window === "undefined") return false;
  return window.Android?.isNativeApp?.() ?? false;
}

export function showInterstitial(): void {
  try {
    window.Android?.showInterstitial?.();
  } catch {
    /* no-op on web */
  }
}

export function showTopBanner(): void {
  try {
    window.Android?.showTopBanner?.();
  } catch {
    /* no-op on web */
  }
}

export function hideTopBanner(): void {
  try {
    window.Android?.hideTopBanner?.();
  } catch {
    /* no-op on web */
  }
}

export function showNativeAd(): void {
  try {
    window.Android?.showNativeAd?.();
  } catch {
    /* no-op on web */
  }
}

export function hideNativeAd(): void {
  try {
    window.Android?.hideNativeAd?.();
  } catch {
    /* no-op on web */
  }
}

/** Reloads the app in the native WebView (used by the offline page). */
export function reload(): void {
  try {
    window.Android?.reload?.();
  } catch {
    /* no-op on web */
  }
}
