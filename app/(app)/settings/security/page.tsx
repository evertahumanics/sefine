import type { Metadata } from "next";

import { requireActiveOrg } from "@/lib/session";
import { PasscodeSettings } from "@/components/settings/passcode-settings";

export const metadata: Metadata = { title: "Keamanan" };

export default async function SecurityPage() {
  const ctx = await requireActiveOrg();
  return (
    <div className="space-y-4">
      <h1 className="font-heading text-xl font-semibold">Keamanan</h1>

      <PasscodeSettings hasPasscode={ctx.hasPasscode} />

      <p className="px-1 text-xs text-muted-foreground">
        Passcode hanya diminta saat app pertama dibuka. Lupa PIN? Ketuk
        &ldquo;Lupa passcode&rdquo; di layar kunci — Anda akan keluar lalu masuk
        lagi (membuktikan kepemilikan email) untuk mereset.
      </p>
    </div>
  );
}
