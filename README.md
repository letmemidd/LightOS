# LightOS

LightOS adalah aplikasi launcher pengganti homescreen Android yang dibuat secara native dengan **Kotlin + Jetpack Compose**.

- Package / `applicationId`: `com.letmemidd.lightos`
- Minimum Android: Android 8.0 (API 26)
- Target SDK: 35
- Distribusi: GitHub Releases (APK universal bertanda tangan)

Package name di atas bersifat permanen. Update tanpa uninstall hanya bekerja bila package name, signing key, dan urutan `versionCode` selalu konsisten.

## Fitur saat ini

LightOS dibangun ulang dari preview desain (folder `preview/`) sebagai launcher yang meniru tampilan Light Phone III di dalam layar Infinix GT 30 Pro. MVP saat ini (terbaru 1.2.5) berisi:

- Homescreen folder: strip konteks atas (alarm berikutnya), panel jawaban AI terbaru, lima folder bawaan (Komunikasi, Kerja, Media, Waktu, Alat) + baris lingkaran “+” Folder Baru, halaman per folder dengan tombol “+” kecil di pojok kanan bawah, titik indikator per halaman, header jam/tanggal Indonesia; urutan & isi folder bisa diubah (hold-drag untuk menggeser, hold area kosong / tombol + untuk membuat & mengedit folder) dan tersimpan lokal di perangkat; proporsi header/label/baris serta posisi gear, shutter, dan sumbu kiri dikalibrasi mengikuti preview (mode kalibrasi Android di `preview/`)
- Knob virtual di tepi kiri (ketuk untuk berpindah pilihan) & tombol shutter di kanan (membuka Kamera)
- Tools membuka aplikasi sistem asli (Telepon, Pesan, Kamera, Album, Kalender, Alarm, Musik, Rute, Kalkulator, Timer, Hotspot, Game Space); Cuaca/Authenticator dan label Kerja (Absensi, Nilai, Jurnal Ajar, Materi, Soal) masih halaman keterangan
- Pengaturan: menu Tampilan (Status Bar, Jam & Tanggal, Ukuran Teks, Font Roboto/Inter/Open Sans/Sistem dengan font tertanam), Tools (tampilkan/sembunyikan tiap tool), dan Perizinan (status izin Jangan Ganggu Sistem/notifikasi/mikrofon/alarm tepat waktu/getar dengan jalan pintas ke Pengaturan Android terkait — DND, notifikasi, dan mikrofon berfungsi asli bila izin diberikan; Gestur (semua arah geser dari area jam/tanggal dan kotak echo memicu fungsi yang dipilih: Kembali, Semua Aplikasi, Pengaturan, Asisten, Notifikasi, Tools, Matikan Layar simulasi); judul subhalaman Pengaturan dapat diketuk untuk kembali; kolom kiri berisi status mini, DND, knob bermode, dan gear seperti preview), tersimpan lokal di perangkat
- Semua Aplikasi: drawer teks berisi aplikasi terpasang dengan pencarian
- Zona AI (stub): Bicara/Kirim/Suara, transkrip dan jawaban simulasi streaming yang bisa dihentikan, panel jawaban dapat dibuka menjadi percakapan penuh. Area AI disamakan dengan preview final: strip status + jawaban/notifikasi di panel atas (jawaban menghilang setelah 8 detik; notifikasi dapat dibalas via RemoteInput asli, dibuka, atau dihapus langsung), echo pertanyaan ber-outline maks 3 baris, kontrol 26dp dengan animasi 1 detik (kirim/mikrofon/speaker). Chrome kiri (kolom mini, gear) dikalibrasi terhadap area layar utama perangkat. AI lokal sungguhan menyusul setelah uji di perangkat
- Dapat dipilih sebagai launcher default lewat Pengaturan Android (kategori `HOME` pada manifest)

Prototype v1.0.0 (grid aplikasi generik) sudah digantikan MVP ini. Logika cek pembaruan manual di `update/UpdateChecker.kt` dipertahankan untuk dipakai lagi nanti.

## Build lokal

Buka folder repo di Android Studio, atau jalankan dari terminal:

```bash
./gradlew :app:assembleDebug
```

Hasil debug APK berada di:

```text
app/build/outputs/apk/debug/app-debug.apk
```

Build `assembleRelease` di lokal tanpa kredensial signing akan menghasilkan APK release unsigned. APK production yang dibagikan harus dibuat oleh workflow Release dan ditandatangani dengan keystore yang sama pada setiap rilis.

## Signing melalui GitHub Secrets

Secret berikut adalah nama yang dibaca workflow release. Jangan pernah mengisi atau membagikan nilai aslinya di repo, README, issue, chat, atau log:

| Secret | Isi |
|---|---|
| `KEYSTORE_BASE64` | File `.jks` yang di-encode Base64 |
| `KEY_ALIAS` | Alias keystore, saat ini `lightos` |
| `KEY_STORE_PASSWORD` | Password keystore |
| `KEY_PASSWORD` | Password key |

Keystore dibuat sekali di komputer pemilik, dicadangkan offline di minimal dua tempat, lalu hanya Base64-nya yang ditaruh di GitHub Secrets. Workflow mendekode file tersebut di runner sementara, membangun APK, lalu runner dimusnahkan setelah selesai.

## Cara rilis versi baru

Gunakan tag GitHub dengan format:

```text
vMAJOR.MINOR.PATCH
```

Contoh untuk versi `1.0.1`:

```bash
git tag v1.0.1
git push origin v1.0.1
```

Workflow akan:

1. Memvalidasi format versi.
2. Menghitung `versionCode` dari tag: `MAJOR*10000 + MINOR*100 + PATCH` (`MINOR` dan `PATCH` harus di bawah 100).
3. Mendekode keystore dari `KEYSTORE_BASE64`.
4. Membangun `:app:assembleRelease` dengan signing production.
5. Memverifikasi signature APK dengan `apksigner`.
6. Mengunggah `LightOS-vX.Y.Z.apk` dan file `.sha256` ke GitHub Release.

`versionCode` dari tag harus selalu naik. Jangan memakai ulang nomor versi lama untuk kode yang berbeda.

## Cara pengguna mengupdate

1. Unduh APK dari GitHub Release terbaru.
2. Install langsung di atas LightOS lama; jangan uninstall terlebih dahulu.
3. Android dapat meminta izin instalasi dari browser/file manager yang digunakan.
4. Data dan status launcher dipertahankan karena package name dan signing key sama.

Catatan khusus launcher: uji selalu jalur install-over sebelum menjadikan build baru sebagai default home pada perangkat produksi.

## Struktur singkat

```text
app/src/main/java/com/letmemidd/lightos/
  MainActivity.kt
  launcher/            akses aplikasi terinstall dan role launcher default
  ui/HomeScreen.kt     homescreen Compose
  ui/theme/Theme.kt    tema Material 3
  update/              pengecekan rilis GitHub terbaru
.github/workflows/
  android-ci.yml       build debug dan unit test
  android-release.yml  build signed APK dan GitHub Release
```
