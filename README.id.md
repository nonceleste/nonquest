<p align="center"><img src="design/brand/nonquest-icon-256.png" width="96" height="96" alt="Logo nonquest"></p>

<h1 align="center">nonquest</h1>

<p align="center">Quest Discord di HP Android-mu. Pilih quest, mulai antrean, lalu letakkan HP-mu.</p>

<p align="center">
  <a href="https://github.com/nonceleste/nonquest/releases/latest"><img src="https://img.shields.io/github/v/release/nonceleste/nonquest?style=for-the-badge&amp;label=release&amp;color=3f46d6&amp;labelColor=12131a" alt="Rilis terbaru"></a>
  <a href="#cara-pasang"><img src="https://img.shields.io/badge/Android-8.0%2B-3f46d6?style=for-the-badge&amp;labelColor=12131a&amp;logo=android&amp;logoColor=white" alt="Android 8.0 atau lebih baru"></a>
  <a href="https://discord.gg/aBjZRuzmFA"><img src="https://img.shields.io/badge/Discord-Gabung-3f46d6?style=for-the-badge&amp;labelColor=12131a&amp;logo=discord&amp;logoColor=white" alt="Gabung ke server Discord"></a>
</p>

<p align="center"><a href="README.md">English</a> | Indonesia</p>

## Cara kerjanya

| Langkah | Yang terjadi |
|---|---|
| **1. Pilih** | Buka profil untuk melihat quest, hadiah, dan Orbs yang dikirim Discord untuk akun itu. Pilih satu atau beberapa sekaligus. |
| **2. Antrekan** | nonquest mengikuti semua quest pilihanmu dulu, menangani batas ikut Discord dengan hitung mundur, lalu menjalankannya satu per satu — tetap jalan saat layar mati. |
| **3. Klaim** | Saat hadiah siap, tombol Klaim membuka Discord (atau halaman di dalam nonquest, diingat per profil) langsung di quest-nya. Kamu yang menekan Klaim dan mengisi captcha. |

<p align="center">
  <img src="docs/images/profile-id.webp" width="185" alt="Profil dengan saldo Orbs dan quest yang terbuka">
  <img src="docs/images/quests-id.webp" width="185" alt="Kartu quest dengan hadiah, durasi, dan tanggal berakhir">
  <img src="docs/images/join-id.webp" width="185" alt="Langkah ikut, jalan, dan klaim, dengan quest yang masih harus diikuti">
  <img src="docs/images/queue-id.webp" width="185" alt="Antrean dengan quest yang berjalan, kecepatan video, dan yang berikutnya">
</p>

<p align="center"><sub>Quest asli dari Discord per 26 Desember 2026, dengan akun contoh. Gambar game milik penerbitnya.</sub></p>

## Sebelum memakai

> [!WARNING]
> Discord tidak mengizinkan otomatisasi quest. Pemberitahuan di bawah ini dikirim ke akun dengan aktivitas quest tidak wajar, dan quest-nya bisa dibatasi kalau terus terjadi. Ini bisa terjadi di semua jenis quest, termasuk quest Tonton. Kalau kamu menerimanya, berhenti memakai nonquest. Risiko pemakaian nonquest kamu tanggung sendiri.

<p align="center"><img src="docs/images/discord-notice.webp" width="640" alt="Quest Activity Notice dari Discord: memakai skrip, alat, atau cara lain untuk memalsukan penyelesaian Quest melanggar kebijakan Inauthentic Engagement, dan akses Quest bisa dibatasi kalau terus terjadi."></p>

<p align="center"><sub>Pemberitahuan asli dari Discord. Baca <a href="https://discord.com/safety/platform-manipulation-policy-explainer">kebijakan Discord</a>.</sub></p>

## Fitur lainnya

<p align="center">
  <img src="docs/images/global-id.webp" width="195" alt="Quest global per negara, menampilkan yang ada di akunmu dan yang hanya bisa dilihat">
  <img src="docs/images/status-id.webp" width="195" alt="Pengaturan status Discord dengan urutan game, musik, dan quest">
  <img src="docs/images/activity-id.webp" width="195" alt="Dialog izin dan risiko sebelum quest aktivitas dijalankan">
</p>

| Fitur | Rincian |
|---|---|
| **Quest global** | Daftar publik opsional dari `discordquest.com` (mati secara bawaan) yang bisa disaring per negara. Quest di luar akunmu ditandai hanya bisa dilihat. |
| **Status Discord** | Status opsional untuk menampilkan game isianmu, game yang sedang dimainkan, musik yang kamu dengar (dengan sampul album), atau nonquest selama quest berjalan. Geser untuk mengatur prioritas. |
| **Kecepatan video** | Quest Tonton berjalan di `1x` secara bawaan, atau `2x` / `4x` dengan risiko akun lebih besar. Otomatis turun ke `1x` jika Discord menolak progres yang lebih cepat. |
| **Multi-profil** | Tiap profil menyimpan sesi Discord terpisah di HP-mu, satu aktif pada satu waktu, lengkap dengan pilihan tempat klaim per profil. |
| **Notifikasi** | Pembaruan sisa waktu selama quest berjalan, pemberitahuan selesai, pengingat batas ikut, info quest baru, dan peringatan sebelum hadiah hangus. |
| **Panduan lebih aman di PC** | Quest Main juga menampilkan langkah menyelesaikannya di komputer daripada mengaku sebagai aplikasi desktop di HP. |
| **Pembaruan terverifikasi** | Mengecek rilis GitHub dan memasang hanya setelah kamu setuju, dengan verifikasi file APK dan tanda tangan sertifikat. |

## Dukungan jenis quest

| Jenis quest | Di HP (nonquest) | Risiko & catatan |
|---|---|---|
| **Tonton** | Jalan di nonquest (`1x`, `2x`, atau `4x`) | Risiko lebih rendah di `1x`; lebih tinggi di `2x` / `4x` (otomatis turun ke `1x` jika ditolak) |
| **Main** | Jalan di nonquest (waktu nyata) | Risiko lebih tinggi — mengaku sebagai aplikasi desktop; panduan PC juga tersedia |
| **Stream** | Sudah tersedia (waktu nyata) | Belum terkonfirmasi dengan quest asli |
| **Aktivitas** | Jalan atas permintaan setelah dialog persetujuan | Risiko lebih tinggi — izin sementara dicabut kembali setelahnya; belum terkonfirmasi dengan quest asli |
| **Khusus konsol** | Ikut di nonquest, main di Xbox atau PlayStation | Discord menolak progres konsol dari HP |
| **Pencapaian** | Ikut di nonquest, main di dalam game | Diselesaikan manual di game-nya |

## Cara pasang

Membutuhkan **Android 8.0 (API 26)** atau lebih baru.

1. Unduh APK terbaru dari [Releases](https://github.com/nonceleste/nonquest/releases).
2. Buka file APK dan izinkan pemasangan dari browser atau pengelola file.
3. Buka profilmu di nonquest, ketuk **Login**, lalu masuk di halaman Discord sendiri.
4. Saat memulai antrean pertama, izinkan notifikasi dan aktivitas latar belakang. Keduanya bisa diubah nanti di **Lainnya > Quest**.

> [!TIP]
> Di HP Infinix, Xiaomi, OPPO, vivo, dan sejenisnya, aktifkan juga **Autostart** untuk nonquest agar sistem tidak menghentikan antrean saat layar mati.

## Privasi

- **Kredensial tetap di Discord.** Kamu login di halaman resmi Discord. nonquest tidak pernah menyimpan password maupun token; token yang kamu tempel langsung diteruskan ke halaman Discord.
- **Profil terpisah.** Tiap profil menyimpan sesi WebView lokalnya sendiri di HP-mu, terpisah dari profil lain.
- **Tanpa server nonquest atau analitik.** Secara bawaan aplikasi hanya menghubungi Discord dan GitHub (untuk cek pembaruan). Fitur opsional hanya menghubungi layanan berikut:

| Fitur opsional | Layanan yang dihubungi | Data yang dikirim |
|---|---|---|
| Quest global | `discordquest.com` | Hanya permintaannya saja (dicek setiap 2 jam saat aktif) — tanpa data akun dan tanpa negara |
| Quest aktivitas | Server aktivitas di `discordsays.com` | Kode otorisasi untuk izin akun sementara dan pencapaian yang selesai; izin dicabut kembali setelahnya (disertai peringatan jika pencabutan gagal) |
| Musik di status Discord | Apple (katalog iTunes) | Judul lagu dan artis, untuk mencari sampul album |
| Cari game / status game | Google Play, Apple, atau Microsoft | Kata pencarian, nama paket game terpasang, atau ID produk Xbox (plus wilayah perangkat untuk Apple) untuk mencari nama dan gambarnya |
| Gambar sendiri di status | `catbox.moe` (penyimpanan gambar publik) | File gambar tersebut, karena Discord hanya menampilkan gambar dari URL publik |

## Build dari sumber

Membutuhkan **Android Studio (SDK 35)** dan **Node.js 22+**.

```sh
node engine/build.js
node --test "engine/tests/*.test.js"
./gradlew testDebugUnitTest assembleDebug
```

Riwayat rilis lengkap ada di [CHANGELOG.md](CHANGELOG.md), dan penjelasan arsitektur ada di [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Kontributor

Terima kasih untuk semua yang membantu membangun dan menyempurnakan nonquest.

<p>
  <a href="https://github.com/nonceleste/nonquest/graphs/contributors">
    <img src="https://contrib.rocks/image?repo=nonceleste/nonquest" alt="Kontributor nonquest">
  </a>
</p>

| Mau ikut membantu? | Tujuan |
|---|---|
| Lapor bug atau saran fitur | [GitHub Issues](https://github.com/nonceleste/nonquest/issues) |
| Bertanya atau gabung komunitas | [Server Discord nonquest](https://discord.gg/aBjZRuzmFA) |
| Kirim kode atau terjemahan | [CONTRIBUTING.md](CONTRIBUTING.md) & [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md) *(bahasa Inggris)* |
| Lapor celah keamanan secara privat | [SECURITY.md](SECURITY.md) |

## Lisensi

Berlisensi **GPL-3.0 dengan syarat atribusi** ([LICENSE](LICENSE), [NOTICE.md](NOTICE.md)). Kamu boleh memakai, mempelajari, mengubah, dan membagikan nonquest. Kalau kamu membagikan ulang atau membuat versi ubahan, kredit asli harus tetap ada, perubahanmu ditandai, dan kode sumbernya tersedia dengan lisensi yang sama.

nonquest tidak berafiliasi dengan atau didukung oleh Discord.
