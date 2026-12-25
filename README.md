# Game Turbo

Aplikasi game booster sederhana untuk Android (Kotlin + Jetpack Compose).

## Fitur
- Daftar game pilihan sendiri dan tombol **Mulai** yang mengaktifkan booster lalu membuka game.
- **Blokir notifikasi** lewat mode Jangan Ganggu (normal atau ketat), dipulihkan otomatis setelah selesai.
- **Tutup aplikasi latar belakang** untuk melapangkan RAM.
- **Overlay** ping, jenis jaringan, RAM, suhu, dan baterai di atas game (tidak menghalangi sentuhan).
- Opsi **layar tetap menyala**.
- **Berhenti otomatis** saat keluar dari game (butuh izin Akses penggunaan).
- **Statistik**: jumlah sesi, durasi, dan ping rata-rata per game.
- **Alat game**: ketuk ikon melayang untuk membuka halaman kartu modern berisi ikon aksi cepat: Screenshot, Rekam layar, Bersihkan RAM, Jangan ganggu (nyala/mati langsung), Info overlay (tampil/sembunyi), Pengaturan, Buka Game Turbo, dan Stop booster, plus slider volume media.
- **Pengaturan tangkap layar** (di halaman Alat game > Pengaturan): format screenshot (PNG/JPG), timer (langsung/3/5 detik), resolusi rekaman (720p/1080p/asli), frame rate (30/60 fps), kualitas (hemat/standar/tinggi), dan suara (tanpa suara/mikrofon).
- **Ikon melayang**: menempel ke tepi layar dan menyelip (hanya sisi kecil yang terlihat) setelah 3 detik tanpa sentuhan. Ketuk sisi itu atau geser ke dalam untuk memunculkannya lagi; geser keluar melewati tepi untuk langsung menyembunyikannya. Ikon berwarna merah redup saat merekam.
- **Pilih game dengan ceklis**: tombol "Pilih game" membuka layar penuh berisi semua aplikasi terpasang, lengkap dengan ceklis. Yang sudah dipilih tampil paling atas.
- **Tampilan modern**: palet neon (ungu dan cyan), kartu membulat, game ditampilkan sebagai kotak (grid) dengan ikon besar.
- **Profil per game**: tekan ikon roda gigi pada kartu game untuk membuat pengaturan khusus game itu.
- **DNS cepat (Private DNS)**: pilih Cloudflare, Google, atau Quad9; DNS sistem diganti selama bermain lalu dikembalikan.

## Mengaktifkan DNS cepat
Android hanya mengizinkan aplikasi mengubah Private DNS jika diberi izin `WRITE_SECURE_SETTINGS`, yang hanya bisa diberikan lewat ADB. Sekali saja, dengan USB debugging aktif:

```
adb shell pm grant com.example.gameturbo android.permission.WRITE_SECURE_SETTINGS
```

Tanpa izin ini, fitur lain tetap berjalan normal dan DNS tidak diubah.

## Cara membuka dan menjalankan
1. Buka Android Studio (disarankan versi terbaru, mis. Ladybug atau lebih baru) lalu pilih **File > Open** dan pilih folder `GameTurbo`.
2. Tunggu **Gradle Sync** selesai (butuh internet; Android Studio akan mengunduh Gradle 8.9 dan dependensi sendiri).
3. Jika diminta, instal Android SDK 35 lewat SDK Manager.
4. Hubungkan HP (USB debugging aktif) atau jalankan emulator (Android 10 / API 29 ke atas), lalu tekan **Run**.
5. Untuk membuat APK: **Build > Build Bundle(s) / APK(s) > Build APK(s)**.

## Setelah aplikasi terpasang
Buka tab **Beranda** dan berikan izin:
- Jangan Ganggu (agar notifikasi bisa diblokir)
- Tampil di atas aplikasi lain (agar overlay muncul)
- Akses penggunaan (opsional, untuk berhenti otomatis)
- Notifikasi (Android 13+)

Lalu tambahkan game dan tekan **Mulai**.

## Struktur proyek
```
app/src/main/java/com/example/gameturbo/
  MainActivity.kt          Navigasi tab
  data/Prefs.kt            Penyimpanan game, pengaturan, statistik
  service/BoosterService.kt  Inti booster: DND, overlay, ping, auto-stop
  util/Permissions.kt      Cek dan buka halaman izin
  service/QuickPanel.kt    Ikon melayang yang menyelip ke tepi
  service/GameToolsPanel.kt  Halaman Alat game (ikon aksi cepat dan pengaturan)
  service/CaptureService.kt  Screenshot dan rekam layar (MediaProjection)
  CaptureActivity.kt       Dialog izin tangkap layar
  ui/                      Layar Compose (Beranda, Pengaturan, Statistik)
```

## Screenshot dan rekam layar
- Setiap kali Foto atau Rekam ditekan, Android menampilkan dialog izin tangkap layar (aturan sistem, tidak bisa dilewati).
- Hasil disimpan di galeri: `Pictures/GameTurbo` (screenshot) dan `Movies/GameTurbo` (video MP4; resolusi, fps, kualitas, dan suara bisa diatur).
- Game yang memblokir tangkap layar (FLAG_SECURE) akan menghasilkan gambar atau video hitam.
- Merekam layar menambah beban CPU/GPU, jadi FPS bisa sedikit turun.

## Batasan
- Aplikasi tanpa root tidak dapat benar-benar mempercepat internet. Yang tersedia adalah pemantauan ping dan mengurangi gangguan latar belakang.
- Penutupan proses latar belakang bersifat terbatas karena pembatasan Android.
- Untuk rilis di Play Store, ubah `applicationId` dan `namespace` dari `com.example.gameturbo`, serta siapkan penjelasan penggunaan izin sensitif (overlay, usage access, notification policy).

## Ide pengembangan lanjutan
- Merekam audio internal game (saat ini hanya mikrofon).
- Game Mode API dan Performance Hint API (Android 12+).

## Pembaruan
- Peringatan saat suhu baterai 43°C ke atas.
- Bersihkan RAM disembunyikan di Android 14+ (dibatasi sistem).
