# Preview desain LightOS — dasar sebelum Android

Preview interaktif ada di `index.html` (buka langsung di browser, atau jalankan server statis dari folder ini).

Preview ini adalah dasar pembuatan aplikasi Android. Kode Android dari prototype sebelumnya **tidak** menjadi acuan; acuan desainnya adalah preview ini.

## Keputusan desain yang dikunci dari diskusi

1. **Proporsi sama persis Light Phone III, digambar di dalam layar Infinix GT 30 Pro — tanpa frame**
   - Proporsi lebar konten virtual dipertahankan `71,5` (lebar LP III); tingginya 64% tinggi layar GT (mulai 22,5%, berakhir 86,5% — dekat rasio asli `106`), sehingga area layar bersihnya 58,9% tinggi layar GT dan daftar tools menampilkan pas 4 label yang terbaca utuh (label ke-5 tepat di luar pandangan). Ukuran teks dan jarak baris diskalakan relatif terhadap tinggi layar (satuan `cqh`) supaya jumlah label yang terlihat selalu pas 4 di ukuran perangkat berapa pun.
   - Elemen yang digambar ulang: earpiece saja. Dagu bawah dan grill speaker tidak digambar — area layar memanjang sampai bawah konten virtual. Lingkaran kamera depan tidak digambar.
   - Di mode 1:1, area layar dan strip earpiece dinaikkan 11,24% tinggi badan virtual relatif terhadap knob kiri, dan knob kiri diturunkan sehingga *tengah* knob sejajar dengan titik ke-2 (titik tengah) di kanan (dihitung dari posisi titiknya: bagian atas knob pada `calc(48.28% - 31px)` dari atas badan virtual, karena 31px adalah setengah tinggi knob). (Mode full-bleed: tidak dinaikkan, knob tetap di 25%.)
   - Tidak ada bingkai/frame badan LP III virtual; konten menyatu langsung dengan latar hitam layar GT 30 Pro.
   - Hanya satu status bar (Android/XOS di tepi atas layar). Di dalam konten LightOS tidak ada status bar kedua.
   - Preview menampilkan perangkat Infinix GT 30 Pro utuh (proporsi bodi 75,8 : 163,7) lengkap dengan frame **silver**, tombol power/volume, speaker + USB-C + SIM tray di bawah, supaya skala terhadap perangkat asli bisa dinilai. Frame ini hanya untuk keperluan preview; di aplikasi Android, layar menutupi seluruh display.
   - Di dalam layar knob/wheel virtual LP III dikembalikan (klik untuk berpindah pilihan). Di kiri/kanan atas luar perangkat tidak ada knob/trigger yang digambar.
   - Fisik GT 30 Pro tetap lebih tinggi (163,7 × 75,8 mm; layar 6,78″ 1224 × 2720) dibanding LP III (106 × 71,5 mm; layar 3,92″ 1080 × 1240). Ruang hitam layar di atas badan virtual dipakai untuk punch-hole camera dan status bar XOS; di bawah badan virtual tersisa ruang hitam untuk gesture bar.
   - Tersedia mode pembanding `Sesuaikan layar GT 30 Pro` untuk melihat versi full-bleed.

2. **Isi home mengikuti saran, dan bisa diatur di dalam aplikasi**
   - Home utama adalah daftar *tools* monochrome terkurasi, bukan grid ikon warna.
   - Di preview, menu **Pengaturan Tools** memungkinkan tampil/sembunyi tiap tool.
   - Di aplikasi Android nanti, pilihan ini disimpan lokal tanpa akun.

3. **Murni hitam-putih di permukaan utama**
   - Tidak ada ikon warna pada lampiran utama.
   - Aplikasi Android asli tetap dibuka oleh tiap tool; drawer menjadi pintu keluar ke Android penuh.

4. **Zona AI lokal di luar area layar (mockup preview, belum AI sungguhan)**
   - Area atas: strip konteks/status tipis di bawah status bar (idle: alarm & baterai; aktif: "Mendengarkan…"/"Menjawab…") dan tepat di bawahnya jawaban AI terbaru (streaming dengan kursor berkedip; berakhir di atas garis earpiece). Mengetuk panel ini membuka percakapan lengkap di dalam layar; ikon kirim berubah menjadi stop selama AI bekerja.
   - Zona bawah: baris kontrol ikon saja — Bicara (mikrofon), Kirim (pesawat kertas), dan Suara (speaker, dapat dimatikan) — dengan kolom tulis di tengahnya yang lebih lebar dan tinggi tombol yang disamakan dengan kolom tulis (Kirim berubah menjadi Stop saat AI bekerja). Tepat di atas baris kontrol tampil satu baris echo pertanyaan/perintah terakhir. Di preview ini hanya simulasi — tombol Bicara memakai contoh percakapan bergilir, jawaban teks memakai jawaban mockup sederhana, dan TTS pratinjau memakai `speechSynthesis` browser bila tersedia.
   - Di aplikasi Android nanti AI-nya lokal saja dan hanya aktif saat dipanggil. Model terpintar yang nyaman di RAM 12 GB: **Gemma 3n E4B** (kuantisasi int4, ±4–5 GB, via MediaPipe/LiteRT) sebagai default "Pintar"; pilihan ringan Gemma 3n E2B (±2–3 GB). Konteks dibatasi ±8k token dan model dilepas saat idle. Pilihan akhir tetap lewat uji di perangkat asli.
   - Zona AI disembunyikan di mode full-bleed (di mode itu layarnya penuh sampai tepi).

## Peta preview → implementasi Android (nanti)

| Elemen preview | Implementasi Android nanti |
|---|---|
| Kanvas layar GT 30 Pro hitam | Latar hitam penuh launcher |
| Konten LP III (tanpa frame, tanpa dagu/grill) | Konten digambar dengan Compose menyatu dengan latar hitam layar sampai tepi bawah konten |
| Area AI atas (mockup AI) | Strip konteks/status + percakapan AI di bawah status bar |
| Baris kontrol AI bawah (mockup AI) | Ikon Bicara/Kirim/Suara + kolom tulis; STT → model lokal streaming → teks/TTS opsional |
| Daftar tools (tampilan awal) | State awal home langsung berisi daftar tools |
| Daftar tools monochrome rata tengah (header jam/tanggal dipertahankan) | LazyColumn teks rata tengah, tebal, tanpa garis pemisah; titik scroll di kanan (titik aktif mengikuti posisi scroll: atas/tengah/bawah) |
| Wheel fisik kiri | Simulasi pemilihan item; di Android diterjemahkan ke scroll/tap |
| Pengaturan Tools | Layar konfigurasi lokal (tampil/sembunyi + urutan) |
| Semua Aplikasi | Drawer teks sebagai pintu keluar ke aplikasi Android |

## Status

- [x] Preview desain dibuat & disetujui arahnya
- [ ] Konfirmasi daftar tools default & isinya
- [x] Terjemahkan preview menjadi app Compose MVP (AI masih stub; model lokal menyusul)
- [ ] Uji di Infinix GT 30 Pro fisik (punch-hole, gesture, XOS, default-home)
