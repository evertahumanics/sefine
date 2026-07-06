// WhatsApp webhook for the Sefine AI assistant. Provider-agnostic: Meta (Cloud
// API) and Fonnte are both supported. The active provider + its credentials
// live in platform_wa_config (super admin editable).
//
// GET  -> Meta hub.challenge verification (only Meta uses this handshake).
// POST -> authenticate via the active provider, respond 200 fast, process inbound in background.

import { serviceClient } from "../_shared/supabase.ts";
import {
  getWaConfig,
  getWaProvider,
  type WaProvider,
  type WaResolvedConfig,
} from "../_shared/whatsapp.ts";
import { runAgent } from "../_shared/ai/agent.ts";
import { getPlatformConfig, getProvider } from "../_shared/ai/factory.ts";
import { getBalances, getExpenseEstimate, getIncomeEstimate, getRecentTransactions, getSpendingSummary, getUpcomingBills, executeCreateTransaction } from "../_shared/ai/tools.ts";

// deno-lint-ignore no-explicit-any
function json(body: any, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "Content-Type": "application/json" },
  });
}

/** Readable bulleted list of the 3 latest transactions — attached to a
 *  "recorded" reply as proof the insert actually persisted. */
async function recentList(
  // deno-lint-ignore no-explicit-any
  supabase: any,
  orgId: string,
): Promise<string> {
  // deno-lint-ignore no-explicit-any
  let arr: any[] = [];
  try {
    const raw = await getRecentTransactions(supabase, orgId, { limit: 3 });
    arr = (JSON.parse(raw).transactions ?? []) as any[];
  } catch {
    /* ignore */
  }
  if (!arr.length) return "(belum ada transaksi)";
  return arr
    .map((t: any, i: number) => {
      const sign = t.type === "income" ? "+" : t.type === "expense" ? "-" : "";
      const rp = Number(t.amount ?? 0).toLocaleString("id-ID");
      const label =
        t.description ||
        t.category?.name ||
        (t.type === "income" ? "Pemasukan" : "Pengeluaran");
      const acc = t.account?.name ? ` (${t.account.name})` : "";
      return `${i + 1}. ${sign}Rp ${rp} — ${label}${acc}`;
    })
    .join("\n");
}

Deno.serve(async (req) => {
  const url = new URL(req.url);
  const supabase = serviceClient();

  // --- Meta verification (hub.challenge). Only Meta uses a GET handshake. ---
  if (req.method === "GET") {
    const { data: cfg } = await supabase
      .from("platform_wa_config")
      .select("provider,config")
      .eq("id", 1)
      .maybeSingle();
    if (cfg?.provider === "meta") {
      const mode = url.searchParams.get("hub.mode");
      const token = url.searchParams.get("hub.verify_token");
      const challenge = url.searchParams.get("hub.challenge");
      const verifyToken = String(cfg.config?.verify_token ?? "");
      if (mode === "subscribe" && token && token === verifyToken && challenge) {
        return new Response(challenge, { status: 200, headers: { "Content-Type": "text/plain" } });
      }
    }
    return new Response("Forbidden", { status: 403 });
  }

  if (req.method !== "POST") {
    return json({ error: "method not allowed" }, 405);
  }

  // --- Resolve + decrypt the active provider config ---
  const wa = await getWaConfig(supabase);
  if (!wa) {
    // Nothing configured yet — acknowledge so the provider doesn't retry-storm.
    return json({ ok: true }, 200);
  }
  const provider = getWaProvider(wa.provider);

  const raw = await req.text();
  const sigOk = await provider.verifyInbound(raw, req.headers, url, wa);
  console.log(
    "[wa-webhook]", wa.provider, "verify=", sigOk,
    "k_present=", url.searchParams.has("k"),
    "hub_sig=", req.headers.get("X-Hub-Signature-256") ? "yes" : "no",
  );
  if (!sigOk) return json({ error: "invalid signature" }, 401);

  // deno-lint-ignore no-explicit-any
  let payload: any;
  try {
    payload = JSON.parse(raw);
  } catch {
    return json({ error: "invalid json" }, 400);
  }

  // Respond 200 immediately; providers retry if slow. Process in background.
  EdgeRuntime.waitUntil(handleInbound(payload, provider, wa));
  return json({ ok: true }, 200);
});

// deno-lint-ignore no-explicit-any
async function handleInbound(payload: any, provider: WaProvider, wa: WaResolvedConfig) {
  const inbound = provider.parseInbound(payload);
  console.log(
    "[wa-webhook] inbound",
    inbound ? `from=${inbound.from} text="${inbound.text?.slice(0, 40)}"` : "(unparseable)",
  );
  if (!inbound || !inbound.text) return;

  const supabase = serviceClient();
  const send = (to: string, body: string) => provider.send(to, body, wa);

  // Idempotency: dedupe by message id (Meta id or Fonnte content id).
  const { error: dupErr } = await supabase
    .from("wa_inbound")
    .insert({ message_id: inbound.messageId });
  if (dupErr) {
    // unique violation → already processed
    return;
  }

  const text = inbound.text.trim();
  const from = inbound.from;

  // Resolve user from a verified WhatsApp link.
  const { data: link } = await supabase
    .from("whatsapp_links")
    .select("user_id")
    .eq("phone_number", from)
    .eq("status", "verified")
    .maybeSingle();
  if (!link) {
    await send(
      from,
      "Halo! Akun WhatsApp Anda belum terhubung ke Sefine. Hubungkan di menu Pengaturan → Integrasi.",
    );
    return;
  }
  const userId = link.user_id as string;

  const { data: profile } = await supabase
    .from("profiles")
    .select("active_organization_id, default_currency")
    .eq("id", userId)
    .maybeSingle();
  const orgId = profile?.active_organization_id as string | undefined;
  if (!orgId) {
    await send(from, "Anda belum memiliki organisasi aktif di Sefine.");
    return;
  }

  // Confirmation: affirmative → run pending create; negative → cancel.
  const AFFIRM = /^(ya|iya|yoi|yup|yes|ok|oke|okay|gas|benar|confirm|konfirmasi|setuju)[\s!.]?$/i;
  const NEG = /^(tidak|nggak|ngga|gak|ga|batal|cancel|no|engga)[\s!.]?$/i;

  if (AFFIRM.test(text)) {
    const { data: pending } = await supabase
      .from("ai_pending_actions")
      .select("id,action_type,payload")
      .eq("user_id", userId)
      .order("created_at", { ascending: false })
      .limit(1)
      .maybeSingle();
    if (pending && pending.action_type === "create_transaction") {
      const res = await executeCreateTransaction(supabase, userId, orgId, pending.payload);
      await supabase.from("ai_pending_actions").delete().eq("id", pending.id);
      const reply = res.ok
        ? `✅ Tercatat!\n\n3 transaksi terakhir:\n${await recentList(supabase, orgId)}`
        : `⚠️ Gagal mencatat: ${res.error}`;
      await send(from, reply);
      await persistTurn(supabase, orgId, userId, inbound.messageId, text, reply);
      return;
    }
  }
  if (NEG.test(text)) {
    await supabase.from("ai_pending_actions").delete().eq("user_id", userId);
    await send(from, "Oke, dibatalkan. 👍");
    await persistTurn(supabase, orgId, userId, inbound.messageId, text, "Dibatalkan.");
    return;
  }

  // Numeric reply while a create_transaction is pending → pick that source
  // account (1-based index from the list shown) and record immediately.
  const numMatch = text.trim().match(/^(\d{1,3})$/);
  if (numMatch) {
    const { data: pending } = await supabase
      .from("ai_pending_actions")
      .select("id,action_type,payload")
      .eq("user_id", userId)
      .order("created_at", { ascending: false })
      .limit(1)
      .maybeSingle();
    if (pending && pending.action_type === "create_transaction") {
      // deno-lint-ignore no-explicit-any
      const accounts = ((pending.payload as any)?._accounts ?? []) as { id: string; name: string }[];
      if (accounts.length) {
        const num = parseInt(numMatch[1], 10);
        const pick = accounts[num - 1];
        if (pick) {
          // deno-lint-ignore no-explicit-any
          const payload: any = { ...pending.payload };
          delete payload._accounts;
          const res = await executeCreateTransaction(supabase, userId, orgId, { ...payload, account_name: pick.name });
          await supabase.from("ai_pending_actions").delete().eq("id", pending.id);
          const reply = res.ok
            ? `✅ Tercatat dari ${pick.name}!\n\n3 transaksi terakhir:\n${await recentList(supabase, orgId)}`
            : `⚠️ Gagal mencatat: ${res.error}`;
          await send(from, reply);
          await persistTurn(supabase, orgId, userId, inbound.messageId, text, reply);
          return;
        }
        await send(from, `Nomor di luar daftar. Pilih 1–${accounts.length} atau balas *YA*.`);
        return;
      }
    }
  }

  // Platform AI config (managed by super admin).
  const active = await getPlatformConfig(supabase);
  if (!active) {
    await send(
      from,
      "Asisten AI belum dikonfigurasi oleh admin platform.",
    );
    return;
  }

  // Build context snapshot for the system prompt.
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
    `Anda adalah asisten keuangan pribadi Sefine. Bantu pengguna memantau dan mencatat keuangan dalam Bahasa Indonesia, singkat, ramah, dan akurat.`,
    `Mata uang organisasi: ${currency}.`,
    `Saldo total tersedia: ${rp(ctxBal.total)}.`,
    `Pendapatan perkiraan: ${rp(ctxInc.perkiraan_per_bulan)}/bulan dari ${ctxInc.jumlah_sumber ?? 0} sumber${sources.length ? ` (${sources.join(", ")})` : ""}.`,
    `Perkiraan kewajiban: ${rp(ctxExp.perkiraan_per_bulan)}/bulan — tagihan ${rp(ctxExp.rincian?.tagihan_per_bulan)} + cicilan ${rp(ctxExp.rincian?.cicilan_per_bulan)}.`,
    `Bulan ini (aktual): masuk ${rp(ctxSpend.income)}, keluar ${rp(ctxSpend.expense)}.`,
    `Proyeksi bulan depan: masuk ${rp(masuk)} − kewajiban ${rp(kewajiban)} = ${tanda} ${rp(Math.abs(selisih))}; saldo ${rp(saldo)}${runway !== null ? ` (cukup ±${runway} bulan untuk kewajiban)` : ""}.`,
    ctxBills.bills?.length
      ? `Tagihan jatuh tempo dekat: ${ctxBills.bills.map((x: { name: string; amount: number; next_due_date: string }) => `${x.name} (Rp ${Number(x.amount).toLocaleString("id-ID")}, ${x.next_due_date})`).join("; ")}.`
      : "Tidak ada tagihan jatuh tempo dalam 7 hari.",
    active.systemPromptExtra ?? "",
    `PENTING — bedakan istilah (panggil tool yang tepat, jangan mengarang angka): 'saldo/uang saya' = get_balances. 'pendapatan/pemasukan/gaji' = ESTIMASI get_income_estimate. 'uang masuk/keluar bulan ini' = transaksi aktual get_spending_summary. 'pengeluaran/kewajiban/tagihan/cicilan rutin' = ESTIMASI get_expense_estimate. 'anggaran/budget/batas' = get_budget_status. 'target/tabungan/goal' = get_savings_goals.`,
    `PENCATATAN: hanya bilang 'tercatat/berhasil' SETELAH tool create_transaction mengembalikan 'Berhasil' — dan transaksi HARUS muncul di 3 transaksi terakhir yang dilampirkan. Jika belum panggil tool atau 'GAGAL', JANGAN bilang tercatat; sampaikan gagal + sebab. Pengeluaran minta konfirmasi (balas YA atau nomor rekening); pemasukan langsung tercatat. Selalu sertakan 3 transaksi terakhir sebagai bukti.`,
  ].join("\n");

  // Recent history.
  const { data: rows } = await supabase
    .from("ai_messages")
    .select("role,content")
    .eq("user_id", userId)
    .eq("organization_id", orgId)
    .order("created_at", { ascending: false })
    .limit(8);
  // deno-lint-ignore no-explicit-any
  const history = (rows ?? []).reverse().map((r: any) => ({
    role: r.role,
    content: r.content?.text ?? (typeof r.content === "string" ? r.content : ""),
  }));

  const aiProvider = getProvider(active.providerName);
  const { outcome, inputTokens, outputTokens } = await runAgent({
    provider: aiProvider,
    config: active.config,
    system,
    userMessage: text,
    history,
    supabase,
    userId,
    orgId,
  });

  // log usage (credits) — foundation for future subscription billing
  await supabase.rpc("record_ai_usage", {
    p_user: userId,
    p_org: orgId,
    p_provider: active.providerName,
    p_model: active.config.model,
    p_input: inputTokens,
    p_output: outputTokens,
    p_source: "whatsapp",
  });

  if (outcome.kind === "text") {
    await send(from, outcome.text);
    await persistTurn(supabase, orgId, userId, inbound.messageId, text, outcome.text);
    return;
  }

  // Confirm: store pending action and ask the user.
  await supabase.from("ai_pending_actions").insert({
    organization_id: orgId,
    user_id: userId,
    action_type: outcome.toolName,
    payload: outcome.input,
    wa_message_id: inbound.messageId,
  });
  await send(from, outcome.prompt);
  await persistTurn(supabase, orgId, userId, inbound.messageId, text, outcome.prompt);
}

async function persistTurn(
  // deno-lint-ignore no-explicit-any
  supabase: any,
  orgId: string,
  userId: string,
  waMessageId: string,
  userText: string,
  assistantText: string,
) {
  await supabase.from("ai_messages").insert([
    {
      organization_id: orgId,
      user_id: userId,
      channel: "whatsapp",
      role: "user",
      content: { text: userText },
      wa_message_id: waMessageId,
    },
    {
      organization_id: orgId,
      user_id: userId,
      channel: "whatsapp",
      role: "assistant",
      content: { text: assistantText },
    },
  ]);
}
