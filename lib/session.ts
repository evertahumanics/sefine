import "server-only";
import { cache } from "react";
import { cookies } from "next/headers";
import { redirect } from "next/navigation";

import { createClient } from "@/utils/supabase/server";
import type { Role } from "@/lib/rbac/permissions";

export type Membership = {
  id: string;
  organization_id: string;
  role: Role;
  organization: {
    id: string;
    name: string;
    slug: string;
    base_currency: string;
    invite_code: string;
  };
};

export type SessionContext = {
  userId: string | null;
  email: string | null;
  profile: Record<string, unknown> | null;
  activeOrgId: string | null;
  memberships: Membership[];
  isSuperAdmin: boolean;
  /** Whether the user has an app-lock passcode set (profile.passcode_hash). */
  hasPasscode: boolean;
  /**
   * True when a passcode reset was requested (passcode_reset_at) within the
   * last 10 minutes AND the user hasn't re-confirmed it since. A fresh sign-in
   * during this window authorises clearing the PIN — see consumePasscodeReset.
   */
  passcodeResetPending: boolean;
};

/** Recovery window for "forgot passcode" (request → fresh sign-in → clear). */
const PASSCODE_RESET_WINDOW_MS = 10 * 60 * 1000;

/** Derive passcode flags from a profile row. */
function passcodeFlags(profile: Record<string, unknown> | null) {
  const hasPasscode = Boolean(profile?.passcode_hash);
  const resetAt = profile?.passcode_reset_at;
  const resetMs = resetAt ? Date.parse(String(resetAt)) : NaN;
  const passcodeResetPending =
    hasPasscode &&
    Number.isFinite(resetMs) &&
    Date.now() - resetMs < PASSCODE_RESET_WINDOW_MS;
  return { hasPasscode, passcodeResetPending };
}

/**
 * Resolves the current user, their profile, memberships, and active org.
 * Safe to call anywhere server-side; returns nulls when not authenticated or
 * when the DB schema is not yet provisioned.
 *
 * Wrapped in React `cache()` so that when both the layout and the page (and
 * any nested component) call requireActiveOrg()/requireUser() in the same
 * request, the underlying getUser() + profile + memberships queries run ONCE
 * instead of duplicating across each caller.
 */
export const getSessionContext = cache(async (): Promise<SessionContext> => {
  const supabase = await createClient();
  const {
    data: { user },
  } = await supabase.auth.getUser();

  if (!user) {
    return {
      userId: null,
      email: null,
      profile: null,
      activeOrgId: null,
      memberships: [],
      isSuperAdmin: false,
      hasPasscode: false,
      passcodeResetPending: false,
    };
  }

  const [{ data: profile }, { data: memberships, error }] = await Promise.all([
    supabase.from("profiles").select("*").eq("id", user.id).maybeSingle(),
    supabase
      .from("organization_members")
      .select(
        "id, organization_id, role, organization:organizations(id, name, slug, base_currency, invite_code)",
      )
      .eq("user_id", user.id),
  ]);

  if (error) {
    // Schema not provisioned yet — treat as having no orgs.
    return {
      userId: user.id,
      email: user.email ?? null,
      profile,
      activeOrgId: null,
      memberships: [],
      isSuperAdmin: Boolean(profile?.is_super_admin),
      ...passcodeFlags(profile),
    };
  }

  const list = (memberships ?? []) as unknown as Membership[];
  const activeOrgId =
    (profile?.active_organization_id as string | undefined) ??
    list[0]?.organization_id ??
    null;

  return {
    userId: user.id,
    email: user.email ?? null,
    profile,
    activeOrgId,
    memberships: list,
    isSuperAdmin: Boolean(profile?.is_super_admin),
    ...passcodeFlags(profile),
  };
});

/** Requires an authenticated user; redirects to /login otherwise. */
export async function requireUser(): Promise<SessionContext> {
  const ctx = await getSessionContext();
  if (!ctx.userId) redirect("/login");
  return ctx;
}

/** Requires the user to have an active organization; redirects to /welcome. */
export async function requireActiveOrg(): Promise<SessionContext> {
  const ctx = await requireUser();
  if (!ctx.activeOrgId) redirect("/welcome");
  return ctx;
}

export function activeMembership(ctx: SessionContext): Membership | undefined {
  return ctx.memberships.find((m) => m.organization_id === ctx.activeOrgId);
}

/**
 * If a passcode reset was requested within the recovery window, clear the PIN
 * (a fresh sign-in proves email ownership) and return an updated context with
 * hasPasscode=false. No-op otherwise. Call once at the (app) layout entry.
 */
export async function consumePasscodeReset(
  ctx: SessionContext,
): Promise<SessionContext> {
  if (!ctx.userId || !ctx.passcodeResetPending) return ctx;
  const supabase = await createClient();
  await supabase.rpc("set_passcode", { p_passcode: null });
  // Flash a one-time cookie so the client can toast that the PIN was cleared.
  try {
    const c = await cookies();
    c.set("sefine_passcode_reset", "1", {
      path: "/",
      maxAge: 120,
      httpOnly: false,
      sameSite: "lax",
    });
  } catch {
    // cookies() unavailable in this context — non-fatal.
  }
  return { ...ctx, hasPasscode: false, passcodeResetPending: false };
}
