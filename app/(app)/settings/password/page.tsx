import type { Metadata } from "next";

import { requireActiveOrg } from "@/lib/session";
import { PasswordSettings } from "@/components/settings/password-settings";

export const metadata: Metadata = { title: "Kata sandi" };

export default async function PasswordPage() {
  await requireActiveOrg();
  return <PasswordSettings />;
}
