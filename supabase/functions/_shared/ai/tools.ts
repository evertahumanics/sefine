// Financial tools the AI assistant can call. Read tools execute inline;
// create_transaction is gated behind user confirmation (handled in agent.ts).

export type ToolDef = {
  name: string;
  description: string;
  input_schema: Record<string, unknown>;
};

export const TOOL_DEFS: ToolDef[] = [
  {
    name: "get_balances",
    description: "Dapatkan total saldo dan saldo tiap rekening organisasi saat ini.",
    input_schema: { type: "object", properties: {} },
  },
  {
    name: "get_recent_transactions",
    description: "Daftar transaksi terbaru (default 10).",
    input_schema: {
      type: "object",
      properties: { limit: { type: "number", description: "jumlah baris, default 10" } },
    },
  },
  {
    name: "get_upcoming_bills",
    description: "Tagihan belum dibayar yang akan jatuh tempo (default 7 hari ke depan).",
    input_schema: {
      type: "object",
      properties: { days: { type: "number", description: "horizon hari, default 7" } },
    },
  },
  {
    name: "get_spending_summary",
    description:
      "Total uang yang BENAR-BENAR masuk & keluar bulan ini (dari transaksi tercatat). Ini transaksi aktual, BUKAN estimasi pendapatan.",
    input_schema: { type: "object", properties: {} },
  },
  {
    name: "get_income_estimate",
    description:
      "Estimasi pendapatan berulang (gaji/freelance/komisi/dll) per bulan & per tahun dari sumber pendapatan terdaftar, plus yang sudah diterima bulan ini. Gunakan ini untuk pertanyaan tentang 'pendapatan/pemasukan/gaji' — BUKAN saldo, BUKAN total uang masuk ke rekening.",
    input_schema: { type: "object", properties: {} },
  },
  {
    name: "get_expense_estimate",
    description:
      "Estimasi kewajiban/pengeluaran rutin per bulan (tagihan berulang + cicilan aktif), plus pengeluaran aktual bulan ini & kategori teratas. Untuk pertanyaan tentang 'pengeluaran/kewajiban/tagihan/cicilan rutin per bulan' — BUKAN saldo, BUKAN anggaran (gunakan get_budget_status). Pinjaman tidak termasuk.",
    input_schema: { type: "object", properties: {} },
  },
  {
    name: "get_budget_status",
    description:
      "Status anggaran vs realisasi bulan ini per kategori + keseluruhan (terpakai, sisa, persen, melebihi). Untuk pertanyaan tentang 'anggaran/budget/batas pengeluaran'.",
    input_schema: { type: "object", properties: {} },
  },
  {
    name: "get_savings_goals",
    description:
      "Daftar target tabungan: target, terkumpul, sisa, persen, dan kebutuhan per bulan sampai target_date. Untuk pertanyaan tentang 'target tabungan/goal/nabung'.",
    input_schema: { type: "object", properties: {} },
  },
  {
    name: "create_transaction",
    description:
      "Mencatat transaksi baru (pemasukan/pengeluaran). AKAN meminta konfirmasi pengguna sebelum benar-benar menyimpan.",
    input_schema: {
      type: "object",
      properties: {
        type: {
          type: "string",
          enum: ["income", "expense"],
          description: "income = uang masuk, expense = uang keluar",
        },
        amount: { type: "number", description: "Nominal positif dalam mata uang organisasi." },
        account_name: { type: "string", description: "Nama rekening. Jika ragu, pakai rekening utama." },
        category_name: { type: "string", description: "Nama kategori (opsional)." },
        description: { type: "string", description: "Keterangan (opsional)." },
      },
      required: ["type", "amount"],
    },
  },
];

// ---------------------------------------------------------------------------
// Read executors
// ---------------------------------------------------------------------------
export async function getBalances(
  // deno-lint-ignore no-explicit-any
  supabase: any,
  orgId: string,
): Promise<string> {
  const { data } = await supabase
    .from("account_balances")
    .select("name,current_balance,currency")
    .eq("organization_id", orgId)
    .eq("is_archived", false);
  const accounts = (data ?? []).map(
    (a: { name: string; current_balance: number; currency: string }) => ({
      name: a.name,
      balance: Number(a.current_balance),
      currency: a.currency,
    }),
  );
  const total = accounts.reduce((s: number, a: { balance: number }) => s + a.balance, 0);
  return JSON.stringify({ total, currency: accounts[0]?.currency ?? "IDR", accounts });
}

export async function getRecentTransactions(
  // deno-lint-ignore no-explicit-any
  supabase: any,
  orgId: string,
  input: { limit?: number },
): Promise<string> {
  const limit = input?.limit ?? 10;
  const { data } = await supabase
    .from("transactions")
    .select("type,amount,description,transaction_date, account:accounts(name), category:categories(name)")
    .eq("organization_id", orgId)
    .is("deleted_at", null)
    .in("type", ["income", "expense", "transfer_debit"])
    .order("transaction_date", { ascending: false })
    .order("created_at", { ascending: false })
    .limit(limit);
  const transactions = (data ?? []).map(
    // deno-lint-ignore no-explicit-any
    (t: any) => ({
      type: t.type,
      amount: Number(t.amount),
      date: t.transaction_date,
      description: t.description,
      account: t.account?.name,
      category: t.category?.name,
    }),
  );
  return JSON.stringify({ transactions });
}

export async function getUpcomingBills(
  // deno-lint-ignore no-explicit-any
  supabase: any,
  orgId: string,
  input: { days?: number },
): Promise<string> {
  const days = input?.days ?? 7;
  const horizon = new Date(Date.now() + days * 86_400_000).toISOString().slice(0, 10);
  const { data } = await supabase
    .from("bills")
    .select("name,amount,next_due_date,currency")
    .eq("organization_id", orgId)
    .eq("is_paid", false)
    .lte("next_due_date", horizon)
    .order("next_due_date", { ascending: true })
    .limit(10);
  return JSON.stringify({ bills: data ?? [] });
}

export async function getSpendingSummary(
  // deno-lint-ignore no-explicit-any
  supabase: any,
  orgId: string,
): Promise<string> {
  const monthStart = new Date(
    new Date().getFullYear(),
    new Date().getMonth(),
    1,
  ).toISOString().slice(0, 10);
  const { data } = await supabase
    .from("transactions")
    .select("type,amount")
    .eq("organization_id", orgId)
    .is("deleted_at", null)
    .gte("transaction_date", monthStart);
  let income = 0;
  let expense = 0;
  // deno-lint-ignore no-explicit-any
  for (const t of data ?? []) {
    if (t.type === "income") income += Number(t.amount);
    else if (t.type === "expense") expense += Number(t.amount);
  }
  return JSON.stringify({ month: monthStart, income, expense, net: income - expense });
}

/** Annualised contribution of a recurring amount by frequency. */
function annualEquivalent(amount: number, frequency: string): number {
  switch (frequency) {
    case "monthly":
      return amount * 12;
    case "weekly":
      return amount * 52;
    case "yearly":
      return amount;
    case "once":
      return amount;
    default:
      return amount * 12;
  }
}

/**
 * Estimated recurring income (per month / per year) from registered income
 * sources, plus what was actually received this month. Use this — not balances
 * or raw transaction sums — when the user asks about "pendapatan/pemasukan".
 */
export async function getIncomeEstimate(
  // deno-lint-ignore no-explicit-any
  supabase: any,
  orgId: string,
): Promise<string> {
  const now = new Date();
  const todayStr = now.toISOString().slice(0, 10);
  const monthStart = new Date(now.getFullYear(), now.getMonth(), 1)
    .toISOString()
    .slice(0, 10);

  const { data: items } = await supabase
    .from("recurring_incomes")
    .select(
      "name,amount,frequency,next_due_date,end_date,is_amount_variable,currency",
    )
    .eq("organization_id", orgId)
    .eq("is_active", true);

  // deno-lint-ignore no-explicit-any
  const active = (items ?? []).filter(
    (r: any) => !r.end_date || String(r.end_date) >= todayStr,
  );

  let monthlyRecurring = 0;
  let annualRecurring = 0;
  // deno-lint-ignore no-explicit-any
  const sources = active.map((r: any) => {
    const amt = Number(r.amount);
    const annual = annualEquivalent(amt, r.frequency);
    if (r.frequency !== "once") {
      monthlyRecurring += annual / 12;
      annualRecurring += annual;
    }
    return {
      nama: r.name,
      nominal: amt,
      frekuensi: r.frequency,
      bisa_berubah: !!r.is_amount_variable,
      per_bulan: r.frequency === "once"
        ? null
        : Math.round((annual / 12) * 100) / 100,
    };
  });

  const { data: tx } = await supabase
    .from("transactions")
    .select("amount")
    .eq("organization_id", orgId)
    .eq("type", "income")
    .is("deleted_at", null)
    .gte("transaction_date", monthStart);
  const receivedThisMonth = (tx ?? []).reduce(
    (s: number, t: { amount: number }) => s + Number(t.amount),
    0,
  );

  return JSON.stringify({
    mata_uang: active[0]?.currency ?? "IDR",
    perkiraan_per_bulan: Math.round(monthlyRecurring),
    perkiraan_per_tahun: Math.round(annualRecurring),
    sudah_diterima_bulan_ini: receivedThisMonth,
    jumlah_sumber: sources.length,
    sumber_pendapatan: sources,
    catatan:
      "perkiraan_per_bulan = ESTIMASI pendapatan berulang. sudah_diterima_bulan_ini = uang yg benar-benar masuk bulan ini (transaksi aktual). 'Pendapatan' = perkiraan_per_bulan, BUKAN saldo.",
  });
}

/**
 * Budget amount normalised to a MONTHLY figure. Budget period enum is
 * weekly|monthly|yearly (no "once") — distinct from bills' frequency enum, so
 * this is a separate helper from annualEquivalent().
 */
function budgetMonthly(amount: number, period: string): number {
  switch (period) {
    case "weekly":
      return (amount * 52) / 12;
    case "yearly":
      return amount / 12;
    case "monthly":
    default:
      return amount;
  }
}

/**
 * Estimated recurring OBLIGATIONS per month (bills + active installments),
 * plus actual spending this month and top categories. Mirrors getIncomeEstimate
 * for the outflow side. Loans are NOT included (no monthly flow in this app).
 */
export async function getExpenseEstimate(
  // deno-lint-ignore no-explicit-any
  supabase: any,
  orgId: string,
): Promise<string> {
  const now = new Date();
  const todayStr = now.toISOString().slice(0, 10);
  const monthStart = new Date(now.getFullYear(), now.getMonth(), 1)
    .toISOString()
    .slice(0, 10);

  const [billsRes, instRes, txRes] = await Promise.all([
    supabase
      .from("bills")
      .select("name,amount,frequency,next_due_date,end_date,currency")
      .eq("organization_id", orgId)
      .in("frequency", ["weekly", "monthly", "yearly"]),
    supabase
      .from("installments")
      .select("name,installment_amount,paid_count,term_months,currency")
      .eq("organization_id", orgId)
      .eq("status", "active"),
    supabase
      .from("transactions")
      .select("amount, category:categories(name)")
      .eq("organization_id", orgId)
      .eq("type", "expense")
      .is("deleted_at", null)
      .gte("transaction_date", monthStart),
  ]);

  // deno-lint-ignore no-explicit-any
  const bills: any[] = (billsRes.data ?? []).filter(
    (b) => !b.end_date || String(b.end_date) >= todayStr,
  );
  let tagihanPerBulan = 0;
  const rincianTagihan = bills.map((b) => {
    const amt = Number(b.amount);
    const perBulan = annualEquivalent(amt, b.frequency) / 12;
    tagihanPerBulan += perBulan;
    return {
      nama: b.name,
      nominal: Math.round(amt),
      frekuensi: b.frequency,
      per_bulan: Math.round(perBulan),
    };
  });

  let cicilanPerBulan = 0;
  // deno-lint-ignore no-explicit-any
  const rincianCicilan: any[] = (instRes.data ?? []).map((i) => {
    const amt = Number(i.installment_amount);
    cicilanPerBulan += amt;
    return {
      nama: i.name,
      cicilan_per_bulan: Math.round(amt),
      sisa_cicilan: Math.max(0, (i.term_months ?? 0) - (i.paid_count ?? 0)),
    };
  });

  const perkiraanPerBulan = tagihanPerBulan + cicilanPerBulan;

  // deno-lint-ignore no-explicit-any
  const tx: any[] = txRes.data ?? [];
  const sudahDikeluarkan = tx.reduce((s, t) => s + Number(t.amount), 0);
  const catMap = new Map<string, number>();
  for (const t of tx) {
    const name = t.category?.name;
    if (!name) continue;
    catMap.set(name, (catMap.get(name) ?? 0) + Number(t.amount));
  }
  const kategoriTeratas = Array.from(catMap.entries())
    .map(([kategori, total]) => ({
      kategori,
      total: Math.round(total),
      pct: sudahDikeluarkan > 0 ? Math.round((total / sudahDikeluarkan) * 100) : 0,
    }))
    .sort((a, b) => b.total - a.total)
    .slice(0, 5);

  return JSON.stringify({
    mata_uang: (bills[0] ?? instRes.data?.[0])?.currency ?? "IDR",
    perkiraan_per_bulan: Math.round(perkiraanPerBulan),
    perkiraan_per_tahun: Math.round(perkiraanPerBulan * 12),
    rincian: {
      tagihan_per_bulan: Math.round(tagihanPerBulan),
      cicilan_per_bulan: Math.round(cicilanPerBulan),
      jumlah_tagihan: rincianTagihan.length,
      jumlah_cicilan: rincianCicilan.length,
    },
    sudah_dikeluarkan_bulan_ini: Math.round(sudahDikeluarkan),
    kategori_teratas_bulan_ini: kategoriTeratas,
    rincian_tagihan: rincianTagihan,
    rincian_cicilan: rincianCicilan,
    catatan:
      "perkiraan_per_bulan = ESTIMASI kewajiban rutin (tagihan berulang + cicilan). sudah_dikeluarkan_bulan_ini = pengeluaran aktual bulan ini. Pinjaman TIDAK termasuk. 'Pengeluaran rutin/kewajiban/tagihan/cicilan' = perkiraan_per_bulan, BUKAN saldo, BUKAN anggaran.",
  });
}

/**
 * Budget vs actual this month, per category + overall.
 */
export async function getBudgetStatus(
  // deno-lint-ignore no-explicit-any
  supabase: any,
  orgId: string,
): Promise<string> {
  const now = new Date();
  const monthStart = new Date(now.getFullYear(), now.getMonth(), 1)
    .toISOString()
    .slice(0, 10);

  const [budRes, txRes] = await Promise.all([
    supabase
      .from("budgets")
      .select("name,amount,period,category_id, category:categories(name)")
      .eq("organization_id", orgId)
      .eq("is_active", true),
    supabase
      .from("transactions")
      .select("amount,category_id, category:categories(name)")
      .eq("organization_id", orgId)
      .eq("type", "expense")
      .is("deleted_at", null)
      .gte("transaction_date", monthStart),
  ]);

  // deno-lint-ignore no-explicit-any
  const tx: any[] = txRes.data ?? [];
  const totalExpense = tx.reduce((s, t) => s + Number(t.amount), 0);
  const byCat = new Map<string, number>();
  for (const t of tx) {
    if (!t.category_id) continue;
    byCat.set(t.category_id, (byCat.get(t.category_id) ?? 0) + Number(t.amount));
  }

  // deno-lint-ignore no-explicit-any
  const budgets: any[] = budRes.data ?? [];
  if (!budgets.length) {
    return JSON.stringify({
      mata_uang: "IDR",
      bulan: monthStart.slice(0, 7),
      jumlah_anggaran: 0,
      total: null,
      anggaran: [],
      catatan: "Belum ada anggaran aktif. 'Anggaran/budget' = tool ini.",
    });
  }

  let totAnggaran = 0;
  let totTerpakai = 0;
  const anggaran = budgets.map((b) => {
    const anggaranPerBulan = Math.round(budgetMonthly(Number(b.amount), b.period));
    const terpakai = b.category_id == null ? totalExpense : (byCat.get(b.category_id) ?? 0);
    totAnggaran += anggaranPerBulan;
    totTerpakai += terpakai;
    return {
      nama: b.name ?? null,
      kategori: b.category?.name ?? "keseluruhan",
      periode: b.period,
      anggaran_per_bulan: anggaranPerBulan,
      terpakai: Math.round(terpakai),
      sisa: Math.round(anggaranPerBulan - terpakai),
      pct: anggaranPerBulan > 0 ? Math.round((terpakai / anggaranPerBulan) * 100) : 0,
      melebihi: terpakai > anggaranPerBulan,
    };
  });

  return JSON.stringify({
    mata_uang: "IDR",
    bulan: monthStart.slice(0, 7),
    jumlah_anggaran: anggaran.length,
    total: {
      anggaran_per_bulan: Math.round(totAnggaran),
      terpakai: Math.round(totTerpakai),
      sisa: Math.round(totAnggaran - totTerpakai),
      pct: totAnggaran > 0 ? Math.round((totTerpakai / totAnggaran) * 100) : 0,
      melebihi: totTerpakai > totAnggaran,
    },
    anggaran,
    catatan:
      "anggaran_per_bulan dinormalisasi ke bulanan (mingguan×52/12, tahunan/12). Anggaran category=null = keseluruhan vs total pengeluaran bulan ini. 'Anggaran/budget/batas' = tool ini, BUKAN perkiraan kewajiban.",
  });
}

/**
 * Savings goals progress: target, collected, remaining, %, and per-month
 * amount needed to hit target_date.
 */
export async function getSavingsGoals(
  // deno-lint-ignore no-explicit-any
  supabase: any,
  orgId: string,
): Promise<string> {
  const now = new Date();
  const { data } = await supabase
    .from("savings_goals")
    .select("name,target_amount,current_amount,target_date,is_completed,currency")
    .eq("organization_id", orgId)
    .order("is_completed", { ascending: true })
    .order("target_date", { ascending: true });

  // deno-lint-ignore no-explicit-any
  const goals: any[] = data ?? [];
  const target = goals.map((g) => {
    const tgt = Number(g.target_amount);
    const terkumpul = Number(g.current_amount);
    const sisa = Math.max(0, tgt - terkumpul);
    const selesai = !!g.is_completed || terkumpul >= tgt;
    let bulanTersisa: number | null = null;
    let perBulan: number | null = null;
    if (g.target_date) {
      const td = new Date(`${g.target_date}T00:00:00`);
      bulanTersisa = Math.max(
        0,
        (td.getFullYear() - now.getFullYear()) * 12 + (td.getMonth() - now.getMonth()),
      );
      perBulan = selesai ? 0 : bulanTersisa > 0 ? Math.round(sisa / bulanTersisa) : Math.round(sisa);
    }
    return {
      nama: g.name,
      target: Math.round(tgt),
      terkumpul: Math.round(terkumpul),
      sisa: Math.round(sisa),
      pct: tgt > 0 ? Math.min(100, Math.round((terkumpul / tgt) * 100)) : 0,
      target_date: g.target_date ?? null,
      bulan_tersisa: bulanTersisa,
      per_bulan_dibutuhkan: perBulan,
      selesai,
    };
  });

  return JSON.stringify({
    mata_uang: goals[0]?.currency ?? "IDR",
    jumlah_target: target.length,
    target,
    catatan:
      "per_bulan_dibutuhkan = sisa / bulan sampai target_date (jika ada). pct = terkumpul/target. 'Target tabungan/goal/nabung' = tool ini.",
  });
}

export const readExecutors: Record<
  string,
  // deno-lint-ignore no-explicit-any
  (supabase: any, orgId: string, input: any) => Promise<string>
> = {
  get_balances: getBalances,
  get_recent_transactions: getRecentTransactions,
  get_upcoming_bills: getUpcomingBills,
  get_spending_summary: getSpendingSummary,
  get_income_estimate: getIncomeEstimate,
  get_expense_estimate: getExpenseEstimate,
  get_budget_status: getBudgetStatus,
  get_savings_goals: getSavingsGoals,
};

// ---------------------------------------------------------------------------
// Mutation (executed only after user confirms)
// ---------------------------------------------------------------------------
export async function executeCreateTransaction(
  // deno-lint-ignore no-explicit-any
  supabase: any,
  userId: string,
  orgId: string,
  input: {
    type: "income" | "expense";
    amount: number;
    account_name?: string;
    category_name?: string;
    description?: string;
  },
): Promise<{ ok?: true; id?: string; error?: string }> {
  const { data: member } = await supabase
    .from("organization_members")
    .select("role")
    .eq("organization_id", orgId)
    .eq("user_id", userId)
    .maybeSingle();
  if (!member) return { error: "Bukan anggota organisasi" };
  if (!["owner", "admin", "member"].includes(member.role)) {
    return { error: "Peran tidak diizinkan mencatat transaksi" };
  }

  const { data: accounts } = await supabase
    .from("accounts")
    .select("id,name")
    .eq("organization_id", orgId)
    .eq("is_archived", false);
  // Resolve category (if named) and read its configured default account.
  let categoryId: string | null = null;
  let categoryDefaultAccount: string | null = null;
  if (input.category_name) {
    const { data: cats } = await supabase
      .from("categories")
      .select("id,name,type,default_account_id")
      .eq("organization_id", orgId);
    const cat = (cats ?? []).find(
      // deno-lint-ignore no-explicit-any
      (c: any) =>
        c.name.toLowerCase() === String(input.category_name).toLowerCase() &&
        c.type === input.type,
    );
    categoryId = cat?.id ?? null;
    categoryDefaultAccount = cat?.default_account_id ?? null;
  }

  // Resolve account: explicit name > category default > first account.
  const want = String(input.account_name ?? "").toLowerCase();
  // deno-lint-ignore no-explicit-any
  const list: any[] = accounts ?? [];
  const account =
    (want && list.find((a) => a.name.toLowerCase() === want)) ||
    (want && list.find((a) => a.name.toLowerCase().includes(want))) ||
    (categoryDefaultAccount &&
      list.find((a) => a.id === categoryDefaultAccount)) ||
    list[0];
  if (!account) return { error: "Tidak ada rekening untuk mencatat" };

  const amount = Number(input.amount);
  if (!amount || amount <= 0) return { error: "Nominal tidak valid" };

  const { data, error } = await supabase
    .from("transactions")
    .insert({
      organization_id: orgId,
      account_id: account.id,
      type: input.type,
      amount,
      category_id: categoryId,
      description: input.description ?? null,
      transaction_date: new Date().toISOString().slice(0, 10),
      created_by: userId,
      source: "wa_assistant",
    })
    .select("id")
    .single();

  if (error) return { error: error.message };
  return { ok: true, id: data.id };
}

export function summarizeCreate(
  input: {
    type: "income" | "expense";
    amount: number;
    account_name?: string;
    description?: string;
  },
  accounts?: { id: string; name: string }[],
): string {
  const type = input.type === "income" ? "pemasukan" : "pengeluaran";
  const amt = Number(input.amount ?? 0).toLocaleString("id-ID");
  const parts = [`Catat ${type} sebesar Rp ${amt}`];
  if (input.description) parts.push(`untuk "${input.description}"`);
  const head = parts.join(" ");

  if (!accounts?.length) {
    if (input.account_name) {
      return `${head} dari ${input.account_name}? Balas *YA* untuk konfirmasi.`;
    }
    return `${head}? Balas *YA* untuk konfirmasi.`;
  }

  // Mark the account that would be used (name match > first) as "(dipilih)".
  const want = String(input.account_name ?? "").toLowerCase();
  const chosenIdx = accounts.findIndex(
    (a) =>
      want &&
      (a.name.toLowerCase() === want || a.name.toLowerCase().includes(want)),
  );
  const idx = chosenIdx >= 0 ? chosenIdx : 0;
  const lines = accounts.map(
    (a, i) => `${i + 1}. ${a.name}${i === idx ? " (dipilih)" : ""}`,
  );
  return `${head}.\nRekening sumber:\n${lines.join("\n")}\nBalas *YA* atau nomor rekening lain.`;
}
