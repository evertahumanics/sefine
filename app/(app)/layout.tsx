import type { Metadata } from "next";

import { MobileShell } from "@/components/shell/mobile-shell";
import { AppLock } from "@/components/shell/app-lock";
import { consumePasscodeReset, requireActiveOrg } from "@/lib/session";

export const metadata: Metadata = {
  title: "Beranda",
};

export default async function AppLayout({
  children,
}: {
  children: React.ReactNode;
}) {
  const ctx = await consumePasscodeReset(await requireActiveOrg());
  const active = ctx.memberships.find(
    (m) => m.organization_id === ctx.activeOrgId,
  );

  return (
    <AppLock hasPasscode={ctx.hasPasscode} email={ctx.email}>
      <MobileShell
        activeOrgId={ctx.activeOrgId!}
        activeOrg={active?.organization ?? null}
        memberships={ctx.memberships}
      >
        {children}
      </MobileShell>
    </AppLock>
  );
}
