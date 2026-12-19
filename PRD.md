# Product Requirements Document & System Design Specification: Spofy

---

## 1. Document Control & Project Charter

| Field | Specification |
| :--- | :--- |
| **Project Name** | Spofy (Personal Android Music, Lyrics & Audio Studio APK) |
| **Application ID** | `com.spofy.app` (namespace & application ID) / Display Name: `Spofy` |
| **Version & Status** | v2.0 (Revised Architecture for Personal Sideload APK) |
| **Mode, Tier & Focus** | Engineering Mode, Tier 2 (Mobile Media App), Unified PRD + Design Blueprint |
| **Target Platform(s)** | Android Mobile & Tablet (`minSdk = 26` / Android 8.0, `targetSdk = 35` / Android 15) |
| **Distribution Scope** | Private / Personal APK sideload and private GitHub builds (not submitted to Google Play Store) |
| **Tech Stack** | Kotlin 2.0, Jetpack Compose (Material 3 + Apple Liquid Glass Chrome), Media3 (`ExoPlayer` + `MediaSessionService`), Room SQLite (KSP), OkHttp/Retrofit, WorkManager, DataStore, optional C++17 NDK (`Oboe` + `Signalsmith Stretch`) |
| **Design Dials & Theme** | `ENERGY 2 / RHYTHM 2 / MOTION 2` (Dual Light Cool Quartz `#F4F4F8` + OLED Dark Obsidian `#050508`, Accent Soundtrack Ruby `#C21D32` / `#FF6477`) |
| **Audience** | Personal daily listener, karaoke singer, and hobbyist DJ mixer on personal Android devices |

---

## 2. Executive Summary, Problem Framing & KPIs

### 2.1 Problem Statement
* **Current Pain (v1.0 Architecture):** Baseline v1.0 ditargetkan untuk distribusi publik dengan mengandalkan API terbuka gratis (Audius, Jamendo, Internet Archive) dan fokus streaming lossless. Akibatnya, hasil pencarian dan chart tidak menampilkan katalog artis dan lagu studio resmi yang dikenal pengguna, melainkan didominasi musik indie acak, rekaman live, dan remix tidak resmi. Selain itu, penggunaan FFmpeg LGPL kustom di atas Oboe sebelum ada pemutar inti yang berfungsi menambah beban integrasi yang tidak dibutuhkan untuk pemakaian pribadi.
* **Root Cause:** Tidak ada penyedia API streaming musik legal-gratis yang membuka katalog musik komersial penuh kepada aplikasi pihak ketiga. Memaksakan kompatibilitas Play Store dan pipeline lossless kustom justru mengorbankan kelengkapan katalog lagu nyata.
* **Impact:** Pengguna tidak menemukan lagu sehari-hari yang ingin diputar, sedangkan fitur unggulan seperti lirik karaoke sinkron, equalizer, cache offline, dan mixer dua dek tidak terpakai karena katalognya tidak relevan.

### 2.2 Product Vision
Spofy v2.0 adalah pemutar musik Android pribadi tanpa iklan dan tanpa biaya server (`Rp 0`) yang menggabungkan katalog musik resmi dari YouTube Music (via protokol InnerTube / `NewPipeExtractor` dengan filter lagu studio agar bebas remix acak) serta pustaka audio lokal perangkat (`MediaStore` / SAF), ditenagai oleh mesin pemutaran Media3 (`ExoPlayer`), lirik karaoke sinkron per kata/baris (YouTube Music + LRCLIB + file `.lrc`/`.elrc`), equalizer 5-band, dan studio Dual-Deck Mixer pada fase lanjutan, dibalut antarmuka Material 3 Jetpack Compose bergaya Apple Liquid Glass.

### 2.3 Measurable KPIs
* **Catalog & Search Relevance (`P0`):** Pencarian katalog online memprioritaskan hasil kategori `Songs` dan `Albums` (Art Tracks / kanal resmi artis), memisahkan hasil `Videos` / remix komunitas ke tab terpisah; pencarian lokal Room selesai dalam `< 50 ms` untuk `<= 10.000` track.
* **Playback & Reliability (`P0`):** Cold start pemutaran lagu tersimpan atau stream pertama dimulai setelah resolusi URL selesai tanpa crash; pemutaran latar belakang bertahan melewati kunci layar dan perpindahan jaringan Wi-Fi/seluler lewat `MediaSessionService` + exponential backoff pada error `403/429/503`.
* **UX, Accessibility & Motion (`P0`):** 100% pasangan warna pada tema Light dan OLED Dark memenuhi kontras teks normal `>= 4.5:1` dan komponen UI `>= 3.0:1`; seluruh target sentuh minimal `48 x 48 dp` dengan jarak `>= 8 dp`; animasi berjalan pada layer GPU (`graphicsLayer`) tanpa relayout per frame dan patuh pada `ANIMATOR_DURATION_SCALE == 0f`.
* **Mixer & DSP Safety (`P1`):** Master limiter mengunci puncak sinyal pada `<= -0.3 dBFS` (`|y[n]| <= 0.966` dalam `Float32`); transisi Automix dibatasi `<= 25%` dari durasi lagu terpendek (`4..24 detik`).

---

## 3. Scope Boundaries & Prioritization

### 3.1 Prioritized Scope Matrix (MoSCoW)

| Priority | Definition | Modules / Features (`FR-XX`, `SCR-XX`) |
| :--- | :--- | :--- |
| **Must-Have (`P0` - Core Player)** | Wajib jalan agar APK pribadi layak dipakai harian | Katalog YouTube Music terfilter artis/lagu resmi + Home/Charts/Search (`FR-01`, `FR-02`), Streaming & Local Playback via Media3 `ExoPlayer` + `MediaSessionService` + 5-Band EQ + Loudness Normalization (`FR-03`, `FR-04`), Lirik Karaoke Sinkron + Bluetooth Latency Calibration (`FR-05`), Pustaka Lokal `MediaStore`/SAF + Playlist + Queue Reordering (`FR-06`), 2-Level Hex Offline Cache + LRU Quota (`FR-07`), Shell Material 3 Liquid Glass 3-Breakpoint (`SCR-01`..`SCR-05`, `SCR-07`, `SCR-08`). |
| **Should-Have (`P1` - Studio & Mixer)** | Nilai pembeda lanjutan di Phase 3 | Dual-Deck Audio Mixer (`EQUAL_POWER`, `EQ_BASS_SWAP`, `LINEAR`, `HARD_CUT`) (`FR-08`, `SCR-06`), On-Device BPM/Cuepoint Analyzer & Automix (`FR-09`), Mid-Side Basic Vocal Reducer (`FR-10`), Offline Mix Bounce via WorkManager (`WAV_PCM` / `M4A_AAC` / `OPUS_256` / `FLAC_16`) (`FR-11`). |
| **Could-Have (`P2` - Power-User)** | Penyempurnaan opsional setelah P1 stabil | `Signalsmith Stretch` C++ pitch-preserving time-stretch via NDK (`0.75x..1.35x`), sinkronisasi server pribadi opsional (`OpenSubsonic` / `Navidrome`), import/export backup database Room JSON lokal. |
| **Won't-Have (Out-of-Scope)** | Dikeluarkan secara eksplisit dari rilis ini | Google Play Store publishing & Play Billing, Google Drive OAuth `drive.readonly` (terlalu rumit karena Restricted Scope & token kedaluwarsa), klaim bit-perfect lossless untuk stream online, integrasi Spotify/Apple/TIDAL SDK ber-DRM, AI neural stem separation (Demucs/Spleeter) berat on-device, akun cloud milik developer / telemetry server. |

### 3.2 Explicit Out-of-Scope & Rationale
1. **Google Play Store Compliance (`16 KB FFmpeg LGPL`, Play Policies):** Aplikasi ini adalah APK pribadi, bukan produk Play Store, sehingga tidak perlu membuang waktu menyusun dynamic linking LGPL FFmpeg khusus Play Store atau menghapus fitur background audio YouTube Music.
2. **Online Lossless Streaming (`FLAC 24-bit/96 kHz`):** YouTube Music menyalurkan audio *lossy* (`Opus ~160 kbps` dan `AAC 128/256 kbps`). Klaim "Lossless Only" untuk katalog online dihapus agar label sinyal (`Signal Path`) jujur sesuai stream nyata. File FLAC/WAV lokal tetap didukung penuh oleh `ExoPlayer`.
3. **Google Drive `drive.readonly` Sync:** Dihapus dari ruang lingkup agar tidak memicu kendala verifikasi OAuth Google Cloud atau kadaluwarsa token streaming per 60 menit; pustaka pribadi dilayani oleh `MediaStore`/SAF lokal (plus `OpenSubsonic` sebagai opsi `P2` bila pengguna menjalankan server sendiri).
4. **AI Neural Vocal Separation:** Model pemisah stem berbasis neural terlalu berat di RAM/baterai dan tidak cocok berjalan real-time pada pemutaran dua dek. Pengurangan vokal memakai DSP Mid-Side ringan (`FR-10`) yang jujur mengenai batasannya.

### 3.3 Assumptions (`ASM-XX`), Constraints (`CON-XX`) & Dependencies (`DEP-XX`)
* **`ASM-01` (Personal Sideload Usage):** Pengguna memasang APK langsung ke perangkat Android pribadi (`minSdk 26`, Android 8.0+) dengan izin `INTERNET`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `POST_NOTIFICATIONS` (Android 13+), dan `READ_MEDIA_AUDIO` (Android 13+) / `READ_EXTERNAL_STORAGE` (`maxSdk 32`).
* **`ASM-02` (Non-DRM Audio Streams):** Audio yang diekstrak dari YouTube Music (`Opus`/`AAC`) dan file lokal tidak terenkripsi DRM, sehingga `Media3 ExoPlayer` dapat mengakses buffer PCM melalui custom `AudioProcessor` untuk EQ, normalisasi, dan Dual-Deck Mixer.
* **`ASM-03` (Dual-Theme User Preference):** Pengguna menyetujui skema warna yang dioptimalkan untuk Apple Liquid Glass (`Soundtrack Ruby` + Cool Quartz Light / OLED Obsidian Dark) dengan toggle Light/Dark penuh.
* **`CON-01` (Zero Server Cost `Rp 0`):** Aplikasi tidak boleh bergantung pada server proxy, database backend, atau API key berbayar milik developer.
* **`CON-02` (Android Background Execution):** Layanan pemutaran wajib menggunakan `MediaSessionService` dengan `foregroundServiceType="mediaPlayback"`, penanganan `AudioFocus`, dan `ACTION_AUDIO_BECOMING_NOISY`.
* **`CON-03` (Extractor Volatility):** Endpoint internal YouTube Music (InnerTube) dapat mengalami perubahan *PO Token* atau signature deciphering sewaktu-waktu; modul resolver harus terisolasi di layer `data/remote` agar mudah diperbarui tanpa mengubah UI atau state machine.
* **`DEP-01` (YouTube Music InnerTube / `NewPipeExtractor`):** Resolusi metadata katalog (`Songs`, `Albums`, `Artists`, `Charts`) dan URL stream audio.
* **`DEP-02` (LRCLIB Public API):** Sumber lirik sinkron `.lrc` dan `.elrc` (`lyricsfile`) sebagai pelengkap lirik bawaan YouTube Music, dengan wajib menyertakan header `User-Agent` aplikasi dan menghormati header `Retry-After` pada HTTP `429`.
* **`DEP-03` (AndroidX Media3 & Compose BOM):** Media3 `1.4.1+` untuk pemutaran audio dan Compose BOM `2024.10.01+` (atau lebih baru untuk API blur/RenderEffect).

---

## 4. Actors, Usage Context & Access Control

### 4.1 Actor Definitions
Karena aplikasi berjalan 100% lokal di perangkat pribadi tanpa sistem login multi-tenant server:
* **Listener (Primary User):** Pemilik perangkat Android yang mencari lagu, memutar musik di latar belakang, membaca lirik karaoke, mengelola playlist lokal, dan mengunduh lagu ke cache offline.
* **Studio Mixer Mode (Same User - Elevated Context):** Pengguna yang sama saat mengaktifkan layar Studio (`SCR-06`) untuk mencampur Deck A dan Deck B, mengkalibrasi BPM/cuepoint, atau merender file mix ke folder `Music/Spofy/`.
* **OS Media Controller (System Actor):** Lockscreen Android, Quick Settings Media Player, Android Auto, atau tombol headset Bluetooth AVRCP yang mengirim perintah Play/Pause/Next/Prev/Seek ke `MediaSessionService`.

### 4.2 Local Data & Permission Scoping Matrix

| Resource / Action | Listener (App Foreground) | OS Media Controller | Destructive Guard |
| :--- | :---: | :---: | :--- |
| YouTube Music Catalog & Search | `R` (via HTTPS InnerTube) | - | Read-only cache 6 jam |
| Playback Queue & Session State | `C, R, U, D` | `R, U` (Play/Pause/Skip/Seek) | State machine `MobiusLoop` |
| Local Audio (`MediaStore` / SAF) | `R` (Read-only URI) | - | **Tidak pernah mengubah/menghapus file asli di disk** |
| Playlists & Mix Projects (Room DB) | `C, R, U, D` | - | Hapus playlist/project wajib konfirmasi modal; track asli tetap utuh |
| Offline Cache (`cacheDir/xx/yyyy...`) | `C, R, D` (Pin/Evict) | - | LRU eviction otomatis hanya menghapus item `is_pinned = 0` |
| Rendered Mix Export (`Music/Spofy`) | `C, E` (via `MediaStore`) | - | Validasi path traversal (`422_INVALID_FILENAME`) |

---

## 5. System Context & Core User Journeys

### 5.1 System Topology

```text
[YouTube Music InnerTube / NewPipeExtractor]     [LRCLIB API]     [Local MediaStore / SAF]
                    |                                 |                      |
        Metadata (Songs/Albums/Artists)      LRC / eLRC / YAML         Content URI /
        + 512 KB HTTP Range Opus/AAC         (Custom User-Agent)       DocumentFile
                    |                                 |                      |
                    +------------------------+--------+----------------------+
                                             |
                                             v
                   [Repository Layer + Room SQLite + 2-Level Hex Cache]
                                             |
                                             v
            [Media3 ExoPlayer + Custom Float32 AudioProcessor Chain (P0)]
            (ReplayGain -14 LUFS -> 5-Band EQ -> Simple Crossfade)
                                             |
         (P1 Studio Mode)                    v
         [Dual-Deck Bus / Oboe C++ SPSC: Equal-Power / Bass-Swap / Mid-Side / Limiter <= -0.3 dBFS]
                                             |
                                             v
         [MediaSessionService + AudioTimestamp + Manual Bluetooth Latency Offset]
                                             |
                                             v
         [Mobius MVI StateFlow Loop -> Material 3 Compose + Liquid Glass Chrome (60/120 Hz GPU)]
```

### 5.2 Critical User Journeys (`CUJ-XX`)
1. **`CUJ-01` (Cari Lagu Artis Asli & Putar Latar Belakang):** Pengguna mengetik nama artis/lagu di `SCR-02` -> hasil difilter ke `Songs` & `Albums` resmi (bebas remix video acak) -> pengguna tap lagu -> `MobiusStore` masuk `BUFFERING` -> resolver mengambil URL stream Opus/AAC (atau file cache jika sudah di-pin) -> `ExoPlayer` memutar di `MediaSessionService` (`PLAYING`) -> Floating Liquid Glass Mini-Player muncul halus di atas floating bottom pill.
2. **`CUJ-02` (Karaoke Lirik Sinkron & Kalibrasi Bluetooth):** Pengguna tap Mini-Player (`SCR-03`) -> melihat lirik dari cache/YouTube Music/LRCLIB -> kata/baris tersorot mulus oleh GPU (`withFrameNanos` + `drawWithContent`) -> saat memakai TWS Bluetooth yang delay 200 ms, pengguna menggeser slider *Bluetooth Offset* menjadi `+200 ms` sehingga lirik tepat seirama suara yang terdengar.
3. **`CUJ-03` (Pin Offline & Pustaka Lokal):** Pengguna tap *Pin Offline* di `SCR-03` atau `SCR-04` -> WorkManager/Downloader mengunduh stream ke `<cacheDir>/<2_hex>/<rest_hex>` -> verifikasi ukuran & header media -> tersimpan dengan status `CACHED_VERIFIED` dan tetap bisa diputar penuh saat mode pesawat.
4. **`CUJ-04` (Dual-Deck Mixing & Export `P1`):** Pengguna membuka `SCR-06` -> memuat 2 lagu ke Deck A & Deck B -> mengaktifkan `EQ_BASS_SWAP` atau `Automix` -> master limiter menjaga puncak `<= -0.3 dBFS` -> mengetuk *Render Mix* dan menyimpan file baru ke `Music/Spofy/`.

---

## 6. Detailed Functional Requirements (`FR-XX`)

### Module A: Discovery, Catalog & Search

> #### `FR-01`: Multi-Section Music Home & Filtered Official Charts
> * **Module:** Catalog Discovery | **Priority:** `P0 (Must-Have)` | **Actors:** Listener | **Screens:** [`SCR-01`]
> * **User Story:** As a Listener, I want to browse home recommendations, top charts, and artist releases filtered to official music tracks, so that I see real studio songs instead of random user remixes.
> * **Preconditions:** Perangkat terhubung internet, atau tersedia snapshot cache Home/Charts di Room (`TTL = 6 jam`).
> * **Postconditions:** Daftar lagu/album/artis tersimpan di cache Room (`tracks`, `chart_cache`), UI menampilkan 5-state contract, dan antrean pemutaran aktif tidak terhapus saat refresh gagal.
> * **Input & Field Validation Specification:**
>   | Field | Type | Req | Validation & Sanitization Rules | Exact Error Behavior / Message |
>   | :--- | :--- | :-: | :--- | :--- |
>   | `chart_region` | String | Yes | ISO-3166 alpha-2 (`ID`, `US`, `GLOBAL`), default `ID` | Fallback ke `GLOBAL` tanpa crash |
>   | `content_filter` | Enum | Yes | Closed set: `SONGS_ONLY`, `ALBUMS`, `INCLUDE_VIDEOS` (default `SONGS_ONLY`) | Reset ke `SONGS_ONLY` jika corrupt |
> * **Main Flow:**
>   1. Aplikasi membuka `SCR-01` dan membaca snapshot Room terlebih dahulu (Skeleton tampil hanya jika cache kosong & latency > 150 ms).
>   2. Repository mengambil Home/Charts dari InnerTube Music API dengan parameter browse resmi (`FEmusic_charts`, `FEmusic_home`) dan daftar *Personal Top Songs* lokal (`BR-01`).
>   3. Filter default `SONGS_ONLY` menyaring item bertipe `MUSIC_VIDEO_TYPE_ATV` (Art Track resmi) dan `MUSIC_VIDEO_TYPE_OMV` (Official Music Video berlisensi), membuang upload UGC/remix berdurasi tidak wajar atau bertag video non-musik kecuali pengguna mengaktifkan `INCLUDE_VIDEOS`.
>   4. Cache Room diperbarui secara atomik.
> * **Alternative Flows:**
>   * `2a` (Offline / Timeout): Tampilkan data cache terakhir beserta banner info non-intrusif `"Menampilkan katalog tersimpan (Mode Offline)"` dengan tombol `Coba Lagi`.
> * **Business Rules (`BR-XX`):** `BR-01`, `BR-02`.
> * **Acceptance Criteria (Gherkin):**
>   * **AC-1 (Happy Path):** **Given** perangkat online dengan `content_filter = SONGS_ONLY`, **When** pengguna membuka `SCR-01`, **Then** daftar lagu menampilkan judul studio resmi, nama artis asli, dan album tanpa remix UGC.
>   * **AC-2 (Offline Fallback):** **Given** cache terakhir berusia <= 6 jam dan internet mati, **When** pengguna membuka `SCR-01`, **Then** daftar cache tetap tampil dan tombol Retry tersedia tanpa mengosongkan antrean aktif.
>   * **AC-3 (Stale Stream Guard):** **Given** stream URL lagu di cache sudah kedaluwarsa, **When** pengguna tap Putar, **Then** aplikasi otomatis merefresh stream URL dari videoId sebelum mengirim ke `ExoPlayer`.
> * **Edge Cases & Concurrency:**
>   * Pull-to-refresh berulang cepat dibatalkan (*deduplicate* request yang sedang berjalan via `Mutex`/single-flight job).
>   * Response JSON InnerTube berubah sebagian pada satu section: section lain tetap dirender (*partial degradation*), bukan gagal satu layar penuh.

> #### `FR-02`: Unified Debounced Search (YouTube Music + Local Library)
> * **Module:** Search | **Priority:** `P0 (Must-Have)` | **Actors:** Listener | **Screens:** [`SCR-02`]
> * **User Story:** As a Listener, I want one search bar that simultaneously searches official online songs/artists/albums and my local files, so that I can find any track quickly.
> * **Preconditions:** Index Room `tracks` siap; akses internet opsional.
> * **Postconditions:** Hasil gabungan tampil dengan badge sumber jelas (`YT MUSIC` vs `LOKAL` vs `OFFLINE CACHED`), pencarian ter-escape aman dari wildcard SQL.
> * **Input & Field Validation Specification:**
>   | Field | Type | Req | Validation & Sanitization Rules | Exact Error Behavior / Message |
>   | :--- | :--- | :-: | :--- | :--- |
>   | `query` | String | Yes | Trimmed, 1..120 chars; escape `\`, `%`, `_` untuk SQL `LIKE` | Query kosong menampilkan Riwayat Pencarian lokal; > 120 char dipotong aman |
>   | `scope_chip` | Enum | Yes | `ALL`, `SONGS`, `ARTISTS`, `ALBUMS`, `LOCAL`, `VIDEOS_REMIX` | Default `SONGS` atau `ALL` |
> * **Main Flow:**
>   1. Input pengguna di-debounce `320 ms` dengan `flatMapLatest` untuk membatalkan request lama secara otomatis.
>   2. Query lokal mengeksekusi Room `@Query` terparameter dengan `escapeSqlLike()` (`< 50 ms`).
>   3. Query online memanggil InnerTube `search` menggunakan filter parameter khusus musik (`EgWKAQIIAWoKEAoQAxAEEAkQBQ%3D%3D` untuk Songs, dst.) sehingga hasil teratas adalah katalog resmi artis.
>   4. Hasil digabungkan dengan badge sumber dan status offline cache.
> * **Alternative Flows:**
>   * `3a` (Offline): Hanya tampilkan hasil lokal + track `CACHED_VERIFIED` beserta chip status `"Pencarian online butuh internet"`.
>   * `3b` (Query mengandung `%` atau `_` seperti `"100%_mix"`): Karakter di-escape agar hanya mencocokkan string literal.
> * **Business Rules (`BR-XX`):** `BR-02`, `BR-10`.
> * **Acceptance Criteria (Gherkin):**
>   * **AC-1 (Happy Path):** **Given** pengguna mengetik `"Tulus"` atau `"Arctic Monkeys"`, **When** debounce 320 ms selesai, **Then** tab `Songs` menampilkan lagu studio resmi artis tersebut beserta halaman profil artis & albumnya.
>   * **AC-2 (SQL Wildcard Safety):** **Given** pengguna mengetik `"100%_"` di kolom cari, **When** query lokal dijalankan, **Then** hanya track yang mengandung literal `"100%_"` yang muncul.
>   * **AC-3 (Rapid Typing):** **Given** pengguna mengetik 5 huruf cepat berurutan, **When** karakter terakhir berhenti 320 ms, **Then** hanya query terakhir yang dikirim ke jaringan.
> * **Edge Cases & Concurrency:**
>   * Saat user tap hasil dari `ARTISTS` atau `ALBUMS`, buka detail halaman Artis/Album dengan daftar lagu terurut tanpa memuat ulang seluruh home.
>   * Rate limit / timeout InnerTube tidak membatalkan hasil pencarian lokal yang sudah berhasil dimuat.

### Module B: Core Playback, DSP & Signal Path

> #### `FR-03`: Stream Resolution, Media3 Playback & 512 KB Chunked Range
> * **Module:** Playback Engine | **Priority:** `P0 (Must-Have)` | **Actors:** Listener, OS Media Controller | **Screens:** [`SCR-03`, `SCR-07`]
> * **User Story:** As a Listener, I want gapless background playback with lockscreen controls and automatic recovery from expired stream links, so that music keeps playing smoothly while my phone is in my pocket.
> * **Preconditions:** Track ID valid (1..128 karakter) dari YouTube Music, cache lokal, atau `MediaStore`/SAF URI.
> * **Postconditions:** `MediaSessionService` aktif sebagai foreground service; posisi playback, status `PlaybackSessionModel`, dan `playback_history` (`BR-01`) diperbarui; stream URL yang kedaluwarsa diperbarui transparan sebelum gagal.
> * **Input & Field Validation Specification:**
>   | Field | Type | Req | Validation & Sanitization Rules | Exact Error Behavior / Message |
>   | :--- | :--- | :-: | :--- | :--- |
>   | `track_id` | String | Yes | Non-blank, `<= 128` chars | State -> `ERROR` (`404_TRACK_NOT_FOUND`: `"Track ID tidak valid."`) |
>   | `seek_ms` | Long | No | Clamped `[0, durationMs]` | Di-clamp ke batas valid |
> * **Main Flow:**
>   1. `MobiusStore` menerima `SelectTrackAndPlay` dan memindahkan state `IDLE/PLAYING/PAUSED/ERROR -> BUFFERING` dengan efek `PrepareAudioSource`.
>   2. Resolver mengecek urutan prioritas: (a) `OfflineAssetEntity` berstatus `CACHED_VERIFIED` di disk, (b) URI lokal SAF/`MediaStore`, (c) cache stream URL yang belum kedaluwarsa (`expiresAtMs > now + 60_000`), atau (d) resolusi stream segar via InnerTube/`NewPipeExtractor` (memilih `OPUS` kualitas terbaik, fallback `M4A/AAC`).
>   3. `ExoPlayer` memuat media dengan `DataSource` pendukung HTTP `Range` (`512 KB` chunk) dan mengirim event `DecoderReady` -> `PLAYING`.
>   4. `MediaSessionService` menyiarkan metadata, artwork, dan kontrol ke Lockscreen/Bluetooth serta mendengarkan `AudioFocus` & `ACTION_AUDIO_BECOMING_NOISY`.
> * **Alternative Flows:**
>   * `2a` (HTTP `403` / PO Token / URL Expired saat play): Retry resolver otomatis maksimal 2x menggunakan client fallback (`ANDROID_MUSIC` -> `WEB_REMIX` / `IOS` / `TVHTML5_EMBEDDED` atau `NewPipeExtractor`) sebelum melempar `PlaybackFailed`.
>   * `4a` (Headphone terputus): `ExoPlayer` otomatis pause lewat `setHandleAudioBecomingNoisy(true)`.
> * **Business Rules (`BR-XX`):** `BR-01`, `BR-03`, `BR-04`.
> * **Acceptance Criteria (Gherkin):**
>   * **AC-1 (Happy Path):** **Given** pengguna memilih lagu dari `SCR-01`, **When** stream berhasil di-resolve, **Then** status berpindah `IDLE -> BUFFERING -> PLAYING` dan notifikasi media muncul.
>   * **AC-2 (Expired URL Recovery):** **Given** URL stream YouTube Music kedaluwarsa setelah 5 jam, **When** lagu diputar lagi atau user melakukan seek, **Then** resolver otomatis mengambil URL stream baru dalam <= 1 retry transparan.
>   * **AC-3 (Headset Unplug):** **Given** lagu berstatus `PLAYING` melalui earphone kabel, **When** kabel dicabut, **Then** pemutaran segera beralih ke `PAUSED`.
> * **Edge Cases & Concurrency:**
>   * Mengganti lagu 3 kali dalam < 1 detik: Coroutine efek lama harus ter-cancel (`Job` per playback sequence ID) agar lagu lama tidak menimpa lagu terbaru.
>   * Kehilangan koneksi di tengah lagu: `ExoPlayer` menahan buffer yang tersisa dan mengirim pesan retry yang dapat ditekan ulang tanpa mengosongkan antrean.

> #### `FR-04`: 5-Band EQ, ReplayGain Normalization & Truthful Signal Path Inspector
> * **Module:** Audio DSP | **Priority:** `P0 (Must-Have)` | **Actors:** Listener | **Screens:** [`SCR-03`, `SCR-08`]
> * **User Story:** As a Listener, I want a 5-band equalizer, consistent loudness across songs, and an honest inspector showing the actual audio codec and output route, so that my music sounds balanced without misleading audio labels.
> * **Preconditions:** Audio melewati custom `AudioProcessor` (PCM Float32/16-bit) di dalam `ExoPlayer` atau `Bypass` mode.
> * **Postconditions:** Pengaturan EQ & ReplayGain tersimpan di DataStore dalam satuan integer (`tenths_db`); inspector menampilkan codec asli (`OPUS 160 kbps`, `AAC 128 kbps`, `FLAC 16-bit/44.1 kHz`) dan hardware `AudioDeviceInfo`.
> * **Input & Field Validation Specification:**
>   | Field | Type | Req | Validation & Sanitization Rules | Exact Error Behavior / Message |
>   | :--- | :--- | :-: | :--- | :--- |
>   | `eq_bands_tenths_db` | Int[5] | Yes | 5 pita (`60Hz, 230Hz, 910Hz, 3.6kHz, 14kHz`), clamped `-120..+120` (`-12.0..+12.0 dB`) | Nilai di luar rentang di-clamp otomatis |
>   | `loudness_norm` | Boolean | Yes | Target `-14.0 LUFS` dengan batas puncak `-1.0 dBTP` | - |
>   | `bypass_dsp` | Boolean | Yes | Nonaktifkan EQ & normalisasi | - |
> * **Main Flow:**
>   1. Pengguna membuka lembar EQ / Signal Path Inspector dari `SCR-03` atau `SCR-08`.
>   2. Perubahan slider EQ menerapkan interpolasi koefisien `15 ms` pada biquad filter Float32 agar bebas bunyi *click/pop*.
>   3. Jika ReplayGain aktif, gain dihitung via `DspMathEngine.computeNormalizeGainLinear` (`-14.0 LUFS`, headroom `-1.0 dBTP`).
>   4. Signal Path Inspector membaca format track sebenarnya dari `Format` ExoPlayer dan rute output aktif dari `AudioManager.getDevices(GET_DEVICES_OUTPUTS)`.
> * **Alternative Flows:**
>   * `2a` (Mode `Bypass` aktif): `AudioProcessor` dilewati sepenuhnya (`isActive = false`).
> * **Business Rules (`BR-XX`):** `BR-05`, `BR-06`.
> * **Acceptance Criteria (Gherkin):**
>   * **AC-1 (EQ Clamping):** **Given** input band EQ `+18.0 dB`, **When** diterapkan, **Then** sistem men-clamp ke `+12.0 dB` (`+120 tenths_db`) tanpa distorsi integer overflow.
>   * **AC-2 (Truthful Badge):** **Given** lagu diputar dari stream YouTube Music Opus 160 kbps lewat Bluetooth AAC, **When** Signal Path dibuka, **Then** tertulis sumber `OPUS ~160 kbps (48 kHz)` -> `Float32 DSP` -> `Bluetooth A2DP`, bukan label `Lossless`.
>   * **AC-3 (Headroom Guard):** **Given** lagu bernilai `-22 LUFS` dengan peak `0.95`, **When** normalisasi aktif, **Then** gain dibatasi agar puncak tidak melampaui `-1.0 dBTP` (`0.891`).
> * **Edge Cases & Concurrency:**
>   * Berpindah dari speaker ke DAC USB atau Bluetooth saat musik berjalan: Listener `AudioDeviceCallback` memperbarui tampilan hardware output di Inspector secara langsung.

### Module C: Karaoke Lyrics & Bluetooth Latency Sync

> #### `FR-05`: 3-Tier Synced Lyrics, GPU Word-Sweep & Bluetooth Offset Calibration
> * **Module:** Lyrics & Sync | **Priority:** `P0 (Must-Have)` | **Actors:** Listener | **Screens:** [`SCR-03`, `SCR-07`]
> * **User Story:** As a Listener, I want synchronized lyrics with smooth GPU highlighting and manual timing calibration for Bluetooth delay, so that lyrics stay in sync even on wireless earbuds.
> * **Preconditions:** Track aktif memiliki ID/judul/artis/durasi valid.
> * **Postconditions:** Lirik ter-parse (`.elrc` -> `.lrc` -> plain), di-cache di tabel `lyric_documents`, dan dirender tanpa relayout; offset per-track (`sync_offset_ms`) dan offset per-perangkat Bluetooth (`bt_latency_offset_ms`) tersimpan lokal.
> * **Input & Field Validation Specification:**
>   | Field | Type | Req | Validation & Sanitization Rules | Exact Error Behavior / Message |
>   | :--- | :--- | :-: | :--- | :--- |
>   | `raw_lrc` | String | No | Ukuran `<= 512 KB`, maksimal `2000` baris, hapus UTF-8 BOM | Error `413_LYRIC_TOO_LARGE` jika > 512 KB; fallback ke tier bawahnya |
>   | `track_sync_offset_ms` | Int | Yes | Kelipatan `100 ms`, rentang `-5000..+5000 ms` | Di-clamp ke `[-5000, 5000]` |
>   | `bt_latency_offset_ms` | Int | Yes | Rentang `0..600 ms`, disimpan per `AudioDeviceInfo.address`/nama | Di-clamp ke `[0, 600]` |
> * **Main Flow:**
>   1. Saat lagu dimuat, Lyric Resolver memeriksa prioritas: (1) Room cache `lyric_documents`, (2) tag embedded / file `.elrc` atau `.lrc` lokal, (3) endpoint lirik YouTube Music, (4) LRCLIB API (`/api/get` -> fallback `/api/search`) dengan header `User-Agent: Spofy-Android/2.0`.
>   2. `LrcParser` memvalidasi batas 512 KB & 2000 baris, mengurutkan timestamp acak, dan menentukan `SyncTier` (`WORD`, `LINE`, `PLAIN`, `NONE`).
>   3. UI memicu `withFrameNanos` untuk menghitung posisi efektif: `effectivePosMs = playerPositionMs + trackSyncOffsetMs - activeBtOffsetMs` dan menggambar highlight kata memakai `drawWithContent` / GPU `clipRect` tanpa memicu measure/layout ulang.
>   4. Tap pada baris lirik apa saja men-dispatch `PlaybackEvent.Seek(line.startMs)`.
> * **Alternative Flows:**
>   * `1a` (LRCLIB mengembalikan `429 Too Many Requests`): Hormati header `Retry-After` ditambah jitter acak; jangan lakukan request berulang secara agresif.
>   * `1b` (Lagu instrumental / tanpa lirik): Tampilkan Empty state yang rapi dengan opsi cari manual atau tempel `.lrc`.
> * **Business Rules (`BR-XX`):** `BR-07`.
> * **Acceptance Criteria (Gherkin):**
>   * **AC-1 (eLRC Parse & Sort):** **Given** file `.elrc` memiliki BOM dan baris tak berurutan, **When** diparse, **Then** `SyncTier.WORD` aktif dan baris tersusun naik berdasarkan `startMs`.
>   * **AC-2 (Size Limit):** **Given** file lirik `513 KB`, **When** diparse, **Then** ditolak dengan `413_LYRIC_TOO_LARGE` dan aplikasi tidak crash.
>   * **AC-3 (Bluetooth Offset):** **Given** pengguna mengatur offset TWS `200 ms`, **When** musik berjalan di menit `01:00.000`, **Then** highlight lirik merujuk pada posisi `00:59.800` agar pas saat suara tiba di telinga.
> * **Edge Cases & Concurrency:**
>   * Pengguna menggeser manual scroll lirik di `SCR-03`: Auto-scroll berhenti sementara selama 4 detik lalu menampilkan chip `"Kembali ke lirik aktif"` agar tidak bertarung dengan jari pengguna.

### Module D: Library, Playlists & 2-Level Offline Cache

> #### `FR-06`: Local SAF / MediaStore Import, Playlists & Accessible Queue Reordering
> * **Module:** Library & Queue | **Priority:** `P0 (Must-Have)` | **Actors:** Listener | **Screens:** [`SCR-04`, `SCR-05`]
> * **User Story:** As a Listener, I want to import local music folders, manage playlists, and reorder my play queue cleanly by drag or buttons, so that my personal library stays organized without risking my original files.
> * **Preconditions:** Izin `READ_MEDIA_AUDIO` / SAF URI diberikan oleh pengguna untuk pustaka lokal.
> * **Postconditions:** Track lokal diindeks dalam batch transaksi 50-item; reorder playlist dieksekusi dalam `@Transaction` atomik; menghapus playlist/antrean tidak pernah menghapus file audio fisik di penyimpanan.
> * **Input & Field Validation Specification:**
>   | Field | Type | Req | Validation & Sanitization Rules | Exact Error Behavior / Message |
>   | :--- | :--- | :-: | :--- | :--- |
>   | `playlist_name` | String | Yes | Trimmed, 1..80 karakter | Inline error: `"Nama playlist wajib diisi (1-80 karakter)."` |
>   | `automix_blend_sec` | Int | No | Clamped `4..24` detik (default `12`) | Di-clamp ke `[4, 24]` |
> * **Main Flow:**
>   1. Pengguna memilih folder via SAF (`ACTION_OPEN_DOCUMENT_TREE`) atau memindai `MediaStore.Audio.Media`.
>   2. Metadata (`title`, `artist`, `album`, `durationMs`, `codec`, `sampleRateHz`, `bitDepth`) dibaca via `MediaExtractor` dan disimpan ke tabel `tracks` dalam transaksi batch per 50 track.
>   3. Pengguna membuat/mengubah playlist dan menggeser urutan lagu lewat handle `48x48 dp` atau tombol aksi Naik/Turun yang ramah aksesibilitas, diproses oleh `reorderPlaylistAtomic`.
> * **Alternative Flows:**
>   * `1a` (Izin penyimpanan ditolak): Tampilkan empty state terarah di `SCR-04` dengan penjelasan manfaat izin dan tombol `"Pilih Folder Musik (SAF)"` yang tidak membutuhkan izin global penuh.
>   * `3a` (Hapus playlist): Tampilkan dialog konfirmasi destruktif (State 5 UI) yang menegaskan file asli tidak terhapus.
> * **Business Rules (`BR-XX`):** `BR-02`, `BR-12`.
> * **Acceptance Criteria (Gherkin):**
>   * **AC-1 (Non-Destructive Delete):** **Given** playlist berisi track `LOCAL_SAF`, **When** pengguna menghapus playlist setelah konfirmasi, **Then** baris `playlists` terhapus sementara file asli di disk tetap utuh.
>   * **AC-2 (Atomic Reorder):** **Given** playlist beranggotakan 5 lagu, **When** urutan diubah, **Then** seluruh `sort_order` 0..4 tersimpan atomik dalam satu transaksi DB tanpa duplikasi indeks unik.
> * **Edge Cases & Concurrency:**
>   * File lokal dihapus pengguna dari File Manager luar: Saat lagu dibuka dan `DocumentFile`/`ContentResolver` mengembalikan FileNotFound, tandai `is_available = 0` dan lewati ke track berikutnya dengan notifikasi singkat.

> #### `FR-07`: 2-Level Hex Offline Cache & LRU Quota Eviction
> * **Module:** Offline Cache | **Priority:** `P0 (Must-Have)` | **Actors:** Listener | **Screens:** [`SCR-03`, `SCR-04`, `SCR-08`]
> * **User Story:** As a Listener, I want downloaded songs stored cleanly in a bounded cache that automatically removes old unpinned songs when full, so that my phone storage never runs out.
> * **Preconditions:** Track ID valid; ruang disk kosong memenuhi syarat `>= 1.2x` perkiraan ukuran file masuk.
> * **Postconditions:** File `.part` diverifikasi lengkap lalu dipindah ke `<cacheDir>/<2_hex>/<rest_hex>`; baris `offline_assets` berstatus `CACHED_VERIFIED`; lagu unpinned paling lama diakses terhapus otomatis bila kuota terlampaui.
> * **Input & Field Validation Specification:**
>   | Field | Type | Req | Validation & Sanitization Rules | Exact Error Behavior / Message |
>   | :--- | :--- | :-: | :--- | :--- |
>   | `cache_quota_bytes` | Long | Yes | Pilihan tertutup: `512 MB`, `1 GB`, `2 GB`, `5 GB`, `10 GB` (default `2 GB`) | Fallback ke `2 GB` |
>   | `is_pinned` | Boolean | Yes | `true` (jangan auto-hapus) / `false` (cache otomatis bisa terhapus LRU) | - |
> * **Main Flow:**
>   1. Sebelum mengunduh, `OfflineCacheManager` mengecek `freeDiskBytes >= incomingBytes * 1.2`.
>   2. Jika `usedBytes + incomingBytes > maxQuotaBytes`, loop membaca `getEvictableLruAssets()` (`is_pinned = 0`) terurut `last_accessed_ms ASC` dan menghapus file fisik + entri DB hingga ruang cukup.
>   3. Unduhan menulis ke file sementara `.part` via `ChunkedRangeDataSource` (`512 KB` chunk), memverifikasi header media via `MediaExtractor`, lalu me-rename secara atomik ke path hex 2-level (`SHA-256(trackId)`).
> * **Alternative Flows:**
>   * `1a` (Ruang disk tidak cukup atau seluruh kuota penuh oleh track `is_pinned = 1`): Gagalkan pin dengan pesan jelas `"Penyimpanan tidak cukup. Naikkan kuota cache atau lepas pin lagu lain."`
> * **Business Rules (`BR-XX`):** `BR-08`.
> * **Acceptance Criteria (Gherkin):**
>   * **AC-1 (Hex Layout):** **Given** `trackId = "ytm:dQw4w9WgXcQ"`, **When** path cache dibuat, **Then** folder induk berpanjang 2 karakter hex dan nama file berpanjang 62 karakter hex.
>   * **AC-2 (Pin Protection):** **Given** kuota hampir penuh dengan lagu A (`is_pinned = 1`, akses lebih lama) dan lagu B (`is_pinned = 0`, akses lebih baru), **When** eviksi LRU berjalan, **Then** lagu B dihapus sementara lagu A tetap tersimpan.
> * **Edge Cases & Concurrency:**
>   * Aplikasi ditutup paksa saat mengunduh: File `.part` yang tidak selesai dibersihkan pada saat inisialisasi `OfflineAssetEntity` berikutnya agar tidak memakan ruang hantu.

### Module E: Dual-Deck Mixer, Automix & Vocal Reduction (`P1` - Phase 3)

> #### `FR-08`: Real-Time Dual-Deck Mixer & Crossfader Curves (`P1`)
> * **Module:** Mixer Studio | **Priority:** `P1 (Should-Have)` | **Actors:** Studio Mixer Mode | **Screens:** [`SCR-06`]
> * **User Story:** As a Listener in Studio mode, I want to load two non-DRM tracks into Deck A and Deck B and crossfade them with DJ curves and bass swap, so that I can create seamless transitions on my phone.
> * **Preconditions:** Kedua sumber audio bebas DRM (YouTube Music terunduh/ter-stream atau file lokal); mode Studio diaktifkan.
> * **Postconditions:** Sinyal kedua dek dicampur dalam `Float32` via kurva terpilih dan dibatasi master soft limiter `<= -0.3 dBFS`.
> * **Input & Field Validation Specification:**
>   | Field | Type | Req | Validation & Sanitization Rules | Exact Error Behavior / Message |
>   | :--- | :--- | :-: | :--- | :--- |
>   | `crossfader_pos` | Float | Yes | Clamped `0.0f..1.0f` | Di-clamp ke `[0f, 1f]` |
>   | `crossfade_curve` | Enum | Yes | `EQUAL_POWER`, `EQ_BASS_SWAP`, `LINEAR`, `HARD_CUT` | Default `EQUAL_POWER` |
>   | `deck_trim_tenths_db` | Int | Yes | Clamped `-120..+60` (`-12.0..+6.0 dB`) | Di-clamp ke `[-120, 60]` |
> * **Main Flow:**
>   1. Pengguna memuat track ke Deck A dan Deck B dari pustaka lokal/cache/online.
>   2. Kedua decoder mengisi `SpscRingBuffer` Float32 tanpa alokasi memori di thread audio (`0 heap allocations`).
>   3. Saat crossfader digeser ke posisi `p`, engine menghitung gain A dan B sesuai kurva; pada `EQ_BASS_SWAP`, filter low-shelf (`< 200 Hz`) menukar atenuasi `0 dB <-> -24 dB` secara linear di rentang `p = 0.35..0.65`.
>   4. Look-ahead soft limiter (`5 ms` attack, `100 ms` release) memproses hasil akhir sebelum output ke perangkat.
> * **Alternative Flows:**
>   * `1a` (Salah satu stream online belum siap / buffer habis): Ring buffer mengisi `0.0f` (silence) tanpa men-crash thread audio (`Oboe` / `AudioTrack`), dan UI menampilkan indikator buffering pada dek terkait.
> * **Business Rules (`BR-XX`):** `BR-06`, `BR-09`.
> * **Acceptance Criteria (Gherkin):**
>   * **AC-1 (Constant Energy):** **Given** kurva `EQUAL_POWER` pada setiap posisi `p` di `0..1`, **When** gain dihitung, **Then** `gainA^2 + gainB^2 == 1.0` (toleransi `1e-4`).
>   * **AC-2 (Soft Limiter Ceiling):** **Given** sinyal ekstrem `1.5f` di kedua dek secara bersamaan pada `p = 0.5f`, **When** diproses mixer, **Then** output akhir `|y| <= 0.966f` (`-0.3 dBFS`).
> * **Edge Cases & Concurrency:**
>   * Perubahan kurva atau trim saat kedua dek aktif harus tersinkron melalui atomic parameter tanpa mutex lock di callback audio.

> #### `FR-09`: On-Device BPM/Cuepoint Estimation & Playlist Automix (`P1`)
> * **Module:** Mixer Studio | **Priority:** `P1 (Should-Have)` | **Actors:** Listener / Studio | **Screens:** [`SCR-05`, `SCR-06`]
> * **User Story:** As a Listener, I want playlists with Automix enabled to blend track outros into the next track's intro proportionally, so that short songs do not get cut off abruptly.
> * **Preconditions:** Audio terdecode tersedia untuk dianalisis ke mono `22,050 Hz`; opsi Automix playlist aktif.
> * **Postconditions:** Estimasi `bpm_tenths`, `introCueInMs`, dan `outroCueOutMs` tersimpan di Room; transisi Automix dibatasi sesuai rumus `BR-09`.
> * **Input & Field Validation Specification:**
>   | Field | Type | Req | Validation & Sanitization Rules | Exact Error Behavior / Message |
>   | :--- | :--- | :-: | :--- | :--- |
>   | `requested_blend_sec` | Int | Yes | Clamped `4..24` detik | Di-clamp ke `[4, 24]` |
>   | `tempo_ratio` | Float | Optional | Manual `0.75..1.35`, Automix `0.85..1.18` | Di luar batas -> beatmatch nonaktif (`ratio = 1.0f`) |
> * **Main Flow:**
>   1. `CuepointBeatAnalyzer` me-downmix frame stereo ke `22,050 Hz` mono, menghitung energi RMS per hop (`512` sampel), mencari titik masuk non-hening (`introCueInMs`), titik penurunan energi di akhir lagu (`outroCueOutMs`), dan mengestimasi BPM (`70..175 BPM`).
>   2. Saat track A mencapai `outroCueOutMs - effectiveBlendMs`, track B mulai dimainkan dari `introCueInMs` dengan `effectiveBlendMs = min(requestedMs, shortestTrackMs * 0.25)`.
>   3. Jika `bpmA / bpmB` berada di rentang `[0.85, 1.18]` dan `Signalsmith Stretch` (`P2`) tersedia, tempo diselaraskan bertahap; jika di luar rentang, crossfade tetap berjalan di `1.0x` tanpa stretch agar suara tidak rusak.
> * **Alternative Flows:**
>   * `1a` (Lagu berdurasi < 4 detik atau gagal estimasi BPM): Gunakan `effectiveBlendMs = min(requestedMs, shortestTrackMs * 0.25)` tanpa beatmatch (`beatmatchActive = false`).
> * **Business Rules (`BR-XX`):** `BR-09`.
> * **Acceptance Criteria (Gherkin):**
>   * **AC-1 (Short Track Cap):** **Given** `requestedBlendSec = 16` dan lagu terpendek berdurasi `40.000 ms`, **When** keputusan Automix dihitung, **Then** `effectiveBlendMs == 10.000 ms` (`25%`).
>   * **AC-2 (BPM Ratio Out-of-Bounds):** **Given** `bpmA = 110` dan `bpmB = 145` (`ratio = 0.758`), **When** Automix mengevaluasi sinkronisasi, **Then** `beatmatchActive == false` dan `deckBTempoRatio == 1.0f`.
> * **Edge Cases & Concurrency:**
>   * Analisis BPM dijalankan di `Dispatchers.Default` pada background worker, tidak boleh memblokir UI atau audio callback.

> #### `FR-10`: Basic Mid-Side Center-Channel Vocal Reducer (`P1`)
> * **Module:** Karaoke DSP | **Priority:** `P1 (Should-Have)` | **Actors:** Listener | **Screens:** [`SCR-03`, `SCR-06`]
> * **User Story:** As a Listener, I want a lightweight vocal attenuation toggle for karaoke sessions, with clear behavior on mono tracks, so that lead vocals sit lower in the mix without harming mono audio.
> * **Preconditions:** Audio memiliki metadata jumlah kanal (`channels`).
> * **Postconditions:** Jika stereo (`channels >= 2`), komponen `Mid = (L + R) * 0.5` pada pita vokal `250..4000 Hz` dilemahkan sesuai `reductionLevel` (`0.0..1.0`) sementara `Side = (L - R) * 0.5` dan sub-bass `< 200 Hz` dipertahankan; pada mono otomatis di-bypass.
> * **Input & Field Validation Specification:**
>   | Field | Type | Req | Validation & Sanitization Rules | Exact Error Behavior / Message |
>   | :--- | :--- | :-: | :--- | :--- |
>   | `reduction_level` | Float | Yes | Clamped `0.0f..1.0f` | Di-clamp ke `[0f, 1f]` |
>   | `channels` | Int | Yes | `>= 1` | Jika `< 2`, fungsi langsung mengembalikan `(L, R)` asli dan UI menonaktifkan slider dengan info `"Nonaktif pada audio Mono"` |
> * **Main Flow:**
>   1. Pengguna mengaktifkan toggle *Vocal Reducer* di `SCR-03` dan menggeser level atenuasi.
>   2. Jika track stereo, DSP memisahkan Mid-Side, menerapkan band-reject/attenuation pada pita `250..4000 Hz` kanal Mid, merekonstruksi `L = Mid + Side` dan `R = Mid - Side`, lalu melewati soft limiter.
> * **Alternative Flows:**
>   * `1a` (Track Mono `channels == 1`): Bypass total agar suara tidak hilang menjadi hening.
> * **Business Rules (`BR-XX`):** `BR-06`.
> * **Acceptance Criteria (Gherkin):**
>   * **AC-1 (Mono Safety Bypass):** **Given** `channels = 1` dan `reductionLevel = 1.0f`, **When** fungsi dipanggil, **Then** output sama persis dengan input tanpa perubahan amplitudo.
>   * **AC-2 (UX Honesty):** **Given** fitur Vocal Reducer diaktifkan, **When** pengguna membuka tooltip info, **Then** UI menjelaskan secara jujur bahwa ini pengurang vokal Mid-Side (bukan pemisah AI murni) sehingga instrumen tengah juga dapat berkurang.
> * **Edge Cases & Concurrency:**
>   * Mengubah lagu dari Stereo ke Mono saat toggle aktif: Toggle otomatis menunjukkan status *Bypassed (Mono)* tanpa menghapus preferensi untuk lagu stereo berikutnya.

> #### `FR-11`: Offline Mix Render & Export to `Music/Spofy/` (`P1`)
> * **Module:** Mix Export | **Priority:** `P1 (Should-Have)` | **Actors:** Studio Mixer Mode | **Screens:** [`SCR-06`]
> * **User Story:** As a Listener, I want to export my dual-deck mix project offline as an audio file into `Music/Spofy/`, so that I can replay or share my mix anytime.
> * **Preconditions:** `MixProjectEntity` valid (`READY`); kedua track dapat dibaca lokal/cache; ruang penyimpanan bebas `>= 2.5x` perkiraan ukuran hasil render.
> * **Postconditions:** File hasil render (`OPUS_256`, `M4A_AAC`, `WAV_PCM`, atau `FLAC_16`) tersimpan via `MediaStore` di `Music/Spofy/` dan tercatat sebagai `TrackEntity` (`sourceType = MIX_EXPORT`).
> * **Input & Field Validation Specification:**
>   | Field | Type | Req | Validation & Sanitization Rules | Exact Error Behavior / Message |
>   | :--- | :--- | :-: | :--- | :--- |
>   | `export_filename` | String | Yes | Trimmed, 1..100 chars, tidak mengandung `..`, `\`, `/`, `:`, `*`, `?`, `"`, `<`, `>`, `\|` | `422_INVALID_FILENAME`: `"Nama berkas mix harus 1-100 karakter tanpa simbol jalur folder."` |
>   | `export_format` | Enum | Yes | `OPUS_256`, `M4A_AAC`, `WAV_PCM`, `FLAC_16` | Default `M4A_AAC` / `WAV_PCM` |
> * **Main Flow:**
>   1. Pengguna mengetik nama berkas dan menekan tombol Render.
>   2. `OfflineCacheManager.validateExportFilename` memvalidasi nama bebas path traversal dan `hasRenderStorageHeadroom` mengecek headroom `>= 2.5x`.
>   3. `WorkManager` menjalankan `MixRenderWorker` secara deterministik (non-realtime, lebih cepat dari durasi asli), merender ke file staging lalu memublikasikan ke `MediaStore.Audio.Media` (`RELATIVE_PATH = Music/Spofy`).
> * **Alternative Flows:**
>   * `2a` (Nama file ilegal seperti `../../hack`): Tolak segera dengan `422_INVALID_FILENAME` dan pertahankan input pengguna agar bisa diperbaiki.
>   * `3a` (Pengguna membatalkan job di tengah jalan): Worker menghentikan render, menghapus file staging parsial, dan memindahkan status ke `CANCELLED`.
> * **Business Rules (`BR-XX`):** `BR-08`, `BR-11`.
> * **Acceptance Criteria (Gherkin):**
>   * **AC-1 (Path Traversal Rejection):** **Given** input `"../../Music/Mix:01"`, **When** divalidasi, **Then** mengembalikan `FilenameValidationResult.Invalid("422_INVALID_FILENAME")`.
>   * **AC-2 (Storage Pre-Check):** **Given** perkiraan output 40 MB dan sisa disk 80 MB (`2.0x < 2.5x`), **When** dicek sebelum render, **Then** `hasRenderStorageHeadroom` mengembalikan `false` dan render diblokir.
> * **Edge Cases & Concurrency:**
>   * Tekan tombol Render dua kali: WorkManager memakai `ExistingWorkPolicy.KEEP` dengan ID unik proyek mix agar tidak memicu 2 job paralel untuk proyek yang sama.

### Consolidated Business Rules Registry (`BR-XX`)

| ID | Rule Name & Deterministic Formula / Invariant |
| :--- | :--- |
| **`BR-01`** | **Personal Top Play Counting:** Pemutaran tercatat sebagai *completed play* pada `playback_history` hanya jika durasi dengar `listen_duration_ms >= min(30_000L, duration_ms / 2)`. |
| **`BR-02`** | **Integer-Only Audio & Time Units:** Semua besaran persisten di SQLite & DataStore memakai integer (`tenths_db` di mana `-120 = -12.0 dB`, `bpm_tenths` di mana `1205 = 120.5 BPM`, dan timestamp dalam `ms`). |
| **`BR-03`** | **512 KB HTTP Range Chunking:** Semua unduhan chunked untuk streaming/cache mengirimkan header standar `Range: bytes=start-(start + 524287)`. |
| **`BR-04`** | **Stream URL Expiry & Client Fallback:** URL stream InnerTube dianggap kedaluwarsa 60 detik sebelum parameter `expire` pada query URL; resolver wajib melakukan re-fetch URL segar sebelum melempar error ke UI. |
| **`BR-05`** | **EQ & Loudness Normalization Bounds:** 5 pita EQ (`60 Hz`, `230 Hz`, `910 Hz`, `3.6 kHz`, `14 kHz`) di-clamp ke `[-120, +120] tenths_db`; normalisasi menargetkan `-14.0 LUFS` dengan `deltaDb` di-clamp `[-12.0, +12.0] dB` dan gain akhir dibatasi `<= 0.891 / peakLinear` (`-1.0 dBTP` headroom). |
| **`BR-06`** | **Master Soft Limiter Ceiling:** Seluruh output pencampuran atau vocal reduction melewati batas ceiling `-0.3 dBFS` (`|y[n]| <= 0.966f` dalam Float32) dengan look-ahead/envelope attack `5 ms` dan release `100 ms`. |
| **`BR-07`** | **Lyric Safety Caps & Offset Composition:** Dokumen lirik dibatasi `<= 512 KB` (`524.288 bytes`) dan `<= 2.000` baris (`413_LYRIC_TOO_LARGE` jika melebihi); waktu efektif rendering adalah `playerMs + trackSyncOffsetMs - deviceBtOffsetMs`. |
| **`BR-08`** | **Storage Headroom & 2-Level Hex Cache:** Cache path mengikuti `<cacheRoot>/<sha256[0..1]>/<sha256[2..63]>`; pin offline mensyaratkan sisa disk `>= 1.2x` ukuran masuk; bounce render mix mensyaratkan sisa disk `>= 2.5x` estimasi output. |
| **`BR-09`** | **Automix Proportional Cap & BPM Bounds:** `effectiveBlendMs = min(clamp(requestedSec, 4, 24) * 1000, shortestTrackMs * 0.25)`; beatmatch aktif hanya jika `bpmA / bpmB` berada di `[0.85, 1.18]` (manual `[0.75, 1.35]`). |
| **`BR-10`** | **SQL LIKE Wildcard Escaping:** Semua query teks ke Room wajib melalui `escapeSqlLike()` (meng-escape `\`, `%`, `_`) dan memakai `ESCAPE '\'`. |
| **`BR-11`** | **Export Filename Sanitization:** Nama berkas export wajib `1..100` karakter trimmed dan menolak karakter `.. \ / : * ? " < > |` dengan kode `422_INVALID_FILENAME`. |
| **`BR-12`** | **Non-Destructive Library Guarantee:** Operasi delete playlist, antrean, cache offline, atau mix project tidak pernah menghapus atau mengubah file asli di SAF/`MediaStore`. |

---

## 7. Entity State Machines & Lifecycle Transitions

### 7.1 `PlaybackSession` State Machine (`MobiusStore`)

| Current State | Trigger | Actor | Guard Condition | Next State | Side Effects & UI Feedback |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `IDLE` / Any | `SelectTrackAndPlay(id, dur)` | Listener | `id` blank atau `> 128` chars | `ERROR` | Set `404_TRACK_NOT_FOUND`, tampilkan banner error |
| `IDLE` / Any | `SelectTrackAndPlay(id, dur)` | Listener | `id` valid (`1..128` chars) | `BUFFERING` | Efek `PrepareAudioSource(id)`, reset `positionMs = 0`, crossfade indikator loading |
| `BUFFERING` | `DecoderReady` | System/ExoPlayer | `activeTrackId != null` | `PLAYING` | Efek `StartPlayback`, animasi progress bar & ikon Pause |
| `BUFFERING` / `PLAYING` / `PAUSED` | `PlaybackFailed(code, msg)` | System/Network | - | `ERROR` | Efek `PausePlayback`, simpan error code & Retry CTA |
| `PLAYING` | `Pause` | Listener / OS | - | `PAUSED` | Efek `PausePlayback`, hentikan timer lirik |
| `PAUSED` | `Resume` | Listener / OS | `activeTrackId != null` | `PLAYING` | Efek `StartPlayback`, lanjutkan sweep lirik |
| `PLAYING` / `PAUSED` | `Seek(targetMs)` | Listener / OS | - | *(Same State)* | Clamp `[0, durationMs]`, efek `SeekPlayback(clamped)` |
| `PLAYING` | `ProgressTick(posMs)` | System Timer | - | `PLAYING` | Update `positionMs` (`tnum` counters) |
| `PLAYING` | `EndOfTrack(nextId, dur)` | System | `nextId != null` | `BUFFERING` | Efek `RecordHistoryIfValid` (`BR-01`) + `PrepareAudioSource(nextId)` |
| `PLAYING` | `EndOfTrack(null, 0)` | System | `nextId == null` | `ENDED` | Efek `RecordHistoryIfValid` + `StopForegroundService` |

* **Forbidden Transitions (Explicitly Blocked by `PlaybackSessionUpdate`):**
  * `IDLE -> PLAYING` (dilarang melompati `BUFFERING` via `DecoderReady` atau `Resume`)
  * `ERROR -> PLAYING` (wajib validasi ulang sumber melalui `SelectTrackAndPlay` -> `BUFFERING`)
  * `ENDED -> PAUSED` (dilarang mengaktifkan state `PAUSED` dari `ENDED`)

### 7.2 `OfflineCacheEntry` State Machine

| Current State | Trigger | Guard Condition | Next State | Side Effects |
| :--- | :--- | :--- | :--- | :--- |
| `REMOTE_ONLY` | Request Pin/Cache | `freeDisk >= 1.2x` & kuota cukup (pasca LRU) | `QUEUED` | Enqueue download worker |
| `QUEUED` | Worker Start | Network tersedia | `DOWNLOADING` | Tulis ke `<hex>.part` |
| `DOWNLOADING` | Download Complete | Verifikasi `MediaExtractor` header sukses | `CACHED_VERIFIED` | Rename atomik `.part` -> final hex; simpan byte size |
| `DOWNLOADING` | Network/Probe Fail | - | `FAILED` | Hapus `.part`; tawarkan tombol Retry |
| `CACHED_VERIFIED` | LRU Eviction | `is_pinned == false` & kuota penuh | `EVICTED` | Hapus file hex & row DB |

### 7.3 `MixRenderJob` State Machine (`P1`)

| Current State | Trigger | Guard Condition | Next State | Side Effects |
| :--- | :--- | :--- | :--- | :--- |
| `DRAFT` | Start Analyze | Deck A & Deck B terisi & non-DRM | `ANALYZING` | Hitung BPM/Cuepoint `22,050 Hz` |
| `ANALYZING` | Analysis Done | Durasi > 0 | `READY` | Aktifkan tombol Render |
| `READY` | Trigger Render | Filename lolos `BR-11` & disk `>= 2.5x` | `RENDERING` | Jalankan `MixRenderWorker` |
| `RENDERING` | Complete | File output terverifikasi | `COMPLETED` | Simpan ke `Music/Spofy/` via `MediaStore` |
| `RENDERING` | Cancel | User menekan Batal | `CANCELLED` | Hapus file staging sementara |
| `RENDERING` / `ANALYZING` | IO/Codec Error | - | `FAILED` | Simpan kode error & pertahankan proyek `DRAFT`/`READY` |

---

## 8. UI/UX Architecture, Visual Design System & Apple Liquid Glass Motion

### 8.1 Design Read & Calibration Dials
> **Design Read:** `Reading this as: Personal Mobile Music Player & Audio Studio for daily streaming, local playback, and karaoke/mixing, in an Apple Liquid Glass + Material 3 luminance-grouped style, dial ENERGY 2 / RHYTHM 2 / MOTION 2.`

| Dial | Chosen Value | Operational Meaning in Spofy |
| :--- | :---: | :--- |
| **ENERGY** | `2` (Balanced Focused) | Kanvas netral bersih (`#F4F4F8` Light / `#050508` OLED Dark) dengan satu aksen hangat Soundtrack Ruby (`#C21D32` / `#FF6477`) untuk kontrol transport & item aktif, sehingga artwork album menjadi pusat visual utama. |
| **RHYTHM** | `2` (Varied & Structured) | Kombinasi banner kartu berfitur di bagian atas (`20 dp`), strip carousel horizontal album/artis, dan daftar lagu padat berpemisah garis tipis `0.5 dp` (`divider`), bukan grid kartu seragam yang monoton. |
| **MOTION** | `2` (Smooth & Calibrated) | Transisi `liquifying` berbasis spring teredam kritis (`dampingRatio = 0.85`, `stiffness = MediumLow`) pada dock melayang, kapsul tab aktif, dan morph Mini-Player ke Now-Playing, tanpa animasi memantul liar. |

### 8.2 Composite Reference Architecture & Liquid Glass Layer Discipline
Arsitektur visual menggabungkan **Material 3 Jetpack Compose** dengan prinsip **Apple Liquid Glass (Liquifying)** secara disiplin agar tetap elegan, terbaca jelas, dan patuh aturan aksesibilitas (`antislop` R-10 & R-25):

1. **Strict 2-Layer Glass Dose Cap (Memenuhi Aturan Anti-Slop R-10):**
   * Efek kaca cair (translucent frost + `RenderEffect.createBlurEffect` pada Android 12+ / API 31+ + tepi spekular `0.75 dp`) diterapkan **hanya pada maksimal 2 elemen chrome melayang (floating chrome)**, bukan pada setiap kartu, baris daftar lagu, modal, dan sidebar sekaligus:
     1. **Floating Liquid Glass Navigation & Mini-Player Dock:** Kapsul melayang di bagian bawah layar (`Compact`) atau rel kiri (`Medium`/`Wide`) yang membungkus navigasi 4 tab dan mini-player lagu aktif di atas konten yang bisa di-scroll di belakangnya.
     2. **Now-Playing Floating Control Capsule (`SCR-03`):** Kapsul kontrol transport (Play/Pause/Next/Prev/Lyrics/Timer) yang melayang di atas latar blur artwork album dengan scrim pelindung agar ikon selalu berkontras tinggi.
   * **Konten daftar lagu, kartu album, hasil pencarian, dan dek mixer tetap menggunakan permukaan solid terkelompok luminans (`surface` / `surfaceMuted`)** agar teks judul lagu, nama artis, dan lirik tidak pernah tertabrak latar belakang buram yang sulit dibaca.
2. **Graceful API 26-30 Fallback & Reduce Transparency:**
   * Pada perangkat Android 8.0-11 (`API < 31`) yang belum mendukung `RenderEffect` Compose blur secara native, lapisan kaca otomatis beralih ke permukaan tonal semi-buram (`94%` alpha + border spekular `0.75 dp`) tanpa penalti FPS atau lag.
3. **Material 3 Native Integration:**
   * Menggunakan `ModalBottomSheet` M3 untuk antrean lagu, pengatur EQ, Signal Path Inspector, dan opsi lagu; `Scaffold` edge-to-edge dengan sinkronisasi `WindowInsets` (`navigationBars`, `statusBars`, `ime`).

### 8.3 Dual-Theme 16-Token Palette, Liquid Glass Extensions & Verified WCAG Contrast Audit

Seluruh pasangan warna di bawah telah diverifikasi secara matematis dengan skrip pemeriksa kontras WCAG 2.x (`contrast-check.py`):

#### A. Base 16-Token Semantic Contract

| Semantic Token | Light Hex | Dark Hex (OLED) | Paired Surface | Verified Ratio (Light / Dark) | Functional Role |
| :--- | :--- | :--- | :--- | :---: | :--- |
| `background` | `#F4F4F8` | `#050508` | Root canvas | - | Kanvas dasar Cool Quartz (Light) / OLED Obsidian (Dark) |
| `surface` | `#FFFFFF` | `#121218` | Over `background` | - | Kartu konten solid, sheet modal, daftar track utama |
| `surfaceMuted` | `#E8E8EF` | `#1D1D26` | Over `surface` | - | Kolom cari, wadah slider, track segmented control |
| `textPrimary` | `#18181D` | `#F5F5F8` | `surface` / `background` | **17.69:1** / **17.15:1** (`AAA`) | Judul lagu, header layar, teks lirik aktif |
| `textSecondary` | `#545460` | `#A6A6B4` | `surface` / `background` | **7.46:1** / **7.76:1** (`AAA`) | Nama artis, metadata bitrate, durasi, lirik non-aktif |
| `accentPrimary` | `#C21D32` | `#FF6477` | `surface` | **5.97:1** / **6.52:1** (`AA+`) | Soundtrack Ruby: tombol Play utama, tab/slider aktif, sorotan lirik |
| `onAccent` | `#FFFFFF` | `#260309` | `accentPrimary` | **5.97:1** / **6.68:1** (`AA+`) | Teks & ikon di atas tombol solid `accentPrimary` |
| `accentTint` | `#FDECEF` | `#2E1218` | `surface` | - | Latar pill status sekunder, tombol aksi lunak, indikator aktif |
| `onAccentTint` | `#9E1426` | `#FF9EAA` | `accentTint` | **7.13:1** / **8.82:1** (`AAA`) | Teks/ikon di dalam wadah `accentTint` |
| `divider` | `#D4D4DF` | `#2A2A36` | `surface` | - | Pemisah baris tipis `0.5 dp` |
| `errorContainer` | `#FEECEE` | `#261014` | `surface` | - | Wadah banner error jaringan / stream gagal |
| `onError` | `#B42318` | `#FCA5A5` | `errorContainer` | **5.78:1** / **9.48:1** (`AA+`) | Teks & ikon pesan gagal |
| `errorPrimary` | `#B42318` | `#C83228` | `surface` | - | Tombol aksi destruktif & Retry prioritas tinggi |
| `onErrorPrimary` | `#FFFFFF` | `#FFFFFF` | `errorPrimary` | **6.57:1** / **5.33:1** (`AA+`) | Teks di atas `errorPrimary` |
| `successContainer` | `#E8FAEE` | `#0E2419` | `surface` | - | Badge offline terverifikasi & render mix selesai |
| `onSuccess` | `#116632` | `#86EFAC` | `successContainer` | **6.51:1** / **11.64:1** (`AA+`) | Ikon & label status sukses |

#### B. Liquid Glass Extension Tokens (Derived from Base Palette)

| Glass Token | Light Spec | Dark Spec | Purpose & Contrast Guard |
| :--- | :--- | :--- | :--- |
| `glassContainerTint` | `#FFFFFF` @ `72%` alpha (API 31+ blur `24.dp`), fallback `#F9F9FC` @ `94%` alpha | `#181820` @ `72%` alpha (API 31+ blur `24.dp`), fallback `#16161E` @ `94%` alpha | Lapisan dock melayang & kapsul transport di atas konten |
| `glassSpecularBorder` | Linear gradient `45deg`: `#FFFFFF` @ `75%` -> `#C8C8D6` @ `45%` (`0.75.dp`) | Linear gradient `45deg`: `#FFFFFF` @ `22%` -> `#4A4A5C` @ `12%` (`0.75.dp`) | Efek tepi kaca refraktif khas Apple Liquid Glass tanpa bayangan berat |
| `glassTextScrim` | `#FFFFFF` @ `55%` vertical scrim sebelum teks | `#050508` @ `60%` vertical scrim sebelum teks | Menjamin teks di atas artwork/blur tetap `>= 4.5:1` di area terterang sekalipun |

* **Theme Interpolation:** Perubahan Light <-> Dark menginterpolasi seluruh 16 token + token kaca secara serempak selama **`360 ms` (`FastOutSlowInEasing`)** bersama system status bar & navigation bar (ikon crossfade `180 ms`). Di mode Reduce Motion (`ANIMATOR_DURATION_SCALE == 0f`), interpolasi dipersingkat menjadi crossfade warna `120 ms`.

### 8.4 Typography Scale & Concentric Geometry
* **Font Stack:** Native Android `FontFamily.SansSerif` (Roboto / sistem perangkat) untuk performa rendering tinggi, tanpa membebani ukuran APK dengan font custom raksasa, dipadukan `fontFeatureSettings = "tnum"` (tabular numerals) pada seluruh penghitung waktu, BPM, bitrate, dan ukuran cache agar angka tidak bergetar saat bergerak.
* **Type Scale:**
  * `displayLarge`: `36 sp / 42 sp`, ExtraBold (`800`), `-0.5 sp` tracking (Splash & judul halaman Now Playing).
  * `headlineSmall`: `24 sp / 30 sp`, Bold (`700`), `-0.3 sp` tracking (Header layar `Home`, `Search`, `Library`, `Studio`).
  * `titleMedium`: `16 sp / 22 sp`, SemiBold (`600`) (Judul lagu di Player, judul kartu album, judul modal).
  * `bodyLarge`: `15 sp / 22 sp`, Regular (`400`) (Teks lirik karaoke & input kolom pencarian).
  * `bodyMedium`: `14 sp / 20 sp`, Regular (`400`) (Judul baris daftar lagu, pesan error).
  * `bodySmall`: `12 sp / 16 sp`, Regular (`400`) + `tnum` (Nama artis, durasi `03:42`, codec `OPUS 160 kbps`, ukuran MB).
  * `labelLarge`: `14 sp / 20 sp`, SemiBold (`600`) + `tnum` (Tab navigasi, chip filter, CTA).
* **Concentric Radius Hierarchy (Anti-Slop R-11: tidak membuat semua elemen bulat seragam):**
  * Floating Liquid Glass Dock & Navigation Pill: Full capsule (`RoundedCornerShape(32.dp)` untuk dock besar, `CircleShape` untuk tab aktif geser) dengan padding dalam `6 dp` sehingga kapsul anak konsentris terhadap kapsul luar.
  * Modal Bottom Sheets (`EQ`, `Queue`, `Signal Path`): `24 dp` sudut atas, max width `520 dp` di tablet.
  * Featured Hero Cards / Album Grid Cards: `18 dp` radius, gap `16 dp`, tanpa garis tepi tebal.
  * Search Bar & Input Fields: `14 dp` radius (`surfaceMuted`).
  * Album Artwork Thumbnails (list row): `10 dp` radius (`48 x 48 dp` atau `52 x 52 dp`).
  * List Rows: Pemisah garis tipis `0.5 dp` (`divider`), tanpa kotak pembungkus per baris.

### 8.5 Screen Inventory (`SCR-XX`)

| Screen ID | Route / View | Core Components & Primary Actions | Linked `FR-XX` |
| :--- | :--- | :--- | :--- |
| `SCR-01` | `home` (Discover & Charts) | Filter chip (`Songs Only`, `Albums`, `Include Videos`), Charts Top 01..50, Personal Top Songs, Quick Picks | `FR-01` |
| `SCR-02` | `search` (Unified Search) | Search bar dengan clear button, scope chips (`Songs`, `Artists`, `Albums`, `Local`), riwayat cari, hasil gabungan + Artist/Album detail sheet | `FR-02` |
| `SCR-03` | `now_playing` (Sheet / Wide Pane) | Artwork blur backdrop + scrim, Transport Liquid Glass Capsule, scrubber `tnum`, tombol EQ / Signal Path / Pin Offline / Share / Vocal Reducer, tab Lirik GPU | `FR-03`, `FR-04`, `FR-05`, `FR-07`, `FR-10` |
| `SCR-04` | `library` (Local, Playlists & Cache) | Tab `Playlists`, `Offline Pins`, `Local Files`, tombol import SAF, daftar playlist dengan total lagu & durasi | `FR-06`, `FR-07` |
| `SCR-05` | `playlist_queue` (Detail & Queue Sheet) | Daftar lagu dapat di-reorder (`48x48 dp` drag handle + tombol Naik/Turun aksesibel), toggle Automix playlist & slider durasi blend | `FR-06`, `FR-09` |
| `SCR-06` | `studio` (Dual-Deck Mixer - `P1`) | Dek A & Dek B side-by-side/stacked, waveform overview, kurva crossfade (`EQUAL_POWER`/`EQ_BASS_SWAP`/`LINEAR`/`HARD_CUT`), BPM sync indicator, tombol Render Mix | `FR-08`, `FR-09`, `FR-11` |
| `SCR-07` | `diagnostics_eq` (Modal Bottom Sheet) | 5-Band EQ slider (`60Hz..14kHz`), ReplayGain toggle, Signal Path 3-tahap jujur, slider Kalibrasi Lirik & Bluetooth Latency Offset (`0..600 ms`) | `FR-03`, `FR-04`, `FR-05` |
| `SCR-08` | `settings` (Preferences & Storage) | Toggle tema Light/Dark, pilih batas kuota cache (`512 MB..10 GB`), tombol bersihkan cache non-pinned, info versi & reset offset Bluetooth | `FR-04`, `FR-07` |

### 8.6 Mandatory 5-State UI Contract
Setiap layar (`SCR-01`..`SCR-08`) wajib mengimplementasikan kelima state berikut:
1. **Loading:** Jika beban data melebihi `150 ms`, tampilkan skeleton placeholder berstruktur (atau indikator progres) dan nonaktifkan pemicu ganda pada CTA aksi.
2. **Empty:** Tampilkan ikon kontekstual, teks penjelasan alasan kosong, dan tepat satu tombol aksi utama (misal di `SCR-04` Lokal: `"Pustaka lokal belum dipindai. Pilih folder musik di perangkat Anda."` + tombol `"Pilih Folder Musik"`).
3. **Populated:** Urutan default deterministik (maksimal 50 item per halaman / lazy pagination), judul terpotong rapi 1 baris dengan ellipsis, seluruh angka waktu/BPM memakai `tnum`.
4. **Error:** Banner atau kartu `errorContainer` berisi pesan non-teknis yang menyebut penyebab kegagalan + tombol `errorPrimary` `"Coba Lagi"`, tanpa menghapus teks pencarian atau form input pengguna.
5. **Destructive Confirmation:** Sheet/dialog konfirmasi yang menyebut nama item yang dihapus (misalnya `"Hapus playlist 'Lagu Santai'? File audio asli di penyimpanan tidak akan terhapus."`) sebelum menghapus playlist, membersihkan cache, atau membatalkan render mix.

### 8.7 Responsive 3-Breakpoint Reflow & Safe Areas
* **Compact (`< 600 dp`, Smartphone Portrait):**
  * Konten memakai `contentPadding` bawah yang cukup (`>= 148 dp`) agar item terbawah daftar lagu dapat di-scroll melewati **Floating Liquid Glass Mini-Player + Bottom Pill Nav** (patuh aturan `antislop-layoutmobile`).
* **Medium (`600..839 dp`, Tablet Portrait / Foldable):**
  * Navigasi berpindah ke **Floating Liquid Glass NavigationRail** di sebelah kiri; grid album menggunakan 2 kolom; Mixer (`SCR-06`) menampilkan Dek A dan Dek B bersebelahan.
* **Wide (`>= 840 dp`, Tablet Landscape / Desktop Mode):**
  * Tata letak 2 panel asimetris: panel kiri (`weight = 1.08f`) menampilkan katalog/playlist atau Studio Mixer, panel kanan (`weight = 0.92f`) menampilkan Now-Playing + Lirik Karaoke GPU atau Antrean Lagu secara permanen tanpa harus membuka sheet baru.
* **IME & Accessibility Guardrails:**
  * Layar `SCR-02` dan form modal memakai `imePadding()` agar keyboard tidak menutupi kolom pencarian atau input nama berkas.
  * Semua tombol ikon memiliki `contentDescription` bermakna dan minimal area sentuh `48 x 48 dp` (`minimumInteractiveComponentSize`).

### 8.8 Smooth Motion Architecture ("Liquifying" Physics & Anti-Jank Laws)

| Surface / Interaction | Trigger | Physics / Curve & Timing | Animated Properties (GPU Only) |
| :--- | :--- | :--- | :--- |
| **Theme Switch** | Light <-> Dark | `360 ms FastOutSlowInEasing`; ikon `180 ms` crossfade | 16 tokens + glass tints + OS system bars |
| **Liquid Pill Indicator** | Ganti Tab Nav | `spring(dampingRatio = 0.85f, stiffness = MediumLow)` | `graphicsLayer { translationX, scaleX }` kapsul sorotan kaca |
| **Mini-Player <-> Sheet Morph** | Tap Mini-Player / Swipe Down | `spring(dampingRatio = 0.86f, stiffness = MediumLow)` + `fadeIn(220 ms)` | `graphicsLayer` bounds/scale + crossfade artwork/controls (`latestItem` retained saat exit) |
| **Tactile Press (Buttons/Rows)** | Press / Release | `spring(dampingRatio = 0.78f, stiffness = Medium)` + `110 ms` tint | `graphicsLayer { scaleX/Y = 0.97f; alpha = 0.72f }` (tanpa default ripple keras di pill kaca) |
| **Async Content Swap** | Idle/Load/Ready/Err | Keyed by **`contentKey = trackId / queryKey`**, `fadeIn(240)+scaleIn(0.985)` / `fadeOut(180)` | `alpha`, micro-`scale`, `animateContentSize(NoBouncy)` |
| **GPU Lyric Word Sweep** | `PLAYING` frame clock | `withFrameNanos` (`60/120 Hz` native) | `drawWithContent` GPU clip rect & scroll offset halus `300 ms` saat pindah baris |
| **Floating Error/Status Banner** | Offline / Toast | Enter `spring(0.85, MediumLow)` + `fadeIn(240)`; Exit `fadeOut(180)` | `translationY`, `alpha`, `scale` |

**Reduce Motion (`ANIMATOR_DURATION_SCALE == 0f`):** Seluruh translasi spasial (`translationX/Y`, `scale` morph) dinonaktifkan menjadi pergantian crossfade warna/opasitas `120 ms` atau instan.

---

## 9. Conceptual Data Model & Data Governance

### 9.1 Core Entity Dictionary (Room SQLite)

| Entity (`Table`) | Key Attributes | Uniqueness & Indexes | Relationships | Deletion Policy |
| :--- | :--- | :--- | :--- | :--- |
| `TrackEntity` (`tracks`) | `id`, `source_type` (`YT_MUSIC`, `LOCAL_SAF`, `MIX_EXPORT`), `external_id`, `title`, `artist`, `album`, `duration_ms`, `codec`, `sample_rate_hz`, `bit_depth`, `bitrate_kbps`, `is_lossless`, `stream_or_uri`, `stream_expires_at_ms`, `artwork_uri`, `bpm_tenths`, `is_available`, `updated_at_ms` | `UNIQUE(source_type, external_id)`; `INDEX(title, artist)`; `INDEX(source_type)` | 1-to-1 `LyricDocumentEntity`, `OfflineAssetEntity`; 1-to-N `PlaylistTrackEntity`, `PlaybackHistoryEntity` | Soft hide (`is_available = 0`) jika sumber lokal hilang; tidak menghapus file fisik |
| `LyricDocumentEntity` (`lyric_documents`) | `track_id (PK)`, `sync_tier` (`WORD`/`LINE`/`PLAIN`/`NONE`), `raw_lrc_content`, `source_origin` (`EMBEDDED`/`SIDECAR`/`YTMUSIC`/`LRCLIB`), `sync_offset_ms`, `fetched_at_ms` | `PK(track_id)` | FK -> `tracks.id` (`CASCADE`) | Cascade saat track dihapus |
| `PlaylistEntity` (`playlists`) | `id (PK)`, `name`, `description`, `automix_enabled`, `blend_duration_sec`, `created_at_ms`, `updated_at_ms` | `INDEX(updated_at_ms)` | 1-to-N `PlaylistTrackEntity` | Hard delete row playlist saja |
| `PlaylistTrackEntity` (`playlist_tracks`) | `id (PK)`, `playlist_id`, `track_id`, `sort_order`, `added_at_ms` | `UNIQUE(playlist_id, sort_order)`; `INDEX(playlist_id)`, `INDEX(track_id)` | FK -> `playlists.id` (`CASCADE`), `tracks.id` (`RESTRICT`) | Cascade saat playlist dihapus |
| `MixProjectEntity` (`mix_projects`) | `id (PK)`, `title`, `deck_a_track_id`, `deck_b_track_id`, `deck_a_cue_out_ms`, `deck_b_cue_in_ms`, `blend_duration_ms`, `crossfade_curve`, `bpm_sync_enabled`, `deck_a_trim_tenths_db`, `deck_b_trim_tenths_db`, `automation_events_json`, `status`, `exported_track_id`, `updated_at_ms` | `INDEX(updated_at_ms, status)` | Referensi `tracks.id` | Hapus metadata proyek saja |
| `PlaybackHistoryEntity` (`playback_history`) | `id (PK)`, `track_id`, `played_at_ms`, `listen_duration_ms`, `completed_flag` | `INDEX(track_id, played_at_ms)` | FK -> `tracks.id` (`CASCADE`) | Cascade saat track dihapus |
| `OfflineAssetEntity` (`offline_assets`) | `track_id (PK)`, `local_cache_path`, `file_size_bytes`, `sha256_or_probe_ok`, `is_pinned`, `status`, `last_accessed_ms` | `INDEX(is_pinned, last_accessed_ms)` | FK -> `tracks.id` (`CASCADE`) | Hapus file hex + row DB |
| `BluetoothOffsetEntity` (`bt_device_offsets`) | `device_key (PK)`, `device_name`, `latency_offset_ms`, `updated_at_ms` | `PK(device_key)` | Standalone per output device | Dapat direset dari `SCR-08` |

### 9.2 Data Governance Rules
1. **Zero Floating-Point Persistence Drift:** Seluruh field desimal seperti dB EQ/trim (`tenths_db`) dan tempo (`bpm_tenths`) wajib disimpan sebagai integer.
2. **Parameterized Queries:** Pencarian memakai Room binding parameter dan `escapeSqlLike()`, dilarang melakukan string concatenation SQL.
3. **No Server PII:** Aplikasi tidak menyimpan password pengguna, token kartu kredit, atau log analitik ke server eksternal.

---

## 10. Non-Functional Requirements (`NFR-XX`)

* **`NFR-PERF-01` (UI & Frame Budget):** Navigasi antar-tab, scroll `LazyColumn` daftar lagu, dan penyapuan lirik GPU berjalan stabil pada refresh rate layar (`60/120 Hz`) tanpa alokasi bitmap/layout pass berulang di callback animasi.
* **`NFR-PERF-02` (Local Query Speed):** Pencarian Room SQLite pada `<= 10.000` track selesai `< 50 ms`; pembacaan folder SAF dijalankan per batch transaksi 50-item di `Dispatchers.IO`.
* **`NFR-SEC-01` (Transport & Input Safety):** Seluruh koneksi jaringan wajib HTTPS TLS (`usesCleartextTraffic="false"`); validasi nama berkas export menolak path traversal (`422_INVALID_FILENAME`); batasan input lirik `512 KB` mencegah OutOfMemoryError.
* **`NFR-REL-01` (Service & Focus Resilience):** Pemutaran bertahan di background melalui `MediaSessionService`, menghentikan suara saat earphone dicabut (`ACTION_AUDIO_BECOMING_NOISY`), dan menangani `AudioFocus` sementara (ducking saat notifikasi/navigasi, pause saat panggilan masuk).
* **`NFR-A11Y-01` (WCAG & Reduce Motion):** Seluruh pasangan warna terverifikasi `>= 4.5:1` teks normal (`>= 3.0:1` komponen besar/ikon); target sentuh `>= 48 x 48 dp` dengan jarak `>= 8 dp`; dukungan font scale hingga `200%` tanpa memotong kontrol; kepatuhan penuh terhadap `ANIMATOR_DURATION_SCALE == 0f`.

---

## 11. External Integrations & Fallbacks

| Service | Purpose | Direction & Protocol | Auth Method | Failure / Fallback Behavior |
| :--- | :--- | :--- | :--- | :--- |
| **YouTube Music (InnerTube / `NewPipeExtractor`)** | Pencarian resmi (`Songs`, `Albums`, `Artists`), Charts, dan resolusi stream audio `Opus`/`AAC` | Outbound HTTPS REST (`OkHttp`) | Anonim / Client Context spoofing & PO Token fallback | Retry max 2x lintas client context (`ANDROID_MUSIC`/`WEB_REMIX`/`IOS`); jika gagal tampilkan retry CTA + fallback ke cache offline |
| **LRCLIB API (`lrclib.net`)** | Pengambilan lirik tersinkronisasi (`.lrc` & YAML word-sync) | Outbound HTTPS REST (`Retrofit`) | Tanpa key; wajib header `User-Agent` aplikasi | Hormati HTTP `429 Retry-After` + jitter; fallback ke lirik YouTube Music, file lokal `.lrc`, atau pesan kosong |
| **Android `MediaStore` & SAF** | Pemindaian audio lokal & penyimpanan file export mix | Local IPC / ContentResolver | Runtime permission / SAF URI persistable | Jika izin ditolak, fitur online tetap berjalan normal; tawarkan pemilih folder SAF |

---

## 12. Vertical-Slice Roadmap

1. **Phase 1 (Foundation & Clean Spec - Selesai / Tersinkronisasi):**
   * Setup Gradle Kotlin 2.0 + Compose BOM + Room KSP + Media3, `.gitignore` bersih tanpa folder build, 16-token Dual Palette + Liquid Glass surface tokens (`SpofyTheme`), `MobiusLoop` state machine, Room entities & DAOs (`SpofyDao`, `SpofyDatabase`), `DspMathEngine`, `OfflineCacheManager`, `LrcParser`, dan unit test terverifikasi.
2. **Phase 2 (Real Catalog, Media3 Playback & GPU Karaoke - `P0`):**
   * Integrasi client InnerTube Music / `NewPipeExtractor` terfilter `Songs`/`Albums`/`Artists`, resolver `ChunkedRangeDataSource` + auto-refresh URL kadaluwarsa, pemutar inti `Media3 ExoPlayer` di `SpofyMediaSessionService` + custom 5-Band EQ & ReplayGain `AudioProcessor`, pengindeks lokal SAF/`MediaStore`, lirik `YouTube Music + LRCLIB` + `withFrameNanos` GPU sweep + Bluetooth Offset slider, serta UI Liquid Glass lengkap (`SCR-01`..`SCR-05`, `SCR-07`, `SCR-08`).
3. **Phase 3 (Dual-Deck Mixer Studio, Automix & Bounce - `P1`):**
   * Implementasi layar `SCR-06`, penyaluran PCM non-DRM ke `AudioBusEngine` (`Oboe` C++ `SpscRingBuffer` / dual-bus) dengan `EQ_BASS_SWAP` biquad nyata, integrasi `CuepointBeatAnalyzer` untuk Automix, Mid-Side Vocal Reducer `250..4000 Hz`, dan `MixRenderWorker` (`WorkManager`) ekspor ke `Music/Spofy/`.
4. **Phase 4 (Hardening, NDK Time-Stretch & Personal Build Verification - `P2`):**
   * Integrasi opsional `Signalsmith Stretch` (C++ `-O3` via `-PenableNdk=true`) untuk BPM beatmatching, audit performa `JankStats` (60/120 Hz) di perangkat nyata, verifikasi font scale 200% & Reduce Motion, dan kompilasi APK Release ter-minify untuk pemasangan pribadi.

---

## 13. Risk Register, Trade-offs & Open Questions

### 13.1 Risk Matrix (`RSK-XX`)

| ID | Risk | Likelihood | Impact | Concrete Mitigation |
| :--- | :--- | :---: | :---: | :--- |
| **`RSK-01`** | YouTube memperketat *PO Token* / mengubah skema player cipher sehingga stream mengembalikan `HTTP 403` | High | High | Pisahkan `StreamResolver` di modul terisolasi dengan multi-client fallback (`NewPipeExtractor` + InnerTube context switcher) agar pembaruan parser cepat tanpa menyentuh UI/player. |
| **`RSK-02`** | `RenderEffect` blur Liquid Glass menyebabkan frame drop di HP kelas menengah atau tidak jalan di Android 8-11 (`API 26-30`) | Medium | Medium | Batasi efek blur maksimal di 2 lapisan floating chrome (`R-10`), cache backdrop statis saat sheet diam, dan sediakan fallback tonal solid `94%` alpha untuk `API < 31`. |
| **`RSK-03`** | LRCLIB memblokir IP dengan `429` saat melakukan pemindaian massal perpustakaan lokal | Medium | Low | Selalu baca lirik on-demand saat lagu diputar (bukan batch scraping latar belakang), kirim `User-Agent` valid, dan simpan hasil permanen di Room. |
| **`RSK-04`** | Drift audio Bluetooth (`150-500 ms`) membuat lirik karaoke terlihat mendahului suara | High | Medium | Sediakan slider *Bluetooth Latency Offset* per perangkat output (`0..600 ms`) di `SCR-07` yang tersimpan di Room `bt_device_offsets`. |

### 13.2 Architectural & Design Trade-offs
* **`Media3 ExoPlayer` sebagai mesin utama vs Custom `FFmpeg + Oboe`:** Untuk katalog YouTube Music `Opus/AAC` dan file lokal umum, `ExoPlayer` memberi dukungan decoding native, gapless playback, HTTP range, dan integrasi `MediaSessionService` dengan risiko bug jauh lebih kecil dibanding menulis decoder JNI dari nol. Jalur C++ `Oboe` tetap dipertahankan sebagai engine studio opsional untuk Dual-Deck Mixer.
* **Liquid Glass Chrome-Only vs Full-Glass Cards:** Menerapkan blur hanya pada dock navigasi melayang dan kapsul transport menjaga estetika Apple Liquid Glass sekaligus melindungi keterbacaan teks judul lagu dan lirik di bawah standar WCAG AA.

### 13.3 Open Questions (Resolved with Defaults)
* **Opsi sinkronisasi server musik pribadi (`Navidrome` / `OpenSubsonic`):** Ditunda ke `P2` setelah seluruh jalur YouTube Music + Lokal (`P0`) dan Studio Mixer (`P1`) stabil; struktur `SourceType` dapat diperluas di migrasi database Room versi 2.

---

## 14. Traceability Matrix & Verification Blueprint

| Goal / Requirement Area | Linked `FR` / `NFR` | Linked `BR` | Linked `SCR` / Design Check | Entities | Verification / `TC-XX` |
| :--- | :--- | :--- | :--- | :--- | :--- |
| Filtered Official Music Catalog & Search | `FR-01`, `FR-02`, `NFR-PERF-02` | `BR-01`, `BR-02`, `BR-10` | `SCR-01`, `SCR-02` (5-State + `escapeSqlLike`) | `TrackEntity`, `PlaybackHistoryEntity` | SQL escaping test & search filter unit test (`TC-01`..`03`) |
| Background Media3 Playback & State Guards | `FR-03`, `NFR-REL-01` | `BR-03`, `BR-04` | `SCR-03`, `SCR-07` (Mini-Player morph) | `TrackEntity` | `MobiusPlaybackTest` + `MockWebServer` Range header test (`TC-04`..`06`) |
| 5-Band EQ, ReplayGain & Signal Path | `FR-04`, `NFR-PERF-01` | `BR-05`, `BR-06` | `SCR-07` (Truthful codec/hardware display) | DataStore Preferences | `DspMathEngineTest` EQ clamp & LUFS headroom (`TC-07`..`08`) |
| GPU Karaoke Lyrics & Bluetooth Offset | `FR-05`, `NFR-A11Y-01` | `BR-07` | `SCR-03`, `SCR-07` (`withFrameNanos`, offset slider) | `LyricDocumentEntity`, `BluetoothOffsetEntity` | `LrcParser` size/BOM/sort test + offset math check (`TC-09`..`11`) |
| Local Library, Playlists & 2-Level Cache | `FR-06`, `FR-07`, `NFR-SEC-01` | `BR-08`, `BR-11`, `BR-12` | `SCR-04`, `SCR-05`, `SCR-08` (Destructive modal) | `PlaylistEntity`, `PlaylistTrackEntity`, `OfflineAssetEntity` | `SecurityAndCacheTest` path traversal & 2-level hex layout (`TC-12`..`15`) |
| Dual-Deck Mixer, Automix & Mix Export (`P1`) | `FR-08`..`FR-11` | `BR-06`, `BR-09`, `BR-11` | `SCR-06` (Equal-Power, Bass-Swap, Soft Limiter) | `MixProjectEntity`, `TrackEntity` | `DspMathEngineTest` limiter/Automix/mono bypass (`TC-16`..`20`) |
| Dual-Theme WCAG Contrast & Liquid Glass Motion | `NFR-A11Y-01`, `NFR-PERF-01` | - | Light/OLED Dark (`>= 4.5:1`), 2-layer glass cap, `360ms` sync, Reduce Motion | Theme Tokens (`SpofyTheme`) | `contrast-check.py` 20/20 pairs PASS + visual breakpoint/motion audit (`TC-21`..`22`) |


---

## 15. Addendum v2.0 — Spotify Android UX Parity (Steps 1–4) & 120Hz Performance Architecture

*Pembaruan berdasarkan observasi langsung aplikasi Spotify Android pada perangkat `Samsung SM-A556E` (`RRCX500YJCD`, 18 screenshot bukti) dan audit performa kode `loomplay-android`.*

### 15.1 Tambahan Layar & Fitur (`SCR-09`..`SCR-13`)

| Screen ID | Route / Overlay | Deskripsi & Komponen Utama |
| :--- | :--- | :--- |
| `SCR-09` | `profile_overlay` | Header gradasi terracotta-ke-`#121212`, avatar bulat `104 dp`, nama tampilan & bio yang bisa diedit, tombol `Edit`, daftar Playlist (kolase 2×2 + badge Mixed), daftar Artis yang baru diputar |
| `SCR-10` | `listening_stats` | Chip periode (`7 Hari`, `30 Hari`, `Semua`), kartu KPI 2×2 (Menit Dengar, Total Putar, Artis Unik, Lagu Unik), daftar Lagu Teratas (dapat diketuk untuk putar) & Artis Teratas |
| `SCR-11` | `recents_history` | Riwayat pemutaran kronologis (`playback_history`, termasuk pindah lagu >= 20 dtk) dikelompokkan per hari (`Hari ini`, `Kemarin`, `Minggu ini`, `Lebih lama`) |
| `SCR-12` | `full_settings` | Pengaturan & Privasi penuh berkategori: *Profil*, *Pemutaran & Wilayah*, *Equalizer & Audio DSP*, *Penyimpanan & Cache Offline*, *Tampilan & Privasi* |
| `SCR-13` | `category_hub` | Halaman hub kategori/genre dari Search (hero gradasi diagonal, shelf rilis/album pilihan, daftar lagu terpopuler tanpa mengubah teks pencarian; tanpa ikon/fitur kamera) |

### 15.2 Spesifikasi Normal Playlist vs Mixed Playlist (Room Schema v2)

* **Migrasi Room `v1 → v2` (`MIGRATION_1_2`):**
  * Kolom baru `tracks.camelot_key TEXT` untuk notasi kunci harmonis Camelot (`1A..12B`).
  * Indeks komposit baru pada `tracks(source_type, is_available, updated_at_ms)`, `tracks(is_available, updated_at_ms)`, `playback_history(completed_flag, played_at_ms, track_id)`, dan `playback_history(played_at_ms)`.
  * Tabel baru `playlist_transitions` (`id`, `playlist_id` FK CASCADE, `from_track_id`, `to_track_id`, `preset_name`, `transition_bars`, `volume_style`, `eq_style`, `filter_style`, `effect_style`, `looping_style`, `beatmatching_enabled`, `deck_a_offset_ms`, `deck_b_offset_ms`, `is_custom`, `updated_at_ms`).
* **Perbedaan UI & Perilaku:**
  * **Normal Playlist:** Subtitle `Playlist • N lagu`, tombol Play hijau solid `#1ED760`, daftar lagu bersih tanpa telemetri DJ.
  * **Mixed Playlist (`automix_enabled = true`):** Subtitle ikon fader + `Mixed playlist • N lagu`, byline `Mixed by <nama>`, **`MixedPlayFab`** (piringan CDJ metalik + halo neon `#1ED760`), pill `Mix` ber-border chrome-beveled, tombol `Urutkan BPM`, telemetri `<bpm> bpm` + badge warna `CamelotKeyBadge` pada setiap lagu, garis timeline vertikal + pill `Auto` / `Custom` antar lagu yang membuka `StudioScreen` dalam mode simpan transisi ke playlist, serta transisi volume Automix halus saat pemutaran live.

### 15.3 Arsitektur Performa 120Hz (`NFR-PERF-03`..`06`)

* **`NFR-PERF-03` (Zero-Allocation Audio Hot Path):** `SpofyAudioProcessor` menggunakan pre-allocated biquad array, caching koefisien (`delta > 1e-4`), dan direct buffer copy fast-path saat bypass atau flat.
* **`NFR-PERF-04` (No Main-Thread DNS & Fast TTFB):** `SecurityGuard.isSafeRemoteHttpsUrl()` menghindari `InetAddress.getByName()` sinkron di Main thread; `YouTubeChunkedDataSource` memakai `ThreadPoolExecutor` terbatas 2 thread, pembatalan `activeCall`, dan streaming bertahap 32 KiB.
* **`NFR-PERF-05` (Low-Churn Compose Tree):** Menghapus 23 `animateColorAsState` di `SpofyTheme`, mengganti `Modifier.composed` dengan modifier ringan, draw-phase `MiniEqualizerBars` & `AmbientBackdropLayer` + LRU cache warna, binary search lirik `O(log n)`, `SpofyArtworkImage` berukuran presisi tanpa crossfade list, meratakan seluruh loop `forEach` di `LazyColumn`, memisahkan `StudioPlayheadState` (~30 Hz) dari `StudioUiState`, mengganti `AnimatedContent` tab utama dengan `SaveableStateHolder`, serta menghentikan ticker Mini-Player saat layar Now Playing terbuka.
* **`NFR-PERF-06` (Isolated OkHttp & Throttled Progress):** Pool OkHttp Coil terpisah (`maxRequestsPerHost = 12`) dari streaming/API; `MixRenderWorker` menulis progres DB minimal tiap selisih `>= 4%`.


---

## 16. Addendum v2.1 — Video+Audio Frame-by-Frame Fidelity (19:59.88 Spotify Study)

*Disusun dari dekomposisi 1.200 frame (1 fps, 100 contact sheet) dan analisis audio `48 kHz` stereo pada rekaman `Screen_Recording_20261219_163207_Spotify.mp4` (`00:00–19:59.88`). Mayoritas segmen `00:19.9–18:54.0` membedah Mix Transition Editor Spotify (*Thriller* `119 bpm / 12A` -> *Wake Me Up* `111 bpm / 8B`) di seluruh parameter Volume, EQ, Filter, Effects, Looping, dan 12 preset (`Auto..No transition`).*

### 16.1 Peningkatan Audio & DSP (`DualDeckStudioEngine`, `SpofyAudioProcessor`, `SpofyViewModel`)

* **Normalisasi Loudness Dinamis (`SpofyAudioProcessor.kt`):** Menambahkan `setTrackLoudness(measuredLufs, peakLinear)` dengan ramping gain per blok (`targetNormGain` -> `smoothedNormGain`) dan flush state `wasActiveDsp` saat transisi aktif ke bypass/flat.
* **True 3-Band EQ Fade (`DualDeckStudioEngine.kt`):** Menambahkan `highOutA`/`highInB` terpisah pada `EvaluatedEqPoint` agar pita bass, mid, dan high pada `THREE_BAND_FADE` bergerak independen.
* **Isolator Bass Dalam & Headroom Bebas Kliping:** Cascaded 2-stage low-shelf (`-42 dB @ 190 Hz`), per-sample gain ramp, redaman overlap dinamis saat `sumVol > 1.25f`, dan batas puncak `-1.0 dBTP` (`0.891f`) untuk mencegah 8 sampel clipping yang terukur pada `Overlap` / `Cut in fade out` Spotify.
* **Zero-Gap Preview Wrap-Around:** Memanggil `positionDecksForTransitionFraction(0f)` dan `dspState.resetCrossfadeWrap()` saat loop selesai, menghilangkan jeda sunyi `400–1.150 ms` (median `650 ms`) yang terjadi pada editor Spotify.
* **Resampling Halus, Reverb, & Deteksi Kunci Nyata:** Interpolasi linear fraksional pada Deck B, reverb 4-comb Schroeder (`1117, 1327, 1559, 1811`) dengan low-pass damping + tail-cut ramp `3%`, serta detektor Camelot `detectCamelotKeyFromMono()` berbasis Goertzel 12-bin dengan **window Hann + `omega` kontinu eksak** yang dikorelasikan ke profil Krumhansl-Schmuckler.
* **Automix Live Playlist (`SpofyViewModel.kt`):** Polling `50 ms` selama jendela fade (`200 ms` saat idle), melewati fade pada transisi `NO_TRANSITION`, dan memakai kurva equal-power `sin(x * PI/2)`.

### 16.2 Peningkatan UI & Interaksi (`StudioScreen.kt`, `LibraryScreen.kt`)

* **Undo/Redo Kontekstual (`StudioScreen.kt`):** Pill `[↶ | ↷]` hanya muncul saat `canUndo || canRedo`; posisi ikon `×` di kiri dan `[⋮][Save]` di kanan tetap stabil.
* **State `No transition` (`kf_1066`):** Lima baris parameter meredup ke `"None"`, switch Beatmatching nonaktif dengan subjudul `"Beatmatch unavailable"`, serta kotak overlap menyusut menjadi garis vertikal tipis.
* **Dialog `"Buang perubahan?"` (`kf_1104`):** Muncul pada ketukan `×` atau `BackHandler` saat mengedit transisi playlist dengan perubahan belum tersimpan (kartu putih `24 dp`, pill hijau `#1ED760` `"Lanjut edit"`, tombol teks `"Buang"`).
* **Kurva 3-Band Fade & Nudge Presisi (`sec_0350`, `kf_1134`):** Menambahkan kurva ketiga `highOutA`/`highInB` tipis translucent pada `THREE_BAND_FADE`, serta memperhalus langkah nudge Deck B ke `±250 ms`.
* **Sticky Header, Pill `Custom` Monokrom, & Filter Playlist (`LibraryScreen.kt`, `kf_1105`):** Header sticky semi-transparan dengan judul terpusat dan tombol Play/`MixedPlayFab` yang muncul saat di-scroll; ikon `Custom` memakai `GraphicEq` putih polos di atas pill `#2A2A2A` tanpa kotak sian; pill `"Cari"` membuka filter `"Cari di playlist"` langsung di bawah hero.

### 16.3 Hasil Verifikasi & Roadmap Lanjutan

* **Build & Unit Test:** `.\gradlew.bat testDebugUnitTest assembleDebug --no-daemon` -> **BUILD SUCCESSFUL** (`28/28` unit test lulus, `0` gagal, `0` error; `app-debug.apk` `24.204.210` byte / `23,08 MB`).
* **Roadmap Berikutnya (di luar cakupan v2.1):** Pemutaran live dual-ExoPlayer true crossfade, time-stretch pitch-preserving berbasis WSOLA/Sonic (menyamai temuan Spotify *Wake Me Up* `+7.2%` tetap `8B`), dan pipeline studio native `48 kHz`.
