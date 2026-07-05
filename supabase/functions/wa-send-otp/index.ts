// Delivers a WhatsApp OTP to a phone number via the configured provider.
// Authenticated (logged-in user). The code is generated+stored by the server
// action via request_wa_verification; this function only sends it. Delivery is
// gated to a pending link the caller owns, so it can't be abused to spam.

import { serviceClient } from "../_shared/supabase.ts";
import { getWaConfig, getWaProvider, normalizePhone } from "../_shared/whatsapp.ts";

// deno-lint-ignore no-explicit-any
const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};
// deno-lint-ignore no-explicit-any
function json(body: any, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "Content-Type": "application/json", ...corsHeaders },
  });
}

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders });
  }
  if (req.method !== "POST") return json({ error: "method not allowed" }, 405);

  try {
    const auth = req.headers.get("Authorization") ?? "";
    if (!auth.startsWith("Bearer ")) return json({ error: "unauthorized" }, 401);

    const supabase = serviceClient();
    const { data: ud } = await supabase.auth.getUser(auth.slice(7));
    const user = ud.user;
    if (!user) return json({ error: "unauthorized" }, 401);

    const body = await req.json().catch(() => ({})) as { to?: string; code?: string };
    const to = normalizePhone(String(body?.to ?? ""));
    const code = String(body?.code ?? "").trim();
    if (!to || !code) return json({ ok: false, error: "Nomor dan kode wajib." });

    // Abuse guard: only deliver for a pending link this caller owns.
    const { data: pending } = await supabase
      .from("whatsapp_links")
      .select("id")
      .eq("user_id", user.id)
      .eq("phone_number", to)
      .eq("status", "pending")
      .maybeSingle();
    if (!pending) {
      return json({ ok: false, error: "Nomor ini tidak dalam proses penghubungan. Minta kode ulang." });
    }

    const wa = await getWaConfig(supabase);
    if (!wa) {
      return json({ ok: false, error: "WhatsApp belum dikonfigurasi admin platform." });
    }

    const provider = getWaProvider(wa.provider);
    const ok = await provider.send(
      to,
      `Kode verifikasi Sefine Anda: ${code}\n\nJangan bagikan kode ini ke siapa pun. Berlaku 10 menit.`,
      wa,
    );
    if (!ok) {
      return json({
        ok: false,
        error: "Gagal mengirim kode. Cek `supabase functions logs wa-send-otp`.",
      });
    }
    return json({ ok: true });
  } catch (e) {
    return json({ ok: false, error: e instanceof Error ? e.message : String(e) }, 500);
  }
});
