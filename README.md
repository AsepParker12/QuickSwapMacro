# QuickSwap Macro

Macro Android: begitu jari menyentuh tombol tembak asli di game, otomatis ganti ke pisau, ganti balik ke senjata,
lalu lanjut tembak. Mesin input dan pembaca sentuhan pakai Shizuku (tanpa root).

## Build
1. Upload semua isi folder ini ke repo GitHub (branch `main`).
2. Buka tab **Actions**, tunggu workflow **Build APK** selesai.
3. Download artifact `QuickSwapMacro-debug`, extract, install `app-debug.apk`.

## Pakai
1. Install dan start **Shizuku** (wireless debugging). Di Xiaomi/Redmi aktifkan juga
   **USB debugging (Security settings)**.
2. Buka app ini: tekan **Izin Shizuku** dan **Izin tampil di atas app lain**.
3. Atur jeda dan mode, tekan **Simpan & Mulai**. Panel kecil muncul di layar.
4. Buka game (landscape), tekan **ATUR** di panel, lalu tap berurutan:
   slot pisau, slot senjata, tengah tombol tembak, tepi tombol tembak (untuk ukuran area deteksi).
5. Tekan tombol tembak asli di game seperti biasa, macro jalan otomatis.

## Catatan
- Kalau muncul "Sentuhan tidak terbaca", kirim pesan setelah titik dua itu.
- Kalau layar diputar atau resolusi berubah, tekan ATUR lagi.
- Tombol MACRO: ON/OFF di panel untuk mematikan macro sementara.
