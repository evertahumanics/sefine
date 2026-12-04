# Setup & Verifikasi — Sefine

Backend = project Supabase **hosted** `hafmdcjnyxmccyucrcia`. Jalankan sekali.

## 1. Terapkan migrasi database

Ada 16 file (`supabase/migrations/0001…0016`) atau tempel **`supabase/all_in_one.sql`** sekali.

**A. Dashboard (paling cepat):** Supabase Studio → **SQL Editor** → tempel `supabase/all_in_one.sql` → Run. (Idempoten — boleh dijalankan ulang.)

**B. CLI:**
```bash
supabase link --project-ref hafmdcjnyxmccyucrcia
supabase db push
```

Ringkasan migrasi: 0001 core (org/RBAC/RLS) · 0002 finance · 0003 tagihan/pinjaman/cicilan/anggaran/target · 0004 AI/WhatsApp · 0005 rekonsiliasi · 0006 tagihan berulang sampai bulan X · 0007 super admin + kredit AI · 0008 base URL provider (9router) · 0009 sesi chat · 0010 pendapatan berulang · 0011 hapus organisasi · 0012 konsistensi akun pembayaran · 0013 pendapatan berulang (nominal variabel) · 0014 provider WhatsApp · 0015 passcode (app lock) · 0016 edit tagihan (`update_bill`).

## 2. Aktifkan Realtime (opsional — refresh dashboard otomatis)

```sql
alter publication supabase_realtime add table public.transactions;
```

## 3. Vault secret (enkripsi kunci AI)

Kunci API AI disimpan terenkripsi (pgcrypto + Vault). Buat passphrase sekali:

```sql
select vault.create_secret('<passphrase-kuat>', 'sefine_ai_key');
```

Tanpa ini, menyimpan provider AI gagal dengan pesan *"Vault belum dikonfigurasi"*. (Jika error *"vault … does not exist"*: aktifkan dulu di **Database → Vault → Enable**.)

## 4. Tunjuk super admin (platform)

Super admin mengelola AI (provider/key/base URL/model), melihat **penggunaan kredit**, dan daftar model. Tunjuk minimal satu:

```sql
update public.profiles set is_super_admin = true where email = 'you@email.com';
```

Lalu logout → login. Menu **Pengaturan → Penggunaan kredit AI** muncul, dan **Integrasi → Provider AI** bisa diedit.

> **9router & OpenAI-compatible:** Integrasi → Provider AI → provider *OpenAI / kompatibel* → isi **Base URL** (mis. `http://app.everta.cloud:20128/v1`, ada tombol "Isi otomatis: 9router"), **API Key**, **Model**. AI berjalan di Edge Function (cloud) → **tidak membaca `.env.local`**; key diisi di sini (tersimpan terenkripsi).

## 5. Auth (Supabase Studio → Authentication)

- **URL Redirect** tambahkan: `http://localhost:3000/callback` (dev) + URL produksi.
- **Providers:** Email (magic link & password) aktif. Google: isi Client ID/Secret dari Google Cloud Console.
- (Dev cepat) Nonaktifkan *Confirm email* untuk mencoba daftar langsung.

## 6. Deploy Edge Functions

AI (chat + WhatsApp + test) berjalan di Edge Function. Pilih salah satu:

**A. CLI (direkomendasikan — menangani folder `_shared/`):**
```bash
supabase functions deploy whatsapp-webhook --no-verify-jwt   # WA: no-JWT wajib
supabase functions deploy ai-chat                            # web chat (verifikasi JWT, default)
supabase functions deploy ai-test                            # tombol "Tes koneksi" AI
supabase functions deploy wa-test                            # tombol "Tes kirim" WhatsApp
```
Tidak perlu `secrets` WhatsApp — sejak migrasi **0014**, provider WA (Meta/Fonnte), token, dan konfigurasi (`phone_number_id`/`verify_token`/`app_secret`/`webhook_secret`) disimpan di tabel `platform_wa_config` (token terenkripsi) dan diatur oleh **super admin** di Pengaturan → Integrasi → **Provider WhatsApp**. (`ai-chat`/`ai-test` memakai `SUPABASE_URL` & `SUPABASE_SERVICE_ROLE_KEY` otomatis.)

**B. Dashboard (web):** editor Dashboard hanya terima **satu file per fungsi**, jadi gunakan versi self-contained di `supabase/dashboard/`:
- Edge Functions → New function → nama **`ai-test`** → paste `supabase/dashboard/ai-test.ts` → Deploy.
- nama **`ai-chat`** → paste `supabase/dashboard/ai-chat.ts` → Deploy.
- (Nama harus persis — app memanggil via nama.) File ini sudah menyertakan header CORS + penanganan preflight.
- `whatsapp-webhook` **hanya lewat CLI** (bergantung pada `_shared/whatsapp.ts` untuk provider Meta/Fonnte + verifikasi HMAC) — tidak ada versi Dashboard.

**WhatsApp webhook (di Meta for Developers):**
```
https://hafmdcjnyxmccyucrcia.supabase.co/functions/v1/whatsapp-webhook
```
Verify token = nilai `verify_token` yang diisi super admin di **Provider WhatsApp** (tabel `platform_wa_config`). Meta GET-verifikasi (`hub.challenge`) lalu kirim pesan. (Fonnte: pakai `webhook_secret` di query `?k=…`.)

## 7. Verifikasi keamanan (RLS)

```sql
-- Anggota org A TIDAK boleh baca org B:
select * from public.transactions where organization_id = '<org-B-id>'; -- 0 baris / error

-- Viewer TIDAK boleh insert transaksi → harus error RLS.

-- Klien TIDAK boleh baca kunci API AI:
select api_key_encrypted from public.platform_ai_config; -- 0 baris (RLS hard-block)
```

## 8. Tes end-to-end

1. `npm run dev` → daftar → buat organisasi → undang anggota via kode/email.
2. Rekening + kategori → catat masuk/keluar/transfer → cek saldo di dashboard (transfer netral).
3. Tagihan → "Tandai lunas" → muncul transaksi + next_due maju. Tambah anggaran/target/cicilan/pinjaman. Rekonsiliasi rekening (masukkan saldo nyata).
4. Tema Terang/Gelap, resize mobile, install PWA.
5. **Chat AI (✨ di TopBar):** sesi tersimpan/lanjut, tombol ＋ percakapan baru, 🕒 riwayat. Coba "Berapa saldo saya?" atau "Catat belanja 25rb".
6. **Tes koneksi** di Integrasi → Provider AI untuk memastikan key/base URL/model benar.
7. **Penggunaan kredit AI** (super admin) → token/credit per pengguna tercatat tiap panggilan.
8. **WhatsApp:** (super admin) konfigurasi provider di Integrasi → **Provider WhatsApp** + tes kirim; lalu hubungkan nomor Anda → kirim pesan ke nomor gateway WA — "Berapa saldo saya?", "Catat belanja 25rb GoFood dari OVO" → balas **YA**. Replay pesan sama → tidak duplikat (idempotensi).
9. **Kelola organisasi** (Pengaturan → Organisasi): dengan ≥2 org, "Aktifkan" / "Hapus" (owner, cascade) / "Keluar" (anggota) — hanya jika bukan org aktif & jumlah org >1.
10. **Analisis 6 bulan** (bawah Beranda): 3 bulan aktual + 3 bulan proyeksi + callout surplus/"Perlu tambahan".
11. **Keuangan**: tagihan & pendapatan tampil per bulan ke depan + tombol **"Muat bulan berikutnya"**; header tiap bulan memuat **badge progress terbayar/total**; tap kartu → **sheet detail**; tombol **Edit** pada tagihan (bukan proyeksi) mengubah seluruh seri — mis. set "Sampai" lebih awal → proyeksi bulan depan hilang; pendapatan berulang dengan flag **"Nominal bisa berubah"** → "Terima" meminta nominal sebenarnya.
12. **Transaksi**: daftar dikelompokkan per bulan (badge masuk/keluar di header bulan & hari) dengan **infinite scroll** — scroll ke bawah memuat 200 transaksi berikutnya.
13. **Ubah kata sandi**: Pengaturan → Kata sandi → isi sandi baru + konfirmasi → tersimpan tanpa email/sandi lama.
14. **AI estimasi**: tanyakan "perkiraan pengeluaran/kewajiban saya per bulan", "anggaran saya aman?", "target tabungan saya?" → AI menjawab pakai **estimasi** (bukan saldo). Tool AI: `get_balances`, `get_income_estimate`, `get_expense_estimate`, `get_budget_status`, `get_savings_goals`, `get_spending_summary`, `get_recent_transactions`, `get_upcoming_bills`; konteks juga menyuntik **proyeksi kas bulan depan** (surplus/defisit + "cukup ±N bulan").
15. **Passcode (app lock)**: Pengaturan → Keamanan → aktifkan PIN 6 digit. Tutup tab lalu buka lagi → layar kunci muncul; masukkan PIN → terbuka (reload di tab yang sama tetap terbuka). Salah PIN → shake. "Lupa passcode" → keluar → masuk lagi → PIN ter-reset & app terbuka. (Escape hatch SQL: `update profiles set passcode_hash=null where email='…';`.)
