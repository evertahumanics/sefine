"use client";

import * as React from "react";

import { formatNumber } from "@/lib/format";
import { cn } from "@/lib/utils";

/**
 * Form-friendly money input: formats with thousand separators as the user
 * types and submits the (formatted) value via its `name`, so it drops into any
 * FormData-based `<form action={...}>`. Server actions strip non-digits, so
 * "Rp 1.000.000" is read as 1000000.
 */
export function MoneyInput({
  name,
  defaultValue,
  placeholder = "0",
  className,
  prefix = "Rp",
  id,
  required,
}: {
  name: string;
  defaultValue?: number | string | null;
  placeholder?: string;
  className?: string;
  prefix?: string | null;
  id?: string;
  required?: boolean;
}) {
  const initial =
    defaultValue != null && String(defaultValue).trim() !== ""
      ? Number(String(defaultValue).replace(/\D/g, "")) || 0
      : 0;
  const [text, setText] = React.useState(initial ? formatNumber(initial) : "");

  return (
    <div className={cn("relative", className)}>
      {prefix && (
        <span className="pointer-events-none absolute top-1/2 left-3 -translate-y-1/2 text-sm font-medium text-muted-foreground">
          {prefix}
        </span>
      )}
      <input
        id={id}
        name={name}
        required={required}
        inputMode="numeric"
        placeholder={placeholder}
        value={text}
        onChange={(e) => {
          const digits = e.target.value.replace(/\D/g, "");
          setText(digits ? formatNumber(parseInt(digits, 10)) : "");
        }}
        className={cn(
          "h-11 w-full rounded-lg border border-input bg-transparent text-right text-base font-semibold tabular-nums outline-none transition focus-visible:border-ring focus-visible:ring-3 focus-visible:ring-ring/50",
          prefix && "pl-9 pr-3",
        )}
      />
    </div>
  );
}
