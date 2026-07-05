"use server";

import { revalidatePath } from "next/cache";
import { redirect } from "next/navigation";

import { createClient } from "@/utils/supabase/server";
import { getSessionContext } from "@/lib/session";

type Result = { error?: string; ok?: boolean };

function friendly(message: string): string {
  return message.replace(/^ERROR:\s*/i, "").trim();
}

const isSixDigits = (v: string) => /^\d{6}$/.test(v);

/**
 * Enable or change the app-lock passcode. Requires the current PIN when one is
 * already set. Fields: `current` (optional), `passcode`, `confirm`.
 */
export async function setPasscode(
  _prev: Result,
  formData: FormData,
): Promise<Result> {
  const ctx = await getSessionContext();
  if (!ctx.userId) return { error: "Wajib login." };
  const supabase = await createClient();

  const current = String(formData.get("current") ?? "").trim();
  const passcode = String(formData.get("passcode") ?? "").trim();
  const confirm = String(formData.get("confirm") ?? "").trim();

  if (ctx.hasPasscode) {
    const { data: ok } = await supabase.rpc("verify_passcode", {
      p_passcode: current,
    });
    if (!ok) return { error: "PIN saat ini salah." };
  }
  if (!isSixDigits(passcode)) return { error: "PIN baru harus 6 digit angka." };
  if (passcode !== confirm) return { error: "Konfirmasi PIN tidak cocok." };

  const { error } = await supabase.rpc("set_passcode", { p_passcode: passcode });
  if (error) return { error: friendly(error.message) };
  revalidatePath("/settings/security", "page");
  return { ok: true };
}

/** Disable the passcode. Field: `current` (must match). */
export async function disablePasscode(
  _prev: Result,
  formData: FormData,
): Promise<Result> {
  const ctx = await getSessionContext();
  if (!ctx.userId) return { error: "Wajib login." };
  const supabase = await createClient();

  const current = String(formData.get("current") ?? "").trim();
  const { data: ok } = await supabase.rpc("verify_passcode", {
    p_passcode: current,
  });
  if (!ok) return { error: "PIN saat ini salah." };

  const { error } = await supabase.rpc("set_passcode", { p_passcode: null });
  if (error) return { error: friendly(error.message) };
  revalidatePath("/settings/security", "page");
  return { ok: true };
}

/** Verify a PIN — used by the lock screen. Returns true on match. */
export async function verifyPasscode(pin: string): Promise<boolean> {
  const ctx = await getSessionContext();
  if (!ctx.userId) return false;
  const supabase = await createClient();
  const { data: ok } = await supabase.rpc("verify_passcode", {
    p_passcode: pin,
  });
  return Boolean(ok);
}

/**
 * "Forgot passcode": stamp a reset request then sign out. A fresh sign-in
 * within the recovery window clears the PIN (see consumePasscodeReset).
 */
export async function requestPasscodeReset(): Promise<void> {
  const ctx = await getSessionContext();
  const supabase = await createClient();
  if (ctx.userId) {
    await supabase.rpc("request_passcode_reset");
  }
  await supabase.auth.signOut();
  redirect("/login");
}
