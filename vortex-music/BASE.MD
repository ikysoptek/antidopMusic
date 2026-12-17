<!-- BLUEPRINT_VERSION: 3.5.1 | TARGET: Antidop (Antidop) -->

# 📐 ANTIDOP (`Antidop`) — Project Architecture Blueprint

> [!NOTE]
> Dokumen ini merupakan **Blueprint Teknis & Peta Arsitektur** bagi developer yang mengambil alih, mengustomisasi, atau mengembangkan lebih lanjut source code **Antidop (`Antidop`)**. Seluruh nama paket, kelas, rute, dan modul pada dokumen ini merujuk langsung pada basis kode aktif **`v3.5.1` (`versionCode = 351`)**.

| Spesifikasi | Detail Aktif | Referensi Kode |
| :--- | :--- | :--- |
| **Identitas & Paket** | **Antidop** (`Antidop`) · `com.antidop.music` *(debug: `.debug`)* | `app/build.gradle.kts` |
| **Versi Rilis** | `3.5.1` (`versionCode = 351`) | `app/build.gradle.kts` |
| **Android SDK & Native** | `minSdk = 24` · `compileSdk = 36` · `targetSdk = 36` · NDK `27.0.12077973` · CMake `3.22.1` | `app/build.gradle.kts` |
| **Bahasa & UI Toolkit** | Kotlin `2.3.10` · AGP `9.0.0` · KSP `2.3.6` · Compose `1.10.2` · Material3 `1.5.0-alpha09` · Material Kolor `4.1.1` | `gradle/libs.versions.toml` |
| **Audio & Media Core** | AndroidX Media3 `1.10.1` (ExoPlayer, Session, OkHttp, Cast) · Custom PCM DSP Chain | `gradle/libs.versions.toml`, `MusicService.kt` |
| **DI, Storage & Network** | Hilt `2.59.1` · Room `2.8.4` (`version = 34`, 17 entity) · DataStore `1.2.0` · OkHttp `5.3.2` · Ktor `3.4.0` · Coil 3 `3.3.0` | `MusicDatabase.kt`, `gradle/libs.versions.toml` |
| **ML, Extractor & Background** | ML Kit `17.0.6` · NewPipeExtractor `v0.26.0` · Jsoup `1.22.1` · WorkManager `2.10.0` | `gradle/libs.versions.toml` |

---

## 🗂️ Daftar Blueprint

1. [Blueprint 01 — Arsitektur Sistem & Ekosistem Multi-Modul](#blueprint-01--arsitektur-sistem--ekosistem-multi-modul)
2. [Blueprint 02 — Peta Direktori Source Code Terstruktur](#blueprint-02--peta-direktori-source-code-terstruktur)
3. [Blueprint 03 — Sistem Visual: 15 Ikon HD, Logo Dinamis & Watermark](#blueprint-03--sistem-visual-15-ikon-hd-logo-dinamis--watermark)
4. [Blueprint 04 — UI/UX System: 14 Tema Bergaya, Kontras WCAG & Mesin Partikel](#blueprint-04--uiux-system-14-tema-bergaya-kontras-wcag--mesin-partikel)
5. [Blueprint 05 — Pembedahan Engine Utama (Core Engines)](#blueprint-05--pembedahan-engine-utama-core-engines)
6. [Blueprint 06 — Kerangka Tampilan & Peta Rute Navigasi](#blueprint-06--kerangka-tampilan--peta-rute-navigasi)
7. [Blueprint 07 — Quickstart Developer, Build Matrix & Peta Kustomisasi](#blueprint-07--quickstart-developer-build-matrix--peta-kustomisasi)

---

## Blueprint 01 — Arsitektur Sistem & Ekosistem Multi-Modul

Aplikasi mengusung arsitektur **MVVM + Hilt Dependency Injection** dengan single-activity Jetpack Compose host (`MainActivity.kt`) yang menggabungkan dua pengalaman utama dalam satu shell: **Mode Musik** dan **Mode Baca (Komik/Manga/Manhwa)** yang dapat ditukar kapan saja sambil menjaga pemutaran audio tetap berjalan.

```mermaid
flowchart TB
    subgraph UI["Lapisan Presentasi & Shell (Jetpack Compose)"]
        MA["MainActivity (Root Host & NavHost)"]
        ModeSwitch["AppModeSwitcherDialog (Musik <-> Baca)"]
        MusicUI["Layar Musik (Home, Search, Library, Profile, Detail)"]
        StoryUI["Layar Mode Baca (StoryHome, Explore, Search, Library, Viewer)"]
        PlayerUI["BottomSheetPlayer (MiniPlayer, Player Cover & Lirik, DynamicIsland)"]
        ThemeLayer["AntidopTheme + ThemeBackdropLayer + ThemeEffectHost"]
    end

    subgraph ENGINE["Lapisan Engine & Layanan Inti"]
        AudioEng["MusicService + StudioAudioProcessorChain (EQ, Vocal, DRC, Reverb)"]
        RecogEng["MusicRecognitionService + ShazamSignatureGenerator (Kotlin + JNI vibra_fp)"]
        LyricsChord["LyricsHelper + ChordAnalysisEngine (STFT & Viterbi HMM)"]
        CreativeEng["PosterEngine.kt + LyricVideoRenderer (MP4) + CanvasArtPlayer"]
        StoryEng["StoryRepository (Server 1..8) + StoryOfflineManager"]
        GamifyEng["StreakManager (7 Tier) + DailyMissionManager (Level 1..10)"]
        ConnectEng["SpotifySync + LAN ListenTogether + Vosk Voice + WidgetManager"]
    end

    subgraph DATA["Lapisan Data & Modul Pendukung"]
        RoomDB["MusicDatabase (Room v34 - 17 Entity)"]
        Prefs["DataStore Preferences + SessionBackupManager (.zip)"]
        Mods["11 Modul Gradle (:innertube, :auravideo, :betterlyrics, :lrclib, :kugou, :paxsenix, :simpmusic, :musixmatch, :rush, :lastfm, :shazamkit)"]
    end

    MA --> ThemeLayer
    MA --> ModeSwitch
    ModeSwitch --> MusicUI
    ModeSwitch --> StoryUI
    MA --> PlayerUI

    MusicUI --> AudioEng
    MusicUI --> LyricsChord
    MusicUI --> GamifyEng
    MusicUI --> CreativeEng
    PlayerUI --> AudioEng
    PlayerUI --> LyricsChord
    PlayerUI --> RecogEng
    StoryUI --> StoryEng

    AudioEng --> RoomDB
    AudioEng --> Mods
    LyricsChord --> Mods
    RecogEng --> Mods
    GamifyEng --> Prefs
    ConnectEng --> Prefs
    ConnectEng --> RoomDB
```

### 1.1 Peta 12 Modul Gradle (`settings.gradle.kts`)

| Modul | Kategori | Tanggung Jawab Utama |
| :--- | :--- | :--- |
| **`:app`** | Host Aplikasi | UI Compose Mobile & Android TV, `MusicService` Media3, Room DB, Mode Baca, Poster, Lyric Video, Widget, Gamifikasi. |
| **`:innertube`** | Streaming Inti | Klien & parser internal API YouTube / YouTube Music + resolusi stream dan PoToken interface. |
| **`:auravideo`** | Media Video | Penyedia sumber/stream video musik pendamping pemutaran. |
| **`:betterlyrics`** | Lirik Sinkron | Penyedia lirik word-level / TTML dari BetterLyrics. |
| **`:simpmusic`** | Lirik Sinkron | Penyedia lirik default/prioritas utama dari SimpMusic. |
| **`:lrclib`** | Lirik Sinkron | Penyedia lirik tersinkronisasi dari database terbuka LRCLIB. |
| **`:kugou`** | Lirik | Pencarian dan pengambilan lirik dari KuGou. |
| **`:paxsenix`** | Lirik | Penyedia lirik Paxsenix (diinisialisasi sinkron di `App.onCreate()`). |
| **`:musixmatch`** | Lirik | Integrasi sumber lirik Musixmatch. |
| **`:rush`** | Lirik / Metadata | Modul tambahan sumber lirik (`RushLyricsProvider`). |
| **`:lastfm`** | Scrobbling | Scrobbling riwayat putar dan metadata dari API Last.fm. |
| **`:shazamkit`** | Identifikasi | Komponen pencocokan pengenalan musik ShazamKit. |

### 1.2 Matriks Product Flavor (`app/build.gradle.kts`)

Kombinasi varian dirakit dari 3 dimensi: `flavorDimensions += listOf("variant", "ui", "abi")`.

| Dimensi | Nilai Flavor | Konfigurasi & Sumber Kode Khusus |
| :--- | :--- | :--- |
| **`variant`** | `foss` *(default)* · `gms` · `standalone` | `foss` & `standalone` memakai `app/src/foss/` (`CAST_AVAILABLE = false`, bebas Google Play Services); `gms` memakai `app/src/gms/` (`CAST_AVAILABLE = true`, `CastOptionsProvider.kt`, `CastPickerSheet.kt`). |
| **`ui`** | `mobile` *(default)* · `tv` | `tv` mengaktifkan source Android TV Leanback di `app/src/tv/AndroidManifest.xml` & `app/src/tv/kotlin/` (`TvMainActivity.kt`, `TvApp.kt`, `TvPlayer.kt`), sementara `tv_banner.png` berbagi dari `app/src/main/res/mipmap-*/`. |
| **`abi`** | `universal` · `arm64` · `armeabi` · `x86` · `x86_64` | `universal` membundel `armeabi-v7a` + `arm64-v8a` dalam satu APK (keluaran standar `Antidop.apk`); flavor lain memecah APK per arsitektur native (`vibra_fp`). |

---

## Blueprint 02 — Peta Direktori Source Code Terstruktur

Basis kode utama berada di `app/src/main/kotlin/com/antidop/music/`, dibagi ke dalam domain fungsional yang terisolasi agar mudah ditelusuri:

```text
app/src/main/kotlin/com/antidop/music/
├── 🏛️ FONDASI, DI & UTILITAS
│   ├── App.kt                  # Application root, SecurityGuard, Paxsenix init, Coil ImageLoader (fallback ytimg + referer Mode Baca)
│   ├── MainActivity.kt         # Host Compose utama, TopBar, NavHost, BottomSheetPlayer, DynamicIslandOverlay, ThemeEffectHost
│   ├── di/                     # AppModule, NetworkModule, Qualifiers, WrappedModule, LyricsHelperEntryPoint, VoiceCommandEntryPoint
│   ├── constants/              # PreferenceKeys, Dimensions, HistorySource, LibraryFilter, StatPeriod, MediaSessionConstants
│   ├── db/                     # MusicDatabase (Room v34), DatabaseDao, SpeedDialDao, Converters, Entities (17 entity, 3 view)
│   ├── models/                 # Domain models (SongItem, MediaMetadata, PersistQueue, PersistPlayerState, SimilarRecommendation)
│   ├── extensions/             # Helper Flow, PlayerExt, QueueExt, MediaItemExt, ContextExt, FileExt, Zip, StringExt
│   └── utils/                  # IconUtils, SecurityGuard, Updater, SessionBackupManager, AppLocaleManager, ShareLinks, YTPlayerUtils
│
├── 🎨 UI, DESAIN & TEMA BERGAYA
│   ├── font/                   # CustomFontManager, FontRepository, FontDownloadWorker, FontFileValidator, FontNameTableParser
│   ├── ui/theme/               # Theme.kt, ColorContrastUtils.kt, AntidopDesignTokens.kt, PlayerColorExtractor.kt, Type.kt
│   ├── ui/theme/styled/        # ThemeCatalog.kt (14 tema), ThemeSpec.kt, ThemeEffectLayer.kt, ThemeParticlePool.kt, ThemeEffectWhitelist.kt, ThemeStateManager.kt
│   ├── ui/utils/               # GlassUtils.kt (Liquid Glass / Editorial / Crystal backdrop), AppBar, NavControllerUtils, ShowMediaInfo
│   ├── ui/component/           # AntidopLogo, AppNavigation, DynamicIslandOverlay, Lyrics*, HeroCarousel, StreakComponents.kt, ProfileShareCanvas
│   ├── ui/player/              # Player, MiniPlayer (standar & mode bola), Thumbnail, Queue, AudioStyleDialog, SubtitleSelector
│   ├── ui/menu/                # BottomSheet menu aksi lagu, album, playlist, artis, CSV import, antrean
│   └── ui/screens/             # NavigationBuilder, Screens, Home, Search, Library, Profile, Playlist/*, Artist/*, Album, Stats, Wrapped, Settings/*, Story/*
│
├── 🎵 AUDIO, LIRIK, CHORD & PENGENALAN LAGU
│   ├── playback/               # MusicService, PlayerConnection, MediaLibrarySessionCallback, ExoDownloadService, SleepTimer, queues/, potoken/, audio/
│   ├── eq/                     # EqualizerService, BiquadFilter, CustomEqualizerAudioProcessor, VocalSuppressionAudioProcessor, ParametricEQParser
│   ├── lyrics/                 # LyricsHelper (7 provider), LyricsTranslationHelper, LyricsUtils, parser format LRC/TTML
│   ├── chords/                 # ChordAnalysisEngine (STFT + Viterbi HMM), ChordLyricsAligner, GuitarVoicings, PianoVoicings, LearnChordsDialog
│   ├── subtitles/              # Model data SubtitleInfo (metadata & cache subtitle)
│   └── recognition/            # MusicRecognitionService, HummingRecognitionService, ShazamSignatureGenerator, VibraSignature (+ JNI app/src/main/cpp/vibrafp/)
│
├── 🎬 MESIN KREATIF & MODE BACA
│   ├── poster/                 # PosterScreen, PosterEngine.kt (HybridBackgroundRemover, PosterHdUpscaler), PosterCanvas, PosterNativeRenderer, PosterLiveVideoExporter
│   ├── lyricvideo/             # LyricVideoRenderer, CyberOrbitStyleRenderer, LyricsCodeStyleRenderer, Mp4ContainerWriter, LyricVideoEncoder
│   ├── canvas/                 # CanvasArtPlayer, CanvasArtRepository (video loop latar di Player)
│   └── webtoon/                # StoryRepository, WebtoonModels (StoryServer 1..8), StoryOfflineManager, StoryReaderSettingsStore, WebtoonUserStore, 7 Parser
│
└── 🚀 GAMIFIKASI, KONEKTIVITAS & EKOSISTEM
    ├── streak/                 # StreakManager (7 tier), MusicJourneyManager (Level 1..10), DailyMissionManager, LevelGifManager
    ├── spotify/                # SpotifyAuthManager, SpotifyApiClient, SpotifySyncManager, ProviderRegistry
    ├── listentogether/         # LanListenTogetherServer (embedded WebSocket), LanRoomDiscovery (mDNS), ListenTogetherManager
    ├── voice/                  # LocalVoiceCommandController, VoiceCommandManager, VoiceFeedbackManager, wakeword/ (VoskWakeWordDetector & WakeWordService)
    ├── hardware/               # HardwareIntegrationManager -> bluetooth/ (BluetoothLeAudioManager), car/ (CarIntegrationManager)
    ├── discord/                # DiscordGateway, DiscordActivityBuilder, DiscordPresence, DiscordRpcManager, DiscordOAuthActivity
    ├── notifications/          # NewReleaseNotificationChecker, NewReleaseNotificationScheduler (WorkManager), Receiver
    ├── sponsorblock/           # SponsorBlockManager, SponsorBlockApi, SponsorBlockSeekBar
    ├── alarm/                  # AlarmReceiver, AlarmScheduler, AlarmSource
    ├── api/                    # OpenRouterService (layanan AI & terjemahan lirik)
    ├── widget/                 # AntidopWidgetManager + 5 Receiver Widget Home Screen
    └── viewmodels/             # Hilt ViewModels termasuk BackupRestoreViewModel, HomeViewModel, Posters, Settings, Story
```

<details>
<summary><b>📂 Lihat Lokasi Source Khusus Varian Flavor (FOSS / GMS / Android TV)</b></summary>

- **FOSS & Standalone (`app/src/foss/`)**:
  - `AndroidManifest.xml`, `playback/CastConnectionHandler.kt`, `ui/component/CastButton.kt`
- **Google Mobile Services (`app/src/gms/`)**:
  - `cast/CastOptionsProvider.kt`, `playback/CastConnectionHandler.kt`, `ui/component/CastButton.kt`, `ui/component/CastPickerSheet.kt`
- **Android TV (`app/src/tv/`)**:
  - `AndroidManifest.xml`, `TvMainActivity.kt`, `di/TvModule.kt`, `tv/TvBootReceiver.kt`, `tv/TvRecommendationService.kt`, `tv/TvRecommendationHelper.kt`, `ui/tv/*` (`TvApp.kt`, `TvComponents.kt`, `TvDataAccess.kt`, `TvDetailScreens.kt`, `TvNavigation.kt`, `TvPlayer.kt`, `TvSettingsScreens.kt`), `viewmodels/TvSearchViewModel.kt`

</details>

---

## Blueprint 03 — Sistem Visual: 15 Ikon HD, Logo Dinamis & Watermark

Antidop memisahkan **ikon launcher sistem** dengan **logo in-app & watermark ekspor**, namun tetap menyinkronkannya secara konsisten melalui runtime state.

| Komponen | Lokasi & Simbol Kunci | Mekanisme Kerja |
| :--- | :--- | :--- |
| **15 Gaya Ikon HD + 2 Bawaan** | `LauncherIconAlias` di `utils/IconUtils.kt` | Terdiri dari `DEFAULT` (`MainActivityAlias`), `STATIC` (`MainActivityStatic`), serta 15 ikon gaya HD (`STYLE_01` s.d. `STYLE_15`: Monokrom, Glassmorphism, Cyberpunk, 3D Clay, Neon & Glow, Vintage/Retro, Chrome/Metalik, Kartun 2D, Neumorphism, Emas Mewah, Biru Korporat, Material Design, Perak Eksekutif, Slate & Emas, Navy & Krem). |
| **Layer Resource Ikon** | `res/mipmap-anydpi-v26/`, `mipmap-xxxhdpi/`, `drawable-nodpi/` | Adaptive XML (`ic_launcher_style_01..15*.xml`) dipetakan ke `<activity-alias>` di `AndroidManifest.xml`; pratinjau dalam UI membaca `ic_antidop_style_01..15.webp` di `drawable-nodpi/`; ikon raster resolusi tinggi berada di `mipmap-xxxhdpi/`. |
| **Anti Force-Close Launcher Switch** | `pendingLauncherAlias`, `flushPendingLauncherIcon()`, `suppressNextBackgroundFlush` | Agar MIUI/HyperOS/OEM tidak mematikan aplikasi saat mengganti ikon di menu Pengaturan, pilihan ikon ditampung dulu di `pendingLauncherAlias`. Eksekusi `applyLauncherIconAlias()` (`setComponentEnabledSetting()` dengan mengaktifkan alias baru lebih dulu sebelum menonaktifkan yang lama) baru dijalankan saat `MainActivity.onStop()` — kecuali saat Photo Picker terbuka (`suppressNextBackgroundFlush`). |
| **Ikon Kustom & Pinned Shortcut** | `saveCustomAppIconFromUri()`, `pinCustomImageToHomeScreen()` | Pengguna dapat memilih foto galeri (`custom_app_icon.png` 512×512) untuk logo/watermark maupun menyematkan pintasan (*pinned shortcut*) di layar utama launcher. |
| **Logo In-App & Kontras** | `AntidopLogo`, `AntidopLogoBadge` (`ui/component/AntidopLogo.kt`) | Mendukung 3 `LogoColorMode`: `FOLLOW_THEME`, `CUSTOM`, `CUSTOM_IMAGE`. Warna logo dipastikan terbaca terhadap permukaan melalui `resolveReadableLogoColor()` dengan kontras minimal WCAG `3.0:1`. |
| **Sinkronisasi Watermark** | `AntidopThemeRuntimeState` (`ui/theme/Theme.kt`) | Mengirimkan pilihan ikon/warna aktif secara live ke renderer off-screen (`PosterNativeRenderer`, `LyricVideoShareUtils`) sehingga watermark pada Poster Mode 2 dan Lyric Video selalu mengikuti ikon pilihan pengguna. |
| **Aset Vektor UI** | `app/src/main/res/drawable/` | Tersedia **293** berkas drawable/vector XML yang digunakan di seluruh tombol, player, pengaturan, dan komponen navigasi. |

---

## Blueprint 04 — UI/UX System: 14 Tema Bergaya, Kontras WCAG & Mesin Partikel

Sistem tampilan Antidop dibangun berlapis (*Z-order compositing*) agar latar tema, partikel animasi prosedural, antarmuka kaca (`Liquid Glass`), sheet pemutar, dan `DynamicIslandOverlay` tetap terpisah rapi dan hemat baterai.

```mermaid
flowchart LR
    L0["Layer 0: GlassmorphicAmbientBackdrop / ThemeBackdropLayer (Gradien & Scrim)"] --> L1["Layer 1: ThemeEffectHost (Canvas SoA Partikel - ONLY on Allowed Routes)"]
    L1 --> L2["Layer 2: Scaffold (TopBar Minimalis, NavHost, NavigationBar / Rail)"]
    L2 --> L3["Layer 3: BottomSheetPlayer (MiniPlayer -> Player Cover & Lirik)"]
    L3 --> L4["Layer 4: DynamicIslandOverlay (Floating Pill Saat Aktif / Memutar)"]
```

### 4.1 Otomasi Palet Warna & Guard Kontras WCAG (`ui/theme/`)

- **`ColorContrastUtils.kt`**: Mengimplementasikan luminansi relatif WCAG 2.1 (`wcagRelativeLuminance()`), rasio kontras (`contrastRatio()`), pencampuran alfa (`compositeOverBackground()`), serta helper `onColorFor()` & `enforceWcagContrast()` dengan ambang ketat **`>= 4.5:1`** untuk teks normal dan **`>= 3.0:1`** untuk ikon maupun teks besar.
- **`Theme.kt` (`AntidopTheme`)**: Membangun `ColorScheme` Material 3 dan `ExtendedThemeColors` (`LocalExtendedThemeColors`: `glassTint`, `glassBorder`, `glassAccent`, `success`, `warning`, `lyricsActiveHighlight`, `streakAccent`, `levelProgress`, `logoColor`) dari `ThemeCatalog` aktif, warna pilihan pengguna, Dynamic Color Android 12+ (`UseMaterialYouKey` pada fallback `klasik`), atau ekstraksi warna sampul lagu (`PlayerColorExtractor.kt`) dengan `PaletteStyle` dari Material Kolor (`VIBRANT`, `TONAL`, `MONOCHROME`).
- **Migrasi Aman (`ThemeStateManager.kt`)**:
  - **Pengguna baru**: Otomatis memakai **Star Rail** (`star_rail`) dengan efek partikel **NONAKTIF**.
  - **Pengguna lama**: Preferensi tema lama tetap dipertahankan di **Klasik** (`klasik`) dan hanya memunculkan satu kali notifikasi ringan (`"Tema baru tersedia di menu Tampilan!"`). ID tema tak dikenal otomatis kembali ke `star_rail`.

### 4.2 Katalog 14 Tema Bergaya (`ui/theme/styled/ThemeCatalog.kt`)

Semua tema didefinisikan secara deklaratif berbasis data (`ThemeSpec`, `ThemePaletteSpec`, `ThemeEffectParams` di `ThemeSpec.kt`):

| ID (`ThemeCatalog`) | Nama Tema | Mode Tampil (`ThemeAppearanceMode`) | Efek Partikel (`ThemeEffectType`) | Karakter Visual |
| :--- | :--- | :--- | :--- | :--- |
| `star_rail` *(Bawaan)* | **Star Rail** | `FIXED_DARK` | `STAR_RAIL_METEOR` | Hitam monokrom murni + hujan meteor gradien & bintang berkedip. |
| `sakura` | **Sakura** | `FOLLOW_SYSTEM` | `SAKURA_PETALS` | Pink lembut terang/gelap + kelopak sakura 3 lapis kedalaman. |
| `snow` | **Snow** | `FOLLOW_SYSTEM` | `SNOWFALL` | Putih es kebiruan / biru malam + serpihan salju 3 kedalaman. |
| `aurora` | **Aurora** | `FIXED_DARK` | `AURORA_RIBBONS` | Gradien gelap teal-ungu + pita aurora hijau/cyan/ungu & bintang. |
| `momiji` | **Momiji** | `FOLLOW_SYSTEM` | `MOMIJI_LEAVES` | Oranye-merah hangat krem/cokelat gelap + daun maple berputar. |
| `rainy_night` | **Rainy Night** | `FIXED_DARK` | `RAINY_NIGHT` | Biru gelap kelabu + garis hujan miring 2 kedalaman & riak bawah. |
| `fireflies` | **Fireflies** | `FIXED_DARK` | `FIREFLIES` | Hijau hutan gelap + kunang-kunang bercahaya jalur sinus. |
| `cyber_neon` | **Cyber Neon** | `FIXED_DARK` | `CYBER_NEON` | Hitam ungu magenta/cyan + grid perspektif, percikan neon, scanline. |
| `deep_sea` | **Deep Sea** | `FIXED_DARK` | `DEEP_SEA` | Gradien biru laut + gelembung naik & berkas cahaya (*caustics*). |
| `golden_hour` | **Golden Hour** | `FIXED_DARK` | `GOLDEN_HOUR` | Gradien senja oranye -> magenta -> ungu + debu emas & bokeh. |
| `nebula` | **Nebula** | `FIXED_DARK` | `NEBULA_DRIFT` | Ungu galaksi + awan nebula parallax multi-lapis & bintang. |
| `candy_pop` | **Candy Pop** | `FIXED_LIGHT` | `CANDY_POP` | Pastel terang ceria + confetti berputar dan berkilau. |
| `klasik` | **Klasik** | `FOLLOW_SYSTEM` | `NONE` | Mempertahankan tampilan lama / warna seed & Material You lama. |
| `matcha_spring` | **Matcha Spring** | `FOLLOW_SYSTEM` | `MATCHA_LEAVES` | Hijau matcha lembut + daun melayang ringan. |

### 4.3 Arsitektur Mesin Partikel & Whitelist Rute (`ThemeEffectLayer.kt`, `ThemeEffectWhitelist.kt`)

> [!IMPORTANT]
> **Aturan Emas Mesin Efek**: Secara bawaan `StyledThemeEffectEnabledKey = false`. Ketika mati (atau di layar luar daftar putih), `ThemeEffectHost` langsung *short-circuit* sehingga **0 komposabel `Canvas` ter-compose** dan **0 alokasi memori / callback frame** berjalan.

- **Zero-Allocation Struct-of-Arrays (`ThemeParticlePool.kt`)**: Seluruh state partikel dialokasikan sekali dalam array primitif tetap (`FloatArray`/`IntArray`) menggunakan *object pooling* dan `DeterministicRng` (tanpa alokasi objek per frame).
- **Power Guard Multi-Kondisi (`rememberEffectPowerGuardState`)**: Menghentikan animasi secara otomatis saat aplikasi berada di latar belakang, layar non-interaktif, Android Battery Saver aktif, baterai di bawah ambang (`StyledThemeEffectLowBatteryThresholdKey`, default 20%), mode *"Hanya saat musik diputar"* sedang jeda, maupun saat *Reduce Motion* sistem aktif.
- **Kontrol Daftar Putih Terpusat (`ThemeEffectWhitelist.kt`)**:
  - **`ALLOWED_ROUTES`**: Tab utama Mode Musik (`home`, `search_input`, `search/{query}`, `library`, `profile`), tab utama Mode Baca (`story_home`, `story_schedule`, `story_schedule?tab={tab}`, `story_search`, `story_library`), semua detail playlist (`online_playlist`, `online_podcast`, `local_playlist`, `auto_playlist`, `cache_playlist`, `top_playlist`), dan halaman artis (`artist/{artistId}*`).
  - **`EXCLUDED_ROUTES`**: Seluruh layar di luar daftar putih — Player penuh (Cover/Lirik), MiniPlayer, `album/{albumId}`, seluruh `settings/*`, `poster`, `wrapped`, `listen_together`, `recognition*`, `equalizer`, `story_detail`, `story_viewer`, dialog, dan bottom sheet.
  - **`DENSE_CONTENT_ROUTES`**: Menurunkan opasitas/kepadatan partikel (`densityScale = 0.68f`) di daftar lagu atau pencarian panjang agar keterbacaan teks tetap prima.

### 4.4 Gaya Visual UI/UX & Tipografi (`AntidopDesignTokens.kt`, `GlassUtils.kt`, `font/`)

- **2 Mode Gaya Visual (`AppVisualStyle`)**:
  - `LIQUID_GLASS`: Permukaan kaca bening, kapsul pil (`liquidGlassPill`), border specular halus (`crystalLiquidGlassSurface`, `reactBitsGlassSurface`).
  - `EDITORIAL`: Gaya majalah kontras tegas dengan garis permukaan bersih dan pembatas tajam.
- **Design Tokens (`AntidopDesignTokens.kt`)**: Skala spasi standar (`SpaceXS` 4dp, `SpaceS` 8dp, `SpaceM` 12dp, `SpaceL` 16dp, `SpaceXL` 24dp, `SpaceXXL` 32dp), skala radius (`RadiusS` 10dp – `RadiusDialog` 24dp), area sentuh minimum `MinTouchTarget = 48.dp`, dan durasi transisi seragam (`150ms` / `220ms` / `300ms`).
- **Font Store & Kustom Tipografi (`font/`)**: `CustomFontManager.kt` + `FontDownloadWorker.kt` mengunduh dan memvalidasi berkas `.ttf`/`.otf` (`FontFileValidator`, `FontNameTableParser`) dari Google Fonts, DaFont, atau Fontshare, lalu menerapkannya terpisah pada UI, judul display, lirik, dan ekspor video/poster.

---

## Blueprint 05 — Pembedahan Engine Utama (Core Engines)

### 5.1 Engine Pemutar Media3 & Rantai DSP Audio (`playback/`, `eq/audio/`)

```mermaid
flowchart LR
    Src["Media3 ExoPlayer (YouTube / PoToken / Lokal)"] --> EQ["CustomEqualizerAudioProcessor (Biquad EQ)"]
    EQ --> VS["VocalSuppressionAudioProcessor (Karaoke)"]
    VS --> DRC["DynamicRangeCompressionAudioProcessor (Late Night)"]
    DRC --> SD["SilenceDetectorAudioProcessor (Deteksi Hening)"]
    SD --> SS["SilenceSkippingAudioProcessor (Lewati Hening)"]
    SS --> Sonic["SonicAudioProcessor (Pitch & Speed Non-Varispeed)"]
    Sonic --> Rev["ReverbAudioProcessor (Gema & Varispeed 8 Gaya)"]
    Rev --> Out["AudioTrack Output / Cast"]
```

- **`MusicService.kt` (`MediaLibraryService`)**: Menangani streaming & cache download (`ExoDownloadService`), YouTube PoToken via WebView (`playback/potoken/`), AutoMix, Crossfade (`SMOOTH`, `EQUAL_POWER`, `LINEAR`), Sleep Timer dengan *fade out*, penyimpanan posisi audiobook (`AudiobookUtils.kt`), serta Cast (`CastConnectionHandler` per flavor).
- **`StudioAudioProcessorChain` (di `playback/audio/ReverbAudioProcessor.kt`)**: Merangkai seluruh `AudioProcessor` custom di atas. Mode varispeed murni (`speed == pitch`, seperti *Slowed + reverb*, *Super slowed*, *Sped up*, *Nightcore*, *Lo-fi*) diproses langsung lewat `ReverbAudioProcessor` agar pitch tetap natural, sedangkan preset `AudioStyleMode` lengkapnya ada 8 (`NORMAL`, `SPEED_UP`, `SLOWED_REVERB`, `SUPER_SLOWED`, `NIGHTCORE`, `LOFI`, `EIGHT_D`, `CONCERT`).
- **Efisiensi Baterai & Idle**: Update widget dilindungi `AntidopWidgetManager.hasActiveWidgets()`, sementara loop SponsorBlock, Discord RPC, dan penulisan antrean berkala otomatis pause saat pemutaran jeda.

### 5.2 Engine Pengenalan Musik & Audio Fingerprinting (`recognition/` + `cpp/vibrafp/`)
- `AudioResampler` men-downsample audio ke PCM mono 16 kHz, lalu `VibraSignature` menghasilkan sidik jari kompatibel Shazam (dengan probe opsional library CMake `vibra_fp` / `vibra_fp.cpp` dan fallback aktif pure Kotlin **`ShazamSignatureGenerator`** berbasis FFT 2048 & 4 pita frekuensi).
- Mendukung identifikasi lagu sekitar (`MusicRecognitionService`) maupun identifikasi senandung (`HummingRecognitionService`) beserta riwayat yang tersimpan di Room (`RecognitionHistory`).

### 5.3 Engine Lirik Multi-Provider & Pelajari Chords (`lyrics/`, `chords/`)
- **Lirik (`LyricsHelper.kt`)**: Mengorkestrasi fallback lintas 7 penyedia sesuai urutan preferensi (`SimpMusicLyricsProvider`, `BetterLyricsProvider`, `LrcLibLyricsProvider`, `RushLyricsProvider`, `PaxsenixLyricsProvider`, `MusixmatchLyricsProvider`, `KuGouLyricsProvider`).
- **Rendering & AI**: Mendukung sinkronisasi kata-per-kata (LRC/TTML di `EnhancedLyricsView` & `AppleMusicLyricsView`), romanisasi multi-aksara (Jepang, Korea, Mandarin, Kiril), serta terjemahan AI (`LyricsTranslationHelper` & `OpenRouterService`).
- **Analisis Chord Gitar & Piano (`chords/`)**:
  - `ChordAnalysisEngine` mengekstrak PCM -> dual STFT (`1024/256` spectral flux untuk onset/BPM, `2048/512` untuk tuning A440, chromagram, & bass chroma) -> estimasi kunci Krumhansl -> dekode Viterbi HMM (12 root × 9 kualitas + No-Chord).
  - `ChordLyricsAligner` menyelaraskan akor ke baris lirik dan menampilkannya pada `LearnChordsDialog` (menu titik 3 di tampilan lirik) lengkap dengan diagram `GuitarVoicings` & tuts `PianoVoicings`.

### 5.4 Engine Kreatif: Poster Mode 2, Lyric Video & Canvas Art (`poster/`, `lyricvideo/`, `canvas/`)
- **Poster Mode 2 (`poster/`)**: Alur editor poster & FotoLive (`PosterScreen`, `PosterCanvas`, `PosterNativeRenderer`) dengan pemotongan latar otomatis tanpa API key wajib (`HybridBackgroundRemover`: Cloud AI `GradioBgClient` -> `ILoveImgClient` -> fallback offline ML Kit Selfie Segmentation + Guided Filter; opsional `RemoveBgClient` jika API key diisi), upscaler HD sebelum cutout (`PosterHdUpscaler`), foto opsional (default latar hitam murni atau foto asli), watermark logo aktif user, dan ekspor MP4 ber-audio (`PosterLiveVideoExporter`).
- **Lyric Video Generator (`lyricvideo/`)**: Render video lirik prosedural termasuk gaya **Cyber Orbit HUD** (`CyberOrbitStyleRenderer`) dan **Lyrics Code Style** (`LyricsCodeStyleRenderer`, bergaya kode IDE + kursor merah), ditulis langsung ke MP4 (`LyricVideoEncoder`, `Mp4ContainerWriter`).
- **Canvas Art (`canvas/`)**: `CanvasArtRepository` & `CanvasArtPlayer` memutar klip video loop di balik latar Player saat tersedia.

### 5.5 Engine Mode Baca Komik Multi-Server (`webtoon/`)
- **Beralih Mode Seamless**: Tombol hamburger (`HamburgerModeButton` -> `AppModeSwitcherDialog` di `StoryComponents.kt`) menyediakan 2 tombol mode utama (**Mode Musik** / **Mode Baca**) dengan kontrol mini playback tetap berjalan di belakang.
- **8 Server Aktif (`StoryServer` di `WebtoonModels.kt` & `StoryRepository.kt`)**:

| ID Server | Label UI | Parser / Repository | Origin Referer |
| :--- | :--- | :--- | :--- |
| `SERVER_1` | `Server 1` | `WebtoonRepository` / `WebtoonParser` | `https://m.webtoons.com/` |
| `SERVER_2` | `Server 2` | `KomikuParser` | `https://komiku.org/` |
| `SERVER_3` | `Server 3` | `AnimePostParser` | `https://bacakomik.my/` |
| `SERVER_4` | `Server 4` | `KomiknesiaParser` | `https://komiknesia.web.id/` |
| `SERVER_5` | `Server 5` | `AnimePostParser` | `https://komikindo.ch/` |
| `SERVER_6` | `Server 6` | `SoftkomikParser` | `https://softkomik.app/` |
| `SERVER_7` | `Server 7` | `KiryuuParser` | `https://kiryuu.net/` |
| `SERVER_8` | `Server 8` | `ShinigamiParser` | `https://s1.shinigami.mx/` |

- **Fitur Rak Baca & Reader**: `WebtoonUserStore` (Favorit, Riwayat, Playlist Mode Baca kustom), `StoryOfflineManager` (unduh episode untuk dibaca offline), dan `StoryReaderSettingsStore` (auto-reload saat ganti server di Pengaturan Mode Baca, mode vertikal/RTL/LTR, latar reader, auto-scroll, peredup layar).

### 5.6 Sistem Gamifikasi Streak, Level & Misi Harian (`streak/`)
- **Streak Flame 7-Tier (`StreakManager.kt` & `ui/component/StreakComponents.kt`)**: Mengelola streak harian (`UNLIT` 0 hari, `YELLOW_SPARK` 1–10, `ORANGE_BLAZE` 11–30, `DEEP_ORANGE_THICK` 31–70, `MYSTIC_PURPLE` 71–100, `PLASMA_BLUE` 101–200, `COSMIC_ETERNAL` 201+ hari) dengan ikon api vektor 3-lidah *glossy* (`StreakFlameIcon`) di `HomeStreakCard`, modal `StreakDetailModalDialog`, halaman Profil, dan `ProfileShareCanvas`.
- **Level Pendengar & Misi Harian (`MusicJourneyManager` & `DailyMissionManager`)**: Sistem EXP Level 1–10 dengan rangkaian misi harian berbeda untuk setiap level (`DailyMissionCatalog`), notifikasi snackbar bonus EXP real-time di `MainActivity.kt`, dan serialisasi penuh ke dalam arsip backup `.zip` (`BackupRestoreViewModel` -> `BackupAndRestore`).

### 5.7 Ekosistem Konektivitas, Storage & Keamanan
- **Spotify (`spotify/`)**: Login OAuth (`SpotifyAuthManager`), `SpotifyApiClient`, dan sinkronisasi playlist/track ke YouTube Music (`ProviderRegistry`, `SpotifySyncManager`).
- **Listen Together LAN (`listentogether/`)**: Server room WebSocket embedded (`LanListenTogetherServer`) + discovery mDNS (`LanRoomDiscovery`) agar pengguna dapat mendengarkan musik sinkron di jaringan Wi-Fi/hotspot lokal tanpa server eksternal.
- **Voice Command (`voice/`)**: Perintah suara lokal & *wake word* (`VoskWakeWordDetector`, `WakeWordService`) dilengkapi `VoiceFeedbackManager` (inisialisasi TTS secara *lazy* saat dipakai).
- **Hardware (`hardware/`)**: Integrasi Bluetooth LE Audio (`BluetoothLeAudioManager`) & konektivitas mobil (`CarIntegrationManager`).
- **Room Database v34 (`db/MusicDatabase.kt`)**: Menyimpan 17 entity lokal termasuk `SongEntity`, `ArtistEntity`, `AlbumEntity`, `PlaylistEntity`, `FormatEntity`, `LyricsEntity`, `PlayCountEntity`, `RecognitionHistory`, `SpeedDialItem`, dll., lengkap dengan auto-migrasi skema.
- **5 Widget Home Screen (`widget/`)**: `MusicWidgetReceiver`, `CompactSquareWidgetReceiver`, `CompactWideWidgetReceiver`, `LiquidGlassWidgetReceiver`, dan `LiquidGlassWideWidgetReceiver` yang dikelola oleh `AntidopWidgetManager`.
- **Keamanan & Pembaruan (`utils/`)**: `SecurityGuard.kt` (validasi integritas runtime), `Updater.kt` (cek pembaruan APK jarak jauh), dan `SessionBackupManager.kt` (backup/restore sesi terpadu).

---

## Blueprint 06 — Kerangka Tampilan & Peta Rute Navigasi

### 6.1 Kerangka Antarmuka Utama (`MainActivity.kt` + `AppNavigation.kt`)
- **TopBar Kontekstual**: Bagian kiri memuat `HamburgerModeButton` (pengalih Mode Musik ↔ Mode Baca), `AntidopLogoBadge` (pintasan langsung ke Galeri Tema), dan judul halaman. Bagian kanan bersifat adaptif (*muncul saat dibutuhkan*): tombol `History` & `Stats`, pil `Dynamic Island` (hanya muncul saat fitur aktif atau lagu sedang diputar), serta tombol `Profil` dengan badge update (saat ada update tersedia, saat menggunakan navigation rail, atau saat bottom bar disembunyikan).
- **Navigasi Adaptif**: `AppNavigationBar` di ponsel potret (mendukung mode Liquid Glass 3D interaktif drag/swipe maupun Editorial) dan `AppNavigationRail` di layar lebar/landscape.
- **Pemutar Persistent**: `BottomSheetPlayer` membungkus `MiniPlayer` (tampilan standar atau mode piringan/bola) dan layar penuh `Player` (tab Cover, Lirik, antrean `Queue`), ditambah `DynamicIslandOverlay` di bagian atas sistem jika diaktifkan.

### 6.2 Peta Rute Navigasi (`Screens.kt` & `NavigationBuilder.kt`)

| Kelompok Rute | Daftar Rute (`NavigationBuilder.kt`) | Layar / Komposabel |
| :--- | :--- | :--- |
| **Tab Utama Mode Musik** | `home`, `search_input`, `search/{query}`, `library`, `profile` | `HomeScreen`, `SearchScreen`, `OnlineSearchResult`, `LibraryScreen`, `ProfileScreen` |
| **Tab Utama Mode Baca** | `story_home`, `story_schedule`, `story_schedule?tab={tab}`, `story_search`, `story_library` | `StoryHomeScreen`, `StoryExploreScreen`, `StorySearchScreen`, `StoryLibraryScreen` |
| **Detail Komik Mode Baca** | `story_detail/{titleNo}?type=...&server=...&url=...`, `story_viewer/{titleNo}/{episodeNo}?...` | `StoryDetailScreen`, `StoryViewerScreen` |
| **Detail Musik & Eksplorasi** | `album/{albumId}`, `artist/{artistId}` (+ `/songs`, `/albums`, `/items?...`), `online_playlist/{playlistId}`, `online_podcast/{playlistId}`, `local_playlist/{playlistId}`, `auto_playlist/{playlist}`, `cache_playlist/{playlist}`, `top_playlist/{top}`, `browse/{browseId}`, `youtube_browse/{browseId}`, `explore`, `charts_screen`, `new_releases`, `new_release`, `mood_and_genres`, `podcasts`, `mixes`, `top_charts`, `history`, `stats`, `wrapped`, `account`, `login` | Layar detail, eksplorasi, statistik, dan Antidop Wrapped |
| **Alat & Dialog** | `poster`, `recognition`, `recognition_history`, `listen_together`, `equalizer` *(dialog)* | `PosterScreen`, `RecognitionScreen`, `RecognitionHistoryScreen`, `ListenTogetherScreen`, `EqScreen` |
| **Hierarki Pengaturan** | `settings`, `settings/appearance`, `settings/appearance/theme`, `settings/appearance/fonts/{store,downloaded,licenses}`, `settings/content`, `settings/content/romanization`, `settings/ai`, `settings/player`, `settings/alarm`, `settings/storage`, `settings/privacy`, `settings/backup_restore`, `settings/integrations/{discord,lastfm,listen_together}`, `settings/updater`, `settings/about` | Seluruh modul preferensi & konfigurasi sistem (`SettingsScreen`, `ThemeScreen`, `FontStoreScreen`, `BackupAndRestore`, `UpdaterScreen`, dll.) |

---

## Blueprint 07 — Quickstart Developer, Build Matrix & Peta Kustomisasi

### 7.1 Persiapan Environment Lokal
1. Salin `local.properties.example` menjadi `local.properties`, lalu lengkapi:
   - Lokasi Android SDK (`sdk.dir`), **NDK `27.0.12077973`**, dan **CMake `3.22.1`** (wajib untuk mengompilasi `app/src/main/cpp/vibrafp`).
   - Kredensial signing rilis (`release.storeFile`, `release.storePassword`, `release.keyAlias`, `release.keyPassword`).
   - API keys opsional (`LASTFM_API_KEY`, `LASTFM_SECRET`, `BETTERLYRICS_API_KEY`, `REMOVE_BG_API_KEY`, `GOOGLE_FONTS_API_KEY`).
2. Perhatikan `.github/workflows/build.yml` (baris 91 melakukan normalisasi `tinypinyin` ke `2.0.1` saat CI berjalan; di `gradle/libs.versions.toml` saat ini nilainya sudah `2.0.1`).

### 7.2 Matriks Perintah Build Gradle

```bash
# 1. APK Universal FOSS (tanpa Google Cast) — target utama rilis Antidop.apk
./gradlew assembleFossMobileUniversalRelease

# 2. APK Mobile dengan dukungan Google Cast (GMS)
./gradlew assembleGmsMobileUniversalRelease

# 3. APK Standalone khusus ARM64 (ukuran APK lebih kecil)
./gradlew assembleStandaloneMobileArm64Release

# 4. APK Android TV (Leanback UI)
./gradlew assembleFossTvUniversalRelease
```

> [!TIP]
> Otomasi rilis multi-varian dikelola di `.github/workflows/build.yml` (berjalan setiap push ke `main`/`master`) dan `.github/workflows/release.yml` (berjalan pada push Git tag). Gunakan `[skip ci]` pada commit dokumentasi jika tidak ingin memicu build seluruh matriks APK.

### 7.3 Cheat Sheet Kustomisasi ("Mau Ubah Apa -> Buka File Mana?")

| Target Pengembangan / Rebranding | File Kunci yang Dimodifikasi |
| :--- | :--- |
| **Ganti Package ID, Versi & Target SDK** | `app/build.gradle.kts`, `AndroidManifest.xml`, `app/src/main/res/values*/strings.xml` |
| **Tambah / Edit Ikon Launcher (15 Gaya HD)** | `utils/IconUtils.kt`, `res/drawable-nodpi/ic_antidop_style_*.webp`, `res/mipmap-anydpi-v26/`, `AndroidManifest.xml` |
| **Atur Logo In-App & Watermark Poster/Video** | `ui/component/AntidopLogo.kt`, `ui/theme/Theme.kt` (`AntidopThemeRuntimeState`) |
| **Tambah / Ubah Tema Bergaya & Efek Partikel** | `ui/theme/styled/ThemeCatalog.kt`, `ThemeSpec.kt`, `ThemeEffectLayer.kt`, `ThemeParticlePool.kt` |
| **Atur Layar Mana Efek Partikel Muncul** | `ui/theme/styled/ThemeEffectWhitelist.kt` (`ALLOWED_ROUTES` / `EXCLUDED_ROUTES` / `DENSE_CONTENT_ROUTES`) |
| **Ubah TopBar, Navbar/Rail, Transisi & Mode Switcher** | `MainActivity.kt`, `ui/component/AppNavigation.kt`, `ui/screens/NavigationBuilder.kt`, `ui/screens/Screens.kt` |
| **Modifikasi Player, MiniPlayer & Tampilan Lirik** | `ui/player/Player.kt`, `ui/player/MiniPlayer.kt`, `ui/component/Lyrics.kt`, `EnhancedLyricsView.kt`, `AppleMusicLyricsView.kt` |
| **Kustomisasi Audio DSP, Equalizer & Preset Suara** | `playback/MusicService.kt`, `eq/audio/*`, `playback/audio/ReverbAudioProcessor.kt`, `constants/PreferenceKeys.kt` (`AudioStyleMode`) |
| **Tambah / Ganti Server Komik di Mode Baca** | `webtoon/WebtoonModels.kt` (`StoryServer`), `webtoon/StoryRepository.kt`, `ui/screens/story/*` |
| **Modifikasi Gamifikasi Streak, Level & Misi Harian** | `streak/StreakManager.kt`, `MusicJourneyManager.kt`, `DailyMissionManager.kt`, `ui/component/StreakComponents.kt` |
| **Sesuaikan URL Update & Keamanan Runtime** | `utils/Updater.kt`, `utils/SecurityGuard.kt`, `.github/workflows/build.yml` |
