# Sefine

Web app **mobile-first** untuk mencatat keuangan pribadi & rumah tangga. Buat **organisasi** (keluarga/tim), undang anggota dengan **RBAC**, catat uang masuk/keluar/transfer, tagihan berulang, pinjaman, cicilan, anggaran & target. Fitur unggulan: **asisten AI** lewat **WhatsApp** dan **chat web** yang bisa baca data keuangan & input transaksi, dengan **pelacakan kredit** (fondasi langganan). Tema **liquid glass biru**, installable **PWA**.

> Panduan setup lengkap & verifikasi: **[`docs/DEPLOY.md`](docs/DEPLOY.md)**.

## Fitur

**Akun & organisasi**
- Autentikasi (email + magic link + Google + password), profil otomatis.
- Organisasi + undang anggota (kode undangan / email), ganti organisasi aktif.
- RBAC: **owner / admin / member / viewer** (konfigurabel); plus **super admin** platform.
- Keamanan: semua data org-scoped via **RLS** + RPC *security definer*.
- **Passcode (kunci app)**: PIN 6 digit untuk membuka app saat pertama dibuka — hash tersimpan per akun (sync antar perangkat), atur/ubah/hapus di Pengaturan → Keamanan. Lupa PIN → "Lupa passcode" → keluar lalu masuk lagi untuk reset.
- **Ubah kata sandi**: Pengaturan → Kata sandi — sandi baru + konfirmasi saja (sesi aktif mengotorisasi langsung, tanpa sandi lama).

**Pencatatan keuangan**
- Rekening (kas/bank/e-wallet/kredit/investasi), kategori (seed otomatis + akun default per kategori).
- Transaksi: **masuk / keluar / transfer** (double-entry), quick-add via bottom-sheet, **edit** + **hapus (dengan konfirmasi)**; daftar dikelompokkan **per bulan** (header bulan + per hari, badge stat masuk/keluar per bulan & hari) dengan **infinite scroll** (200 per halaman).
- **Tagihan** berulang sampai bulan tertentu, **pinjaman** (lent/borrowed), **cicilan** (progres x/n), **anggaran** (vs realisasi), **target tabungan**.
- **Edit tagihan**: mengubah record sumber (nama, nominal, akun, kategori, frekuensi, jatuh tempo, batas bulan) — seluruh proyeksi bulan depan ikut berubah.
- **Pendapatan berulang** (gaji/langganan): tombol Terima (auto-catat pemasukan), Lewati (skip bulan ini), Hapus permanen; di halaman Keuangan **diproeksikan** ke tiap bulan ke depan.
- **Halaman Keuangan**: tagihan & pendapatan dikelompokkan per **bulan/tahun** (grup *collapsible*, bulan depan default tertutup, state tersimpan), header tiap bulan menampilkan **badge progress terbayar/total**, **pencarian** nama, **edit tagihan**, dan **sheet detail** untuk semua item (tagihan, pendapatan, anggaran, target).
- **Rekonsiliasi saldo**: samakan saldo tercatat dengan saldo nyata (auto catat penyesuaian).
- Dashboard: total saldo, pemasukan vs pengeluaran (labeled bulan berjalan), tagihan berikutnya, **belanja per kategori** (bulan berjalan, top 5), aktivitas terbaru, **analisis 6 bulan** (3 aktual + 3 proyeksi dengan callout surplus/defisit). Realtime.

**AI (multi-provider + kredit)**
- **Chat web** (✨ di TopBar): sesi/riwayat percakapan, lanjut/buat baru, saran cepat, bisa **input transaksi**.
- **Asisten WhatsApp** (multi-provider: Fonnte / Meta): deteksi nomor → jawab info keuangan → catat transaksi (dengan konfirmasi "YA"). Kredensial provider tersimpan terenkripsi di DB, diatur super admin.
- **Multi-provider**: Anthropic Claude / OpenAI / **OpenAI-compatible (mis. 9router via base URL kustom)**.
- **Super admin** mengelola AI (key tersimpan **terenkripsi** di DB) + melihat **penggunaan kredit** per pengguna.

**Tampilan**
- Tema **liquid glass** biru (glassmorphism), terang/gelap, animasi background.
- Mobile-first: bottom-nav, bottom-sheets, datepicker kalender, dialog konfirmasi, safe-area, **pull-to-refresh** (seret layar dari atas untuk memuat ulang).
- **PWA** installable + offline shell.

## Stack

- **Frontend:** Next.js 16 (App Router) · TypeScript · Tailwind CSS v4 · shadcn/ui (Base UI) · next-themes
- **Backend:** Supabase (Postgres, Auth, RLS, Edge Functions/Deno, Realtime, Storage, Vault)
- **AI:** abstraksi provider (Anthropic + OpenAI), tool-use keuangan, pelacakan kredit
- **WhatsApp:** multi-provider (Fonnte / Meta) — webhook → Edge Function, kredensial terenkripsi di DB

## Struktur

```
app/            # rute App Router: (auth), (onboarding), (app){dashboard,transactions,bills,
                #   keuangan(Tagihan/Pendapatan/Anggaran/Target gabung), chat, settings/*}
components/     # ui(shadcn), glass, shell, transactions, accounts, categories, bills, budgets,
                #   goals, loans, installments, keuangan, chat, settings, auth, pwa, ads
lib/            # rbac, session, format, env
utils/supabase/ # server.ts, client.ts, middleware.ts
proxy.ts        # Next 16 (middleware → proxy)
supabase/
  migrations/   # 0001_init_core … 0016_update_bill
  all_in_one.sql# gabungan seluruh migrasi (tempel sekali)
  functions/    # whatsapp-webhook, wa-test, ai-chat, ai-test, _shared (modular, untuk CLI)
  dashboard/    # ai-test.ts, ai-chat.ts (self-contained, untuk deploy via Dashboard web)
docs/DEPLOY.md   # setup & verifikasi backend lengkap
docs/VERCEL.md   # deploy web app ke Vercel
```

## Mulai

```bash
npm install
cp .env.example .env.local   # isi URL + publishable key Supabase
npm run dev                  # http://localhost:3000
```

Lalu terapkan database + deploy fungsi AI mengikuti **[`docs/DEPLOY.md`](docs/DEPLOY.md)** (migrasi `all_in_one.sql`, Vault secret, super admin, deploy Edge Functions, konfigurasi AI).

## Deploy produksi (Vercel)

Web app di-deploy ke **Vercel** (frontend saja; AI/WhatsApp tetap di Edge Function Supabase). Cukup 2 env var `NEXT_PUBLIC_*`. Panduan lengkap: **[`docs/VERCEL.md`](docs/VERCEL.md)** (CLI cepat / Git import + update URL redirect Auth).

## Mobile (Android)

App Android **native** (Jetpack Compose + Material 3, `com.evertahumanics.sefine`) ada di `android/` — bukan WebView. Backend-nya **project Supabase yang sama** dengan web: semua logika bisnis tetap di Postgres (RPC + RLS), jadi kedua klien melihat data identik. Paritas perilaku (format Rupiah, perhitungan analisis, grouping bulan) dijaga oleh **unit test** (`./gradlew :app:testDebugUnitTest`) yang mengunci hasil Android terhadap `lib/format.ts` & `lib/analysis.ts` web.

- **Iklan (AdMob)**: banner atas daftar Transaksi, native ad di tengah daftar, interstitial saat pindah ke tab "Saya" (maks 2×/sesi, jeda 30 detik), semua di-gerbang UMP consent. Kredensial via `android/secrets.properties` (gitignored).
- **Lupa kata sandi**: seluruh alur di web `/reset-password` (PKCE — tautan email hanya bisa ditukar di peramban yang memintanya).
- **Build & rilis**: lihat [`android/README.md`](android/README.md) — build pakai **JDK 17** (`/Library/Java/JavaVirtualMachines/temurin-17.jdk`; JBR Android Studio kini Java 25 dan tidak kompatibel dengan Gradle 8.13).
- Alternatif TWA/Capacitor (referensi): [`docs/ANDROID.md`](docs/ANDROID.md).

## Catatan

- **Publishable key** aman di browser (dilindungi RLS). **Service-role key** hanya di Edge Function.
- Kunci API AI per-org/platform tersimpan **terenkripsi** (`platform_ai_config`), didekripsi hanya di Edge Function.
- AI berjalan di Edge Function (cloud) → **tidak membaca `.env.local`**; key diisi di Pengaturan → Integrasi.
- Skrip bash di repo menggunakan `npm`; supabase CLI dipakai untuk DB & deploy fungsi.
