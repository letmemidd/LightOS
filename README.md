# LightOS

LightOS adalah aplikasi launcher pengganti homescreen Android yang dibuat secara native dengan **Kotlin + Jetpack Compose**.

- Package / `applicationId`: `com.letmemidd.lightos`
- Minimum Android: Android 8.0 (API 26)
- Target SDK: 35
- Distribusi: GitHub Releases (APK universal bertanda tangan)

Package name di atas bersifat permanen. Update tanpa uninstall hanya bekerja bila package name, signing key, dan urutan `versionCode` selalu konsisten.

## Fitur saat ini

LightOS dibangun ulang dari preview desain (folder `preview/`) sebagai launcher yang meniru tampilan Light Phone III di dalam layar Infinix GT 30 Pro. MVP saat ini (terbaru 1.2.69) berisi:

- Homescreen folder: strip konteks atas (alarm berikutnya), panel jawaban AI terbaru, lima folder bawaan (Komunikasi, Kerja, Media, Waktu, Alat) + baris lingkaran “+” Folder Baru, halaman per folder dengan tombol “+” kecil di pojok kanan bawah, titik indikator per halaman, header jam/tanggal Indonesia; urutan & isi folder bisa diubah (hold-drag untuk menggeser, hold area kosong / tombol + untuk membuat & mengedit folder) dan tersimpan lokal di perangkat; proporsi header/label/baris serta posisi gear, shutter, dan sumbu kiri dikalibrasi mengikuti preview (mode kalibrasi Android di `preview/`)
- Knob virtual di tepi kiri (ketuk untuk berpindah pilihan) & tombol shutter di kanan (membuka Kamera)
- Tools membuka aplikasi sistem asli (Telepon, Pesan, Kamera, Album, Kalender, Alarm, Musik, Rute, Kalkulator, Timer, Hotspot, Game Space); Cuaca/Authenticator dan label Kerja (Absensi, Nilai, Jurnal Ajar, Materi, Soal) masih halaman keterangan
- Pengaturan: menu Tampilan (Status Bar, Jam & Tanggal, Ukuran Teks, Font Roboto/Inter/Open Sans/Sistem dengan font tertanam), Tools (tampilkan/sembunyikan tiap tool), dan Perizinan (status izin Jangan Ganggu Sistem/notifikasi/mikrofon/alarm tepat waktu/getar dengan jalan pintas ke Pengaturan Android terkait — DND, notifikasi, dan mikrofon berfungsi asli bila izin diberikan; Gestur (semua arah geser dari area jam/tanggal dan kotak echo memicu fungsi yang dipilih: Kembali, Semua Aplikasi, Pengaturan, Asisten, Notifikasi, Tools, Matikan Layar simulasi); judul subhalaman Pengaturan dapat diketuk untuk kembali; kolom kiri berisi status mini, DND, knob bermode, dan gear seperti preview), tersimpan lokal di perangkat
- Semua Aplikasi: drawer teks berisi aplikasi terpasang dengan pencarian
- Zona AI (stub): Bicara/Kirim/Suara, transkrip dan jawaban simulasi streaming yang bisa dihentikan, panel jawaban dapat dibuka menjadi percakapan penuh. Area AI disamakan dengan preview final: strip status + jawaban/notifikasi di panel atas (jawaban menghilang setelah 8 detik; notifikasi dapat dibalas via RemoteInput asli, dibuka, atau dihapus langsung), echo pertanyaan ber-outline maks 3 baris, kontrol 26dp dengan animasi 1 detik (kirim/mikrofon/speaker). Chrome kiri (kolom mini, gear) dikalibrasi terhadap area layar utama perangkat. AI lokal sungguhan menyusul setelah uji di perangkat
- Dapat dipilih sebagai launcher default lewat Pengaturan Android (kategori `HOME` pada manifest)
- Keyboard melayang ala Unexpected Keyboard di dalam aplikasi dan sebagai keyboard sistem default (lihat bagian LightOS Keyboard di bawah)

Prototype v1.0.0 (grid aplikasi generik) sudah digantikan MVP ini. Logika cek pembaruan manual di `update/UpdateChecker.kt` dipertahankan untuk dipakai lagi nanti.

## LightOS Keyboard

LightOS menyertakan keyboard sistem sendiri (**LightOS Keyboard**, locale `id-ID`) bergaya Unexpected Keyboard: tombol huruf memiliki karakter kecil di sudutnya yang didapat dengan menggeser dari tombol ke sudut itu. Pad yang sama dipakai sebagai panel melayang di dalam aplikasi — tampil otomatis saat kolom perintah di halaman AI/Agen disentuh, tanpa tombol khusus — dan sebagai IME untuk semua aplikasi. **Fitur keyboard dibekukan per v1.2.69** — versi setelahnya hanya berisi perbaikan dari hasil uji perangkat.

### Cara mengaktifkan sebagai keyboard default

1. Di LightOS buka **Pengaturan → Keyboard** (halaman khusus keyboard), lalu ketuk baris **Keyboard Sistem** (status "Pasang").
2. Di Pengaturan Android (Bahasa & masukan → Keyboard di layar / Kelola keyboard), aktifkan **LightOS Keyboard**. Langkah ini wajib: daftar "Pilih input method" hanya menampilkan keyboard yang sudah diaktifkan, jadi LightOS Keyboard tidak akan muncul di sana sebelum diaktifkan.
3. Kembali ke LightOS, ketuk baris yang sama (status "Jadikan Default") — pemilih keyboard sistem akan terbuka; pilih **LightOS Keyboard** sebagai keyboard aktif/default.

Tampilan diatur di baris **Mode Keyboard Sistem**: secara default **Menempel bawah** seperti keyboard Android biasa agar pasti tampil di semua aplikasi (tinggi diatur dengan menyeret ✥), atau **Melayang** (jendela di dasar layar, diseret lewat ✥; otomatis turun ke mode menempel bila ROM menolak jendela IME). Pengaturan tinggi, baris angka, dan perilaku enter berlaku untuk keduanya; posisi melayang terakhir tersimpan.

### Gestur dan fitur

- **Swipe sudut**: geser dari tombol ke sudutnya untuk karakter kecil (mis. atas dari `q` = `1`, bawah dari `m` = `!`); ketuk biasa mengetik huruf utama.
- **Glide typing**: geser melintasi huruf lalu angkat untuk mengetik kata dari jalur jari; tebakannya tampil live di kotak pratinjau.
- **⇧**: ketuk sekali = huruf besar berikutnya, dua kali = kunci huruf besar.
- **Spasi**: geser ◀ ▶ = pindah kursor satu karakter; geser ke bawah = `.`.
- **⌫** tekan lama = hapus beruntun; **↩** di baris pegangan = urungkan penghapusan/koreksi terakhir.
- **Kotak pratinjau** di atas baris angka menampilkan ketikan terakhir (di IME dibaca dari field aktif; ketuk untuk menyegarkan) beserta chip saran dan frasa cepat.
- **Saran & prediksi**: kamus bawaan ±1.700 kata (termasuk glosarium matematika/sekolah) plus kata yang **dipelajari dari ketikan Anda sendiri** (maks 3.000, hanya di perangkat); prediksi kata berikutnya dari trigram/pasangan terpelajar dan kolokasi bawaan; pencarian emoji ("seny" → 😊).
- **Koreksi aman**: bila "Koreksi Otomatis" aktif, tawaran koreksi muncul sebagai chip pertama dan hanya diterapkan bila diketuk — teks tidak pernah diubah diam-diam.
- **Huruf besar otomatis** di awal kalimat (dapat dimatikan).
- **📋 clipboard**: ketuk = tempel isi clipboard sekarang (sekaligus masuk riwayat, maks 10); tekan lama = panel riwayat visual untuk dipilih.
- **Frasa cepat**: frasa buatan sendiri (Pengaturan → Frasa Cepat, maks 20) tampil sebagai chip — ketuk untuk menyisipkan, tekan lama chip untuk menghapus.
- **🎤 mikrofon**: di aplikasi memakai mic bawaan LightOS; di IME memakai SpeechRecognizer `id-ID` dengan hasil parsial live.
- Halaman **simbol** (?123/ABC) dan **emoji** 😀 (64 emoji).
- **Mode satu tangan** (Kiri/Kanan, lebar 72%), **tema Gelap/Terang**, **ukuran huruf tombol**, **suara klik** dan **getaran tombol** (toggle terpisah).
- Kata terpelajar dapat dipantau, dihapus semua, dan diekspor/diimpor sebagai teks biasa (Pengaturan → Keyboard).

Semua data belajar (kata, pasangan, trigram, riwayat clipboard, frasa cepat) tersimpan hanya di perangkat dan tidak pernah dikirim keluar perangkat.

### Checklist uji perangkat (keyboard)

- [ ] Aktifkan LightOS Keyboard dan jadikan default; ketik di aplikasi lain pada mode Melayang dan Menempel.
- [ ] Seret ✥ (pindah melayang / ubah tinggi); tutup dan buka lagi — posisi harus teringat.
- [ ] Swipe sudut tiap baris; ⇧ sekali & dua kali; spasi ◀ ▶ dan `.`; ⌫ ditahan.
- [ ] Glide: kata umum dan kata terpelajar; kandidat live terlihat di pratinjau.
- [ ] Saran: awalan kata → tap chip; prediksi setelah spasi; terima/tolak chip koreksi.
- [ ] 📋: tempel, tekan lama untuk panel riwayat, pilih item; frasa cepat tap dan tekan lama hapus.
- [ ] Tema Terang, ukuran huruf Besar/Kecil, satu tangan Kiri/Kanan, suara & getar on/off.
- [ ] ↩ setelah backspace dan setelah menerima koreksi.
- [ ] 🎤 di IME (izinkan mikrofon): hasil parsial tampil saat berbicara.
- [ ] Keyboard dalam aplikasi (AI & Agen): geser spasi untuk kursor, undo, panel clipboard.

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
  ui/FloatingKeyboard.kt   pad keyboard bersama (aplikasi + IME)
  ui/LightKeyboardService.kt  LightOS Keyboard (IME sistem)
  update/              pengecekan rilis GitHub terbaru
.github/workflows/
  android-ci.yml       build debug dan unit test
  android-release.yml  build signed APK dan GitHub Release
```
