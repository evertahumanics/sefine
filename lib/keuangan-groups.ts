/**
 * Groups date-based keuangan items (bills/obligations, recurring incomes) by
 * YYYY-MM so each month gets its own collapsible header on the Keuangan page.
 *
 * A group defaults to **open** for the current month and any past month, and
 * **collapsed** for future months/years (so the upcoming schedule doesn't
 * dominate the screen). The user's per-group expand/collapse choice is
 * persisted by `CollapsibleGroup`, keyed off `MonthGroup.key`.
 */

/** Sentinel for items without a usable date — sorted last, open by default. */
export const UNDATED_KEY = "9999-99";

export type MonthGroup<T> = {
  /** `YYYY-MM` (or {@link UNDATED_KEY}). */
  key: string;
  /** Localised "Juli 2026" / "Tanpa tanggal". */
  label: string;
  items: T[];
};

/** Current month as `YYYY-MM` in the user's local time. */
export function currentYearMonth(now: Date = new Date()): string {
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, "0")}`;
}

/** "2026-07" → "Juli 2026"; {@link UNDATED_KEY} → "Tanpa tanggal". */
export function formatMonthYearLabel(ym: string): string {
  if (ym === UNDATED_KEY) return "Tanpa tanggal";
  const [y, m] = ym.split("-").map(Number);
  if (!y || !m) return ym;
  return new Intl.DateTimeFormat("id-ID", {
    month: "long",
    year: "numeric",
  }).format(new Date(y, m - 1, 1));
}

/** True for months strictly after the current month. */
export function isFutureMonth(ym: string, now: Date = new Date()): boolean {
  return ym !== UNDATED_KEY && ym > currentYearMonth(now);
}

/**
 * Default expanded state for a group: current/past months open, future months
 * collapsed, undated open.
 */
export function defaultGroupOpen(ym: string, now: Date = new Date()): boolean {
  if (ym === UNDATED_KEY) return true;
  return ym <= currentYearMonth(now);
}

/**
 * Group items by the YYYY-MM of their date, sorted chronologically (undated
 * last). Items within each group keep their original relative order.
 */
export function groupByMonthYear<T>(
  items: T[],
  getDate: (item: T) => string | null,
): MonthGroup<T>[] {
  const map = new Map<string, T[]>();
  for (const it of items) {
    const raw = getDate(it);
    const key = raw && raw.length >= 7 ? raw.slice(0, 7) : UNDATED_KEY;
    if (!map.has(key)) map.set(key, []);
    map.get(key)!.push(it);
  }
  return Array.from(map.entries())
    .sort(([a], [b]) => a.localeCompare(b))
    .map(([key, groupItems]) => ({
      key,
      label: formatMonthYearLabel(key),
      items: groupItems,
    }));
}
