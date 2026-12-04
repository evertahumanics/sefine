# Sefine — Android App (Jetpack Compose)

Aplikasi Android **native** (`com.evertahumanics.sefine`) yang dibangun ulang dengan
**Jetpack Compose** + **Material 3**, memakai project **Supabase yang sama** dengan app web.

> Versi sebelumnya adalah wrapper WebView. Itu sudah **dihapus seluruhnya** — tidak ada
> WebView lagi. Masalah tampilan yang muncul di versi WebView (layout, keyboard, scroll)
> hilang karena UI-nya sekarang benar-benar native.

## Arsitektur

Kuncinya: **backend tidak berubah sama sekali.** Semua logika bisnis ada di Postgres
(RPC + RLS), dan app web sudah memanggilnya lewat Supabase. App native memanggil project
Supabase yang sama **langsung** — jadi tidak ada server perantara, tidak ada cookie,
tidak ada deep link OAuth.

```
android/
  app/src/main/java/com/evertahumanics/sefine/
    App.kt                   # Application — init AdMob
    MainActivity.kt          # host Compose (single activity)
    core/
      data/                  # Supabase client, DTO @Serializable, repository
      format/                # Money.kt   — port lib/format.ts
      analysis/              # Analysis.kt — port lib/analysis.ts
      ui/theme/              # token warna/font/radius persis web
      ui/component/          # SefineCard, SefineButton, SefineTextField, dll.
    feature/
      auth/                  # Login, Register, Welcome (buat/gabung organisasi)
      home/                  # Beranda (dashboard) + Analisis 6 bulan
      transactions/          # Transaksi: list, detail, tambah, edit, hapus
      settings/              # Saya: profil, org, tema, privasi, keluar
      shell/                 # TopBar + BottomNav + FAB
      ads/                   # AdsManager, BannerAd, NativeAdSlot
    navigation/              # NavHost + gate sesi (login / org / app)
  app/src/main/res/
    font/                    # Geist Sans 400/500/600/700 (TTF statis)
    layout/native_ad.xml     # kreatif native ad
    mipmap-*/ , mipmap-anydpi-v26/   # launcher + adaptive icon
  secrets.properties         # KONFIGURASI (gitignored)
  keystore.properties        # signing (gitignored) — Anda buat sendiri
```

### Struktur data yang perlu diketahui

- **Uang**: kolom `numeric(18,2)` dipetakan ke `BigDecimal` — **bukan** `Double`. Tampilan
  Rupiah bulat (tanpa desimal), sama seperti web.
- **Tanggal**: kolom `date` → `LocalDate`, `timestamptz` → `Instant`.
- **Transaksi = model leg + transfer pair**: satu transfer disimpan sebagai **dua baris**
  (`transfer_debit` + `transfer_credit`) dengan `transfer_pair_id` yang sama. Daftar
  transaksi hanya menampilkan `income` / `expense` / `transfer_debit`.
- **Semua query baca** harus menghormati `deleted_at is null` (soft delete).
- **Semua data ter-scope ke organisasi** (`organization_id`), karena itu onboarding
  organisasi wajib sebelum masuk ke app.

## Build dari CLI

Toolchain di-pin ke versi yang **sudah ada di cache mesin ini** (Gradle 8.13, AGP 8.13.2,
Kotlin 2.0.21, Compose BOM 2024.12.01).

**Penting:** jangan pakai `java` sistem (masih 1.8) dan **jangan lagi** pakai JBR bawaan
Android Studio (sekarang Java 25, belum didukung Gradle 8.13 — build gagal dengan pesan
hanya berisi nomor versi). Pakai JDK 17 yang sudah terpasang di mesin ini:

```bash
export JAVA_HOME="/Library/Java/JavaVirtualMachines/temurin-17.jdk/Contents/Home"
export ANDROID_HOME="$HOME/Library/Android/sdk"

cd android
./gradlew :app:assembleDebug          # APK debug
./gradlew :app:testDebugUnitTest      # unit test (format & analysis)
./gradlew :app:lintDebug              # lint
./gradlew :app:assembleRelease        # APK release
./gradlew :app:bundleRelease          # AAB untuk Play Store
```

## Konfigurasi

`android/secrets.properties` (gitignored, sudah terisi):

```properties
SUPABASE_URL=https://<project>.supabase.co
SUPABASE_ANON_KEY=sb_publishable_…      # aman di-embed; dijaga RLS
ADMOB_APP_ID=ca-app-pub-…~…
ADMOB_BANNER_UNIT_ID=ca-app-pub-…/…
ADMOB_INTERSTITIAL_UNIT_ID=ca-app-pub-…/…
ADMOB_NATIVE_UNIT_ID=ca-app-pub-…/…
```

Saat punya akun AdMob asli, ganti empat nilai `ADMOB_*` itu; nilainya di-inject ke
`BuildConfig` saat build, jadi tidak perlu mengubah kode.

## Signing untuk Play Store

Anda perlu membuat keystore sendiri (sekali saja):

```bash
keytool -genkey -v -keystore sefine-release.jks \
  -alias sefine -keyalg RSA -keysize 2048 -validity 10000
```

Lalu buat `android/keystore.properties` (gitignored):

```properties
storeFile=../sefine-release.jks
storePassword=…
keyAlias=sefine
keyPassword=…
```

Simpan keystore itu **aman dan jangan hilang** — tanpa file itu Anda tidak bisa merilis
update untuk app yang sama. Selama file belum ada, `assembleRelease` tetap jalan tapi
menghasilkan APK/AAB **unsigned**.

## Verifikasi email

Supabase memakai server email bawaan yang **dibatasi ketat di tier gratis**, sehingga
pendaftaran baru bisa gagal karena email konfirmasinya tidak pernah terkirim. Karena itu
untuk rilis ini **"Confirm email" dimatikan** di Supabase:

> Authentication → Sign In / Providers → Email → matikan **Confirm email**

Tidak ada perubahan kode untuk ini: `AuthViewModel.signUp` menangani kedua kondisi —
kalau Supabase mengembalikan session (verifikasi mati) user langsung masuk, kalau tidak
(verifikasi hidup) muncul pesan "Cek email Anda untuk mengonfirmasi akun".

**Konsekuensi yang disadari:** siapa pun bisa mendaftar memakai alamat email orang lain,
karena kepemilikannya tidak lagi dibuktikan. Kalau nanti verifikasi mau dihidupkan lagi
tanpa kena batas kirim Supabase, pasang **SMTP sendiri** (mis. Resend/SendGrid) lalu
nyalakan "Confirm email" kembali.

## Lupa kata sandi

**Seluruh alur terjadi di web**, di halaman `/reset-password`. Tombol `Lupa kata sandi?`
di app hanya membuka halaman itu di peramban (`BuildConfig.WEB_URL`).

Kenapa tidak di dalam app: Supabase memakai **PKCE**, jadi kode otorisasi di tautan
terikat pada klien yang memintanya (verifier-nya disimpan di peramban itu). Tautan yang
dikirim ke HP tidak akan pernah bisa ditukar di app. Alternatifnya — memakai **kode 6
digit** di dalam email — butuh menambahkan `{{ .Token }}` ke template email Supabase,
dan itu **fitur berbayar**, jadi tidak dipakai.

Akibatnya pengguna harus menyelesaikan reset di **peramban yang sama** tempat ia meminta
tautan. Alur: minta tautan di `/reset-password` → buka email di perangkat itu → klik →
isi kata sandi baru → kembali ke app dan masuk.

### Yang harus disiapkan (sekali)

> Authentication → URL Configuration → tambahkan `https://<domain-web>/callback`
> ke **Redirect URLs**

App **tidak** memerlukan template email khusus, tidak perlu SMTP sendiri, dan tidak
perlu deep link.

## Login Google (belum aktif)

Rilis ini hanya email/password; **tombol Google tidak ada** di layar Masuk maupun Daftar,
dan provider `google` memang masih mati di Supabase.

Kalau nanti diaktifkan, alurnya memakai **Credential Manager** (native, ID token) — **bukan**
Custom Tabs dan **bukan** WebView. Jadi tidak ada deep link `sefine://callback`:

1. Daftarkan **OAuth Web client ID** di Google Cloud Console.
2. Aktifkan provider Google di Supabase → Authentication → Providers.
3. Daftarkan SHA-1 keystore (debug dan/atau release) di Google Cloud Console.
4. Pasang lagi tombolnya di `LoginScreen`/`RegisterScreen`.

## Iklan

`AdsManager` menggerbangi semuanya lewat **UMP consent** (`canRequestAds()`); tidak ada
iklan yang dimuat sebelum consent selesai.

| Jenis | Penempatan | Catatan |
|---|---|---|
| Banner | atas daftar Transaksi | `AdView` ukuran BANNER |
| Native ad | di tengah daftar Transaksi | kreatif dari `res/layout/native_ad.xml` |
| Interstitial | saat pindah ke tab Saya | **cap: maks 2× per sesi + jeda 30 detik** |

Aturan interstitial-nya sengaja dibatasi supaya tidak mengganggu; lihat konstanta di
`feature/ads/AdsManager.kt` kalau ingin mengubah.

## Verifikasi

- **Unit test** (`./gradlew :app:testDebugUnitTest`) mengunci paritas format Rupiah dan
  perhitungan analisis terhadap perilaku app web — 22 test, termasuk pemisah desimal koma,
  pemisah ribuan titik, dan spasi non-breaking setelah `Rp`. Kalau ini gagal, app sudah
  menyimpang dari web.
- **Emulator**: `adb install -r app/build/outputs/apk/debug/app-debug.apk`, lalu jalankan
  `adb logcat | grep -iE "FATAL EXCEPTION"` untuk memastikan tidak ada crash.
