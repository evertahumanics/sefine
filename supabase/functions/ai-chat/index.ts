// Web chat AI endpoint. Authenticates via the caller's access token, runs the
// agent (auto-confirm mutations), logs usage, persists the turn, returns reply.

import { serviceClient } from "../_shared/supabase.ts";
import { runAgent } from "../_shared/ai/agent.ts";
import { getPlatformConfig, getProvider } from "../_shared/ai/factory.ts";
import {
  getBalances,
  getExpenseEstimate,
  getIncomeEstimate,
  getSpendingSummary,
  getUpcomingBills,
} from "../_shared/ai/tools.ts";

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

  const auth = req.headers.get("Authorization") ?? "";
  if (!auth.startsWith("Bearer ")) return json({ error: "unauthorized" }, 401);
  const token = auth.slice(7);

  const supabase = serviceClient();
  const { data: userData } = await supabase.auth.getUser(token);
  const user = userData.user;
  if (!user) return json({ error: "unauthorized" }, 401);

  let body: { message?: string; conversation_id?: string };
  try {
    body = await req.json();
  } catch {
    return json({ error: "invalid body" }, 400);
  }
  const message = String(body?.message ?? "").trim();
  if (!message) return json({ error: "empty message" }, 400);

  const { data: profile } = await supabase
    .from("profiles")
    .select("active_organization_id, default_currency")
    .eq("id", user.id)
    .maybeSingle();
  const orgId = profile?.active_organization_id as string | undefined;
  if (!orgId) return json({ error: "no_active_org" }, 400);

  const active = await getPlatformConfig(supabase);
  if (!active) return json({ error: "ai_not_configured" }, 503);

  // resolve or create the chat conversation
  let conversationId = body.conversation_id || null;
  if (!conversationId) {
    const { data: conv } = await supabase
      .from("ai_conversations")
      .insert({ organization_id: orgId, user_id: user.id, channel: "web", title: message.slice(0, 48) })
      .select("id")
      .single();
    conversationId = conv?.id ?? null;
  }

  const currency = profile?.default_currency ?? "IDR";
  const [b, s, bills, inc, exp] = await Promise.all([
    getBalances(supabase, orgId, {}),
    getSpendingSummary(supabase, orgId, {}),
    getUpcomingBills(supabase, orgId, { days: 7 }),
    getIncomeEstimate(supabase, orgId, {}),
    getExpenseEstimate(supabase, orgId, {}),
  ]);
  const ctxBal = JSON.parse(b);
  const ctxSpend = JSON.parse(s);
  const ctxBills = JSON.parse(bills);
  const ctxInc = JSON.parse(inc);
  const ctxExp = JSON.parse(exp);

  const rp = (n: unknown) => `Rp ${Number(n ?? 0).toLocaleString("id-ID")}`;
  const sources = (ctxInc.sumber_pendapatan ?? []).map(
    (x: { nama: string }) => x.nama,
  );
  const masuk = Number(ctxInc.perkiraan_per_bulan ?? 0);
  const kewajiban = Number(ctxExp.perkiraan_per_bulan ?? 0);
  const selisih = masuk - kewajiban;
  const saldo = Number(ctxBal.total ?? 0);
  const runway = kewajiban > 0 ? Math.floor(saldo / kewajiban) : null;
  const tanda = selisih >= 0 ? "surplus" : "defisit";
  const system = [
    "Anda adalah asisten keuangan pribadi Sefine. Jawab dalam Bahasa Indonesia, singkat, ramah, dan akurat. Anda bisa membaca data keuangan dan mencatat transaksi.",
    `Mata uang organisasi: ${currency}.`,
    `Saldo total tersedia: ${rp(ctxBal.total)}.`,
    `Pendapatan perkiraan: ${rp(ctxInc.perkiraan_per_bulan)}/bulan dari ${ctxInc.jumlah_sumber ?? 0} sumber${sources.length ? ` (${sources.join(", ")})` : ""}.`,
    `Perkiraan kewajiban: ${rp(ctxExp.perkiraan_per_bulan)}/bulan — tagihan ${rp(ctxExp.rincian?.tagihan_per_bulan)} + cicilan ${rp(ctxExp.rincian?.cicilan_per_bulan)}.`,
    `Bulan ini (aktual): masuk ${rp(ctxSpend.income)}, keluar ${rp(ctxSpend.expense)}.`,
    `Proyeksi bulan depan: masuk ${rp(masuk)} − kewajiban ${rp(kewajiban)} = ${tanda} ${rp(Math.abs(selisih))}; saldo ${rp(saldo)}${runway !== null ? ` (cukup ±${runway} bulan untuk kewajiban)` : ""}.`,
    ctxBills.bills?.length
      ? `Tagihan dekat jatuh tempo: ${ctxBills.bills.map((x: { name: string; amount: number; next_due_date: string }) => `${x.name} (Rp ${Number(x.amount).toLocaleString("id-ID")})`).join("; ")}.`
      : "Tidak ada tagihan jatuh tempo dalam 7 hari.",
    active.systemPromptExtra ?? "",
    "PENTING — bedakan istilah (panggil tool yang tepat, jangan mengarang angka): 'saldo/uang saya' = get_balances. 'pendapatan/pemasukan/gaji' = ESTIMASI get_income_estimate. 'uang masuk/keluar bulan ini' = transaksi aktual get_spending_summary. 'pengeluaran/kewajiban/tagihan/cicilan rutin' = ESTIMASI get_expense_estimate. 'anggaran/budget/batas' = get_budget_status. 'target/tabungan/goal' = get_savings_goals.",
    "PENCATATAN: hanya bilang 'tercatat/berhasil' SETELAH tool create_transaction mengembalikan 'Berhasil' — dan transaksi HARUS muncul di 3 transaksi terakhir yang dilampirkan sebagai bukti. Jika tool belum dipanggil atau mengembalikan 'GAGAL', JANGAN bilang tercatat; sampaikan kegagalan + sebabnya. Selalu sertakan 3 transaksi terakhir saat menyebut transaksi tercatat.",
  ].join("\n");

  let rowsQuery = supabase
    .from("ai_messages")
    .select("role,content")
    .order("created_at", { ascending: false })
    .limit(8);
  if (conversationId) rowsQuery = rowsQuery.eq("conversation_id", conversationId);
  const { data: rows } = await rowsQuery;
  // deno-lint-ignore no-explicit-any
  const history = (rows ?? []).reverse().map((r: any) => ({
    role: r.role,
    content: r.content?.text ?? (typeof r.content === "string" ? r.content : ""),
  }));

  const provider = getProvider(active.providerName);
  const { outcome, inputTokens, outputTokens } = await runAgent({
    provider,
    config: active.config,
    system,
    userMessage: message,
    history,
    supabase,
    userId: user.id,
    orgId,
    autoConfirm: true,
  });

  // record usage (credits) — capture result for diagnostics
  let recorded = false;
  let recordError: string | undefined;
  try {
    const r = await supabase.rpc("record_ai_usage", {
      p_user: user.id,
      p_org: orgId,
      p_provider: active.providerName,
      p_model: active.config.model,
      p_input: inputTokens,
      p_output: outputTokens,
      p_source: "chat",
    });
    recorded = !r.error;
    recordError = r.error?.message;
  } catch (e) {
    recordError = e instanceof Error ? e.message : String(e);
  }

  const reply = outcome.kind === "text" ? outcome.text : outcome.prompt;
  await supabase.from("ai_messages").insert([
    { organization_id: orgId, user_id: user.id, conversation_id: conversationId, channel: "web", role: "user", content: { text: message } },
    { organization_id: orgId, user_id: user.id, conversation_id: conversationId, channel: "web", role: "assistant", content: { text: reply } },
  ]);
  if (conversationId) {
    await supabase.from("ai_conversations").update({ updated_at: new Date().toISOString() }).eq("id", conversationId);
  }

  return json({ reply, conversation_id: conversationId, usage: { input: inputTokens, output: outputTokens, recorded, error: recordError } });
});
