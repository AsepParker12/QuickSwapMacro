# QuickSwap Macro

Macro Android: sekali tekan tombol trigger, otomatis ganti ke pisau, ganti balik ke senjata, lalu tembak.
Mesin input pakai Shizuku (tanpa root).

## Build
1. Upload semua isi folder ini ke repo GitHub (branch `main`).
2. Buka tab **Actions**, tunggu workflow **Build APK** selesai.
3. Download artifact `QuickSwapMacro-debug`, extract, install `app-debug.apk`.

## Pakai
1. Install dan start **Shizuku** (wireless debugging atau ADB).
2. Buka app ini: tekan **Izin Shizuku** dan **Izin tampil di atas app lain**.
3. Atur jeda dan mode, tekan **Simpan & Mulai**.
4. Buka game (landscape), tekan **ATUR** di panel kecil, lalu tap berurutan:
   pisau, senjata, tombol tembak asli, tempat tombol trigger.
5. Tekan tombol merah **SWAP** untuk menjalankan macro.

## Catatan
- Tombol trigger jangan ditaruh persis di atas slot pisau, slot senjata, atau tombol tembak.
  Tap macro akan kena tombol trigger sendiri, bukan game.
- Mode tembak: tap sekali, tahan selama trigger ditekan, atau auto-fire.
- Kalau layar diputar atau resolusi berubah, tekan ATUR lagi.
