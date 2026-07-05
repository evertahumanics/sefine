// Tests the configured WhatsApp provider by sending a probe message.
// Super admin only. Target = body.target, falling back to the caller's verified
// WhatsApp number. Returns ok + provider, or an error hint (detail in logs).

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

    const { data: prof } = await supabase
      .from("profiles")
      .select("is_super_admin")
      .eq("id", user.id)
      .maybeSingle();
    if (!prof?.is_super_admin) return json({ error: "forbidden" }, 403);

    // Resolve target: explicit > the caller's verified WA number.
    const body = await req.json().catch(() => ({})) as { target?: string };
    let target = String(body?.target ?? "").trim();
    if (!target) {
      const { data: link } = await supabase
        .from("whatsapp_links")
        .select("phone_number")
        .eq("user_id", user.id)
        .eq("status", "verified")
        .maybeSingle();
      target = link?.phone_number ?? "";
    }
    if (!target) {
      return json({
        ok: false,
        error: "Belum ada nomor tujuan. Hubungkan WhatsApp Anda di kartu di atas, atau ketik nomor tujuan tes.",
      });
    }
    const to = normalizePhone(target);

    const wa = await getWaConfig(supabase);
    if (!wa) {
      return json({
        ok: false,
        error: "WhatsApp belum dikonfigurasi. Isi provider + token, lalu Simpan dulu.",
      });
    }

    const provider = getWaProvider(wa.provider);
    const ok = await provider.send(
      to,
      `✅ Tes koneksi WhatsApp Sefine berhasil.\nProvider: ${wa.provider}`,
      wa,
    );

    if (!ok) {
      return json({
        ok: false,
        error: "Gagal mengirim. Cek `supabase functions logs wa-test` untuk detail (mis. token invalid, nomor/device salah).",
      });
    }
    return json({ ok: true, provider: wa.provider, target: to });
  } catch (e) {
    // Return a CORS-headered JSON error instead of a raw 500 (which browsers
    // misreport as a CORS failure).
    return json(
      { ok: false, error: e instanceof Error ? e.message : String(e) },
      500,
    );
  }
});
