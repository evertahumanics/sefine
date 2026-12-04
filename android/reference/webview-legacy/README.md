# Referensi: kode WebView lama (tidak dikompilasi)

Direktori ini berada **di luar `app/src/`**, jadi Gradle tidak menyertakannya sama sekali —
file di sini hanya arsip bacaan, bukan bagian dari app.

## Kenapa ada di sini

App WebView sudah **diganti total** oleh versi Jetpack Compose, dan kode lamanya sudah
dihapus dari `app/src/`. Namun versi terakhir dari `MainActivity.kt` waktu itu menyimpan
pekerjaan yang tidak pernah sempat di-commit:

- penanganan `onRenderProcessGone` (WebView dibangun ulang saat renderer-nya mati — fix
  untuk crash "Channel is unrecoverably broken and will be disposed!"),
- `setRendererPriorityPolicy` supaya renderer diprioritaskan hidup selama app terlihat,
- auto-retry saat gagal memuat (menghilangkan halaman offline palsu),
- alur Google OAuth lewat Chrome Custom Tabs + deep link `sefine://callback`,
- frequency cap interstitial dan gerbang UMP consent.

File ini dipulihkan dari transkrip sesi supaya pengetahuan itu tidak hilang. **Tidak akan
bisa dikompilasi** — ia merujuk `R.layout.activity_main` dan `assets/error.html` yang sudah
dihapus.

## Relevansinya untuk app native sekarang

- **Consent UMP & frequency cap** sudah diport ke `feature/ads/AdsManager.kt` (lihat juga
  `AdViews.kt`). Yang di sini hanya versi aslinya sebagai pembanding.
- **OAuth**: app native **tidak** memakai Custom Tabs maupun deep link. Fase 2 memakai
  **Credential Manager** (ID token native), jadi alur di file ini adalah pendekatan lama
  yang sengaja ditinggalkan.
