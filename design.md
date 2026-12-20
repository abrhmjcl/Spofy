# Spofy vs Spotify (`9.1.64.1676`) — Full-Scroll Measured UI/UX Audit (`design.md`, Round 2)

> **Output B (`/antislop-pixel`)** berdasarkan tangkapan layar menyeluruh (atas → bawah) dari **Spotify `9.1.64.1676`** pada perangkat fisik **Samsung Galaxy A52 (`SM-A525F`, `1080×2400`, `420 dpi`)**, dibandingkan langsung terhadap **Spofy terbaru (`v30`)** yang sudah diverifikasi di `emulator-5554` (`FLAG_SECURE` dilepas, navbar clearance dinamis aktif).
>
> **Cakupan & Pengecualian:**
> - **Nav bar bawah Liquid Glass Spofy** tetap dipertahankan sebagai ciri khas.
> - **Tab `Premium` diabaikan** sesuai instruksi pengguna.
> - Pengecualian sebelumnya tetap dihormati: tanpa `Klip` & `Ikuti` di halaman Artis, tanpa `Bagikan` & pil mood (`Sedih`, `Murung`, dsb.) di `Lagu yang Disukai` / `Playlist`, tanpa data pendengar bulanan atau kredit fiktif.

---

## 1. Environment, Scroll Verification & Deviations

| Field | Value |
|---|---|
| Device | `SM-A525F` (Samsung Galaxy A52), Android 14 (`RR8R30DA64Y`) |
| Canvas | `1080×2400` px, `420 dpi` (≈ `2.625×` density / `411×914 dp`) |
| Reference App | `com.spotify.music` `9.1.64.1676` |
| Target App | `com.spofy.app` (`v30`, `D:\Spofy\Spofy.apk`, `26,021,336` byte) |
| Raw Captures | Round 2: `D:\Spofy\.antislop-pixel\phone_v2\` (`63` PNG) · Round 1 Artist: `D:\Spofy\.antislop-pixel\phone\` |
| MD5-Verified Bottoms | **Cari Browse** (`sp2_search_4.png` == `sp2_search_5.png`, `E55AA971`) · **Koleksi Kamu** (`sp2_lib_3.png` == `sp2_lib_4.png`, `DEE403B7`) · **Now Playing** (`sp2_np_2.png` == `sp2_np_3.png`, `A596ADB9`) · **Album Detail** (`sp2_art_3.png` == `sp2_art_4.png`, `4E80042F`) |
| Deviations | **1)** Feed **Home** Spotify bersifat sangat panjang/dinamis (`sp2_home_0.png`..`sp2_home_12.png`, 13 frame gulir unik mencakup seluruh blok utama hingga kartu `Lainnya seperti For Revenge`). **2)** `Lagu yang Disukai` (`131` lagu) dan `Inggris` direkam di atas, tengah (sticky header), dan dekat bawah; tidak seluruh 131 baris diambil satu per satu. **3)** Halaman `For Revenge` bagian bawah (`Fans juga suka`) merujuk ke `phone/sp_artist_4.png` dari Round 1 karena tap `Tentang artis` pada Round 2 membuka **Album** `Doo-Wops & Hooligans` (memberi cakupan penuh layar Album hingga `©/℗`). **4)** Layar **Full-Screen Lyrics** dan daftar **Antrean (`Queue`)** belum tertangkap di Round 2 (tap jatuh ke `Tampilkan lirik` saat posisi sedikit bergeser dan `Tambahkan ke Antrean`, yang justru menangkap toast putih `"Ditambahkan ke Antrean | Buka"`, modal `Buat`, serta modal `Lihat kredit lagu` di `sp2_queue_ok.png`). **5)** Banner `"Koneksi lambat"` milik Spotify dan tab `Premium` diabaikan. **6)** Pesan/nama kontak pribadi pada `sp2_settings_drawer.png` tidak disalin ke spesifikasi. |

### Indeks Bukti Screenshot Round 2 (`phone_v2\`)
- **Home (13 frame gulir penuh):** `sp2_home_0.png` .. `sp2_home_12.png`
- **Cari (Browse penuh sampai bottom + Riwayat + Hasil):** `sp2_search_0.png` .. `sp2_search_5.png`, `sp2_np_lyric_card.png` *(tile tengah `Indie`, `Hip Hop`, `Temukan`)*, `sp2_search_recent_full.png`, `sp2_search_typed_full.png`
- **Koleksi Kamu (penuh sampai bottom):** `sp2_lib_0.png` .. `sp2_lib_4.png`
- **Lagu yang Disukai (atas, sticky mid, bawah):** `sp2_liked_0.png`, `sp2_liked_mid.png`, `sp2_liked_bot.png`
- **Playlist `Inggris` (atas, sticky mid, bawah):** `sp2_pl_0.png`, `sp2_pl_mid.png`, `sp2_pl_bot.png`
- **Now Playing (atas, sticky mini-header + progress hairline, bottom `Jelajahi`):** `sp2_np_0.png` .. `sp2_np_3.png`, `sp2_np_check.png`, `sp2_lyr_0.png`, `sp2_lyr_bot.png`
- **Bottom Sheet Menu Lagu `⋮` (penuh sampai bawah):** `sp2_track_menu.png`, `sp2_track_menu_bot.png`
- **Bottom Sheet Kredit (`Komposisi & Lirik`, `Produksi & Teknis`):** `sp2_queue_ok.png`, `sp2_queue_ok_bot.png`
- **Modal `Buat` (Playlist / Kolaboratif / Blend) & Toast Putih:** `sp2_queue_real.png`, `sp2_true_queue.png`
- **Album Detail `Doo-Wops & Hooligans` (loading → sticky header → `©/℗` bottom):** `sp2_art_0.png` .. `sp2_art_4.png`
- **Drawer Profil & Pengaturan:** `sp2_settings_drawer.png`
- **Artis `For Revenge` (Round 1 `phone\`):** `sp_artist_1.png` .. `sp_artist_4.png`

---

## 2. Measured Color Tokens & Verified WCAG AA Contrast

| Token | Measured Hex (Spotify `SM-A525F`) | Sample Coordinate | Spofy Current (`v30`) | Status |
|---|---|---|---|---|
| Canvas background (Home/Search/Library/Album) | `#121212` | `sp2_home_0 (10,500)`, `sp2_lib_0 (900,1800)`, `sp2_art_2 (900,1650)` | `#121212` | Match |
| Bottom Sheet bg (`⋮` Menu / Kredit) | `#1F1F1F` | `sp2_track_menu_bot (900,1000)`, `sp2_queue_ok (900,800)` | `colors.surface` | Dekat |
| Primary Brand Accent | `#1ED760` | Play FAB & active chips | `#1ED760` | Match |
| Liked Hero Top | `#24337D` | `sp2_liked_0 (60,20)` | `#24337D` | Match |
| Liked Sticky Scrolled Bar | `#2C3C85` | `sp2_liked_mid (250,150)` | `#2C3C85` | Match |
| Playlist Hero Top (Dark) | `#454545` → `#353535` | Round 1 `sp_05_playlist` | `#3E3E3E` | Match |
| Verified Artist Badge | **`#C5F0C9`** | Round 1 `sp_search_typed` / `sp2_np_2` | **`#C5F0C9`** (Dark) / `#0F7B34` (Light) | Match |
| `Tentang artis` Card bg | `#282828` | `sp2_np_2 (540,700)` | `#282828` | Match |
| `Kredit` Card bg | `#292929` | `sp2_np_2 (540,1150)` | *(belum ada data kredit)* | Info |
| Search Tile — Netflix / Disney | `#E61E32` / `#2D46B9` | `sp2_search_4 (150,420) / (650,420)` | Palet tile cerah | Dekat |
| Search Pill (unfocused) | `#FFFFFF` | `sp2_search_0 (800,310)` | `#FFFFFF` | Match |
| Adaptive NP Sticky Bar (Sekuat Hatimu) | `#4A0000` | `sp2_np_1 (540,150)` | Adaptive ambient bg | Dekat |
| Adaptive Album Sticky Bar (Doo-Wops) | `#402C0A` | `sp2_art_1 (250,150)` | `#121212` / overlay | Gap |
| Adaptive Album Preview Card (Nidji) | `#611515` | `sp2_home_12 (540,1520)` | *(belum ada kartu preview)* | Info |
| Snackbar Toast (`Ditambahkan ke Antrean`) | `#FFFFFF` bg / `#000000` teks / `#00803E` aksi | `sp2_true_queue.png` | Dark pill banner | Beda gaya |

### Verified Contrast Check (`>= 4.5:1`)
| Pair | Ratio | WCAG AA |
|---|---|---|
| `#FFFFFF` on `#121212` (Canvas) | `18.73:1` | PASS |
| `#FFFFFF` on `#1F1F1F` (Bottom Sheet) | `16.48:1` | PASS |
| `#B3B3B3` on `#1F1F1F` (Secondary Sheet) | `7.86:1` | PASS |
| `#FFFFFF` on `#24337D` (Liked Hero Top) | `11.38:1` | PASS |
| `#FFFFFF` on `#2C3C85` (Liked Sticky Bar) | `10.04:1` | PASS |
| `#FFFFFF` on `#3E3E3E` (Spofy Playlist Hero) | `10.70:1` | PASS |
| `#FFFFFF` on `#282828` (`Tentang artis`) | `14.74:1` | PASS |
| `#FFFFFF` on `#292929` (`Kredit`) | `14.55:1` | PASS |
| `#000000` on `#1ED760` (Play FAB) | `10.94:1` | PASS |
| `#C5F0C9` on `#121212` (Verified Badge) | `14.88:1` | PASS |
| `#C5F0C9` on `#282828` (Verified on Card) | `11.71:1` | PASS |
| `#FFFFFF` on `#611515` (Album Preview) | `12.91:1` | PASS |
| `#FFFFFF` on `#4A0000` (NP Sticky Red) | `16.26:1` | PASS |
| `#FFFFFF` on `#402C0A` (Album Sticky Gold) | `13.27:1` | PASS |
| `#000000` on `#FFFFFF` (Toast / Pill) | `21.00:1` | PASS |
| `#00803E` on `#FFFFFF` (Toast Action) | `5.05:1` | PASS |

---

## 3. Status Perbandingan Setelah `v30` (Sudah Sama vs Masih Beda)

### Sudah Identik / Terselesaikan di `v30`
- **Home Quick-Pick:** Label **`Lagu yang Disukai`** langsung membuka overlay Favorit, teks **`Tampilkan semua`**.
- **Verified Artist Badge:** Hijau mint **`#C5F0C9`** (Dark) / **`#0F7B34`** (Light) di Cari, Artis, dan Now Playing.
- **Cari `Baru Diputar`:** Ikon **`⊕`** / centang hijau di kiri `×` khusus baris lagu/playlist (tidak di baris artis).
- **Artis `Populer`:** Ikon centang hijau **`✓`** di kiri `⋮` untuk lagu yang tersimpan di `Lagu yang Disukai`.
- **Lagu yang Disukai:** Hero `#24337D` → `#1B244A` + sticky scrolled bar **`#2C3C85`** + floating emerald Play FAB.
- **Playlist Hero:** Gradien gelap abu-abu netral hangat **`#3E3E3E`** + sticky toolbar + Play FAB.
- **Now Playing:** Kartu **`Tentang artis`** (`#282828` + lencana `#C5F0C9`, klik ke halaman artis).
- **Bottom Clearance:** Diukur dinamis via `onSizeChanged` (`FloatingMiniPlayerDock` + `FloatingGlassBottomNavBar` + `WindowInsets.navigationBars`) sehingga item paling bawah di semua tab tidak lagi terpotong.

### Gap Baru yang Terungkap dari Gulir Penuh Round 2
| Prioritas | Layar & Bukti | Perbedaan vs Spotify `9.1.64.1676` | Catatan / Batasan Data |
|---|---|---|---|
| **Tinggi** | **Hasil Pencarian** (`sp2_search_typed_full.png`) | Urutan aksi kanan pada **hasil pencarian** adalah **`⋮` di kiri, lalu `⊕` / centang hijau `✓` di ujung kanan** (berbeda dengan `Baru Diputar` yang menaruh `⊕` di kiri `×`). | Bisa disamakan langsung di `SearchScreen.kt` (risiko rendah). |
| **Tinggi** | **Now Playing Scroll** (`sp2_np_1.png`) | Saat Now Playing di-scroll turun, muncul **sticky compact mini-header** di atas (judul + artis + `✓` + `▶` + **garis tipis progress putih** di tepi bawah header) dengan warna dominan artwork (`#4A0000` / `#402C0A`). | Sangat meningkatkan UX saat membaca `Lirik Langsung` / `Tentang artis`. |
| **Sedang** | **Album Detail** (`sp2_art_0.png`..`sp2_art_2.png`) | Sticky header album berwarna adaptif artwork (`#402C0A`) + Play FAB hijau menggantung; footer menampilkan ringkasan **`10 lagu • 35 mnt`**, **`Lainnya dari [Artis]`**, dan info rilis/label (`Album • 11 Mei 2010`). | Ringkasan jumlah & durasi mudah dihitung dari data asli; `©/℗` hanya ditampilkan bila tersedia dari sumber. |
| **Sedang** | **Lagu yang Disukai / Playlist Header** (`sp2_liked_0.png`, `sp2_pl_0.png`) | Spotify hanya memunculkan kotak `Cari di lagu yang disukai` saat user menarik ke atas (overscroll); pada tampilan istirahat, hero terlihat lebih ringkas. | Opsional — mempertahankan bar cari terlihat langsung di Spofy justru lebih cepat dipakai. |
| **Sedang** | **Home Scroll Bawah** (`sp2_home_0.png`, `sp2_home_3.png`, `sp2_home_6.png`, `sp2_home_12.png`) | Memiliki blok: **`Album dari lagu yang kamu suka`**, **`Lainnya seperti [Avatar Artis]`** (dengan kartu `RADIO` / album preview `Pratinjau album` + `⊕` + `▶`), **`Artis populer`** (avatar bulat), dan **`Terbaik dari artis` (`THIS IS`)**. | Hanya buat seksi yang datanya benar-benar bisa diambil dari katalog online/lokal. |
| **Sedang** | **Artis `Populer` Parser** (`v29_artist.png`) | Pada Spofy emulator, 3 lagu teratas `Denny Caknan` menampilkan `"Unknown Artist"` dari parser backend sumber online. | Perlu perbaikan di parser backend Innertube/YouTube Music, bukan di UI. |
| **Rendah** | **Kartu `Lirik` Preview** (`sp2_lyr_bot.png`) | Warna kartu mengikuti warna dominan artwork (coklat keemasan/merah tua) dan tombol **`Tampilkan lirik`** berupa pil **putih solid** dengan teks hitam (`21.00:1`). | Mudah disesuaikan di `NowPlayingSheet.kt`. |
| **Rendah** | **Toast / Snackbar** (`sp2_true_queue.png`) | Spotify memakai toast putih (`#FFFFFF`, teks hitam `#000000`, aksi hijau `#00803E` **`Buka`**). | Spofy saat ini memakai pill gelap agar selaras tema Liquid Glass — opsional. |
| **Rendah** | **Track `⋮` Sheet** (`sp2_track_menu_bot.png`) | Latar `#1F1F1F`, urutan item: `Tambahkan ke playlist`, `Hapus dari playlist ini`, `Tambahkan ke Antrean`, `Buka Antrean`, `Buka album`, `Buka artis`, `Pengatur waktu tidur`, `Lihat kredit lagu` *(abaikan `Bagikan` & `Kode Spotify`)*. | Cocok untuk dirapikan saat menambah fitur `Pengatur waktu tidur`. |
| **Rendah** | **Koleksi Kamu** (`sp2_lib_0.png`) | Tombol toggle Grid (`4 kotak`) di kanan baris `Terakhir`, serta 4 baris utilitas di bawah (`Tambahkan artis` lingkaran `+`, dsb.). | Spofy sudah memiliki utilitas impor lokal & offline yang relevan. |
| **Rendah** | **Modal `Buat` & Drawer** (`sp2_queue_real.png`, `sp2_settings_drawer.png`) | Drawer menampilkan `Lihat profil`, `Baru Diputar`, `Info Terkini`, `Pengaturan dan privasi`. | Spofy sudah selaras secara struktur (`Baru Diputar`, `Profil`, `Pengaturan`). |
