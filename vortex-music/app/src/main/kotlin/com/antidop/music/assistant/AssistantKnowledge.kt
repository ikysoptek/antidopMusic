/**
 * Antidop Musik Project (C) 2026
 *
 * Peta pengetahuan lokal "Antidop AI": cara pakai fitur + tujuan navigasi.
 * Semua route di sini adalah route nyata yang terdaftar di NavigationBuilder,
 * dan semua mode adalah mode nyata aplikasi (lihat ui/mode/ModeAccess).
 */

package com.antidop.music.assistant

data class HowToEntry(
    val keywords: List<String>,
    val title: String,
    val body: String,
    val actionLabel: String,
    /** Perintah internal: __nav:<route> atau __mode:<id>. */
    val actionCommand: String,
)

data class NavEntry(
    val keywords: List<String>,
    val label: String,
    val route: String,
)

data class ModeEntry(
    val keywords: List<String>,
    val label: String,
    val modeId: String,
)

object AssistantKnowledge {

    val modes = listOf(
        ModeEntry(listOf("mode musik", "musik"), "Mode Musik", "music"),
        ModeEntry(listOf("mode baca", "baca", "story", "komik cerita"), "Mode Baca", "story"),
        ModeEntry(listOf("mode template", "template"), "Mode Template", "template"),
        ModeEntry(listOf("anime"), "Mode Anime", "anime"),
        ModeEntry(listOf("pinedrama", "pine drama", "pine"), "PineDrama", "pine"),
        ModeEntry(listOf("melolo"), "Melolo", "melolo"),
        ModeEntry(listOf("hatsu"), "Hatsu", "hatsu"),
        ModeEntry(listOf("kompres video hd", "kompres hd", "kompres video", "compress"), "Kompres Video HD", "hd"),
    )

    val pages = listOf(
        NavEntry(listOf("statistik", "stats"), "Statistik", "stats"),
        NavEntry(listOf("riwayat", "history"), "Riwayat", "history"),
        NavEntry(listOf("poster"), "Poster", "poster"),
        NavEntry(listOf("pustaka", "library", "perpustakaan"), "Pustaka", "library"),
        NavEntry(listOf("beranda", "home"), "Beranda", "home"),
        NavEntry(listOf("profil", "kamu", "akun saya"), "Profil", "profile"),
        NavEntry(listOf("pencarian", "halaman cari", "explore cari"), "Pencarian", "search_input"),
        NavEntry(listOf("tools", "alat"), "Tools", "tools"),
        NavEntry(listOf("mood", "genre"), "Mood & Genre", "mood_and_genres"),
        NavEntry(listOf("podcast"), "Podcast", "podcasts"),
        NavEntry(listOf("mixes", "mix"), "Mixes", "mixes"),
        NavEntry(listOf("top charts", "chart", "tangga lagu"), "Top Charts", "top_charts"),
        NavEntry(listOf("explore", "jelajahi"), "Explore", "explore"),
        NavEntry(listOf("rilis baru", "new release"), "Rilis Baru", "new_releases"),
        NavEntry(listOf("dengar bersama", "listen together", "titik temu"), "Dengar Bersama", "listen_together"),
        NavEntry(listOf("pengenalan lagu", "tebak lagu dari suara", "recognition", "shazam"), "Pengenalan Lagu", "recognition"),
        NavEntry(listOf("equalizer", "eq"), "Equalizer", "equalizer"),
        NavEntry(listOf("wrapped", "kilas balik"), "Kilas Balik", "wrapped"),
        NavEntry(listOf("motion poster"), "Motion Poster", "motion_poster"),
        // Pengaturan + sub-halamannya (route nyata di NavigationBuilder)
        NavEntry(listOf("pengaturan ai", "ai settings", "api key"), "Pengaturan AI", "settings/ai"),
        NavEntry(listOf("tema dan ikon", "tema & ikon", "tema ikon", "ganti tema", "ganti ikon"), "Tema & Ikon", "settings/appearance/theme"),
        NavEntry(listOf("tampilan", "appearance"), "Pengaturan Tampilan", "settings/appearance"),
        NavEntry(listOf("penyimpanan", "storage", "cache settings"), "Pengaturan Penyimpanan", "settings/storage"),
        NavEntry(listOf("pengaturan pemutar", "player settings"), "Pengaturan Pemutar", "settings/player"),
        NavEntry(listOf("alarm"), "Pengaturan Alarm", "settings/alarm"),
        NavEntry(listOf("privasi", "privacy"), "Pengaturan Privasi", "settings/privacy"),
        NavEntry(listOf("cadangkan", "backup", "pulihkan"), "Cadangkan & Pulihkan", "settings/backup_restore"),
        NavEntry(listOf("integrasi", "discord", "lastfm", "last fm"), "Integrasi", "settings/integrations"),
        NavEntry(listOf("pembaruan", "update aplikasi", "updater"), "Pembaruan", "settings/updater"),
        NavEntry(listOf("dynamic island", "island"), "Pengaturan Dynamic Island", "settings/island"),
        NavEntry(listOf("gaya lirik", "lyrics style"), "Gaya Lirik", "settings/lyrics_style"),
        NavEntry(listOf("konten", "content settings"), "Pengaturan Konten", "settings/content"),
        NavEntry(listOf("tentang aplikasi", "tentang developer", "about"), "Tentang", "settings/about"),
        NavEntry(listOf("pengaturan", "settings", "setelan"), "Pengaturan", "settings"),
    )

    val howTos = listOf(
        HowToEntry(
            keywords = listOf("poster"),
            title = "Buat poster",
            body = "Buka pemutar, ketuk Buat poster.\nPilih sampai 5 lagu dan fotomu, atur tampilannya, lalu simpan atau bagikan.",
            actionLabel = "Buka",
            actionCommand = "__nav:poster",
        ),
        HowToEntry(
            keywords = listOf("video lirik", "lirik video", "lyric video"),
            title = "Buat video lirik",
            body = "Putar lagunya, buka menu di pemutar, pilih buat video lirik.\nAtur gaya, latar, dan offset liriknya, lalu ekspor. Hasilnya tersimpan di galeri.",
            actionLabel = "Buka Beranda",
            actionCommand = "__nav:home",
        ),
        HowToEntry(
            keywords = listOf("kompres", "perkecil video", "status whatsapp", "status wa"),
            title = "Kompres Video HD",
            body = "Buka mode Kompres Video HD, pilih video dari galeri, pilih kualitas target (mis. untuk status WhatsApp), lalu kompres dan simpan.",
            actionLabel = "Buka",
            actionCommand = "__mode:hd",
        ),
        HowToEntry(
            keywords = listOf("template"),
            title = "Pakai Template",
            body = "Buka mode Template, pilih template yang kamu suka, ketuk slot foto untuk menggantinya dengan fotomu sendiri, lalu ekspor videonya.",
            actionLabel = "Buka",
            actionCommand = "__mode:template",
        ),
        HowToEntry(
            keywords = listOf("border", "bingkai profil", "frame profil"),
            title = "Ganti border profil",
            body = "Buka Profil, ketuk avatar/border kamu, lalu pilih bordernya.\nAda border gratis, hadiah level, hadiah streak, dan khusus developer — yang belum terbuka akan terkunci sampai syaratnya terpenuhi.",
            actionLabel = "Buka Profil",
            actionCommand = "__nav:profile",
        ),
        HowToEntry(
            keywords = listOf("dynamic island", "island"),
            title = "Dynamic Island",
            body = "Dynamic Island menampilkan lagu yang diputar dalam pill melayang.\nAtur tampilannya (dan izin overlay bila diminta) di Pengaturan Dynamic Island.",
            actionLabel = "Buka",
            actionCommand = "__nav:settings/island",
        ),
        HowToEntry(
            keywords = listOf("geser lirik", "sinkron lirik", "lirik telat", "lirik cepat", "lirik lambat", "offset lirik"),
            title = "Geser / sinkronkan lirik",
            body = "Langsung suruh di chat ini saja, contoh:\n• \"lirik terlalu cepat\" — lirik dimundurkan 0,5 detik\n• \"lirik lebih lambat\" / \"lirik lebih cepat\"\n• \"kembalikan\" — reset geseran lagu ini\n• \"sinkronkan lirik\" — kembali ke timing asli\nGeserannya tersimpan untuk lagu itu saja.",
            actionLabel = "Coba: Lirik terlalu cepat",
            actionCommand = "lirik terlalu cepat",
        ),
        HowToEntry(
            keywords = listOf("timer tidur", "sleep timer"),
            title = "Timer tidur",
            body = "Suruh di chat ini: \"timer tidur 30 menit\".\nMusik akan berhenti sendiri (dengan fade-out) setelah waktunya habis. Bilang \"matikan timer tidur\" untuk membatalkan.",
            actionLabel = "Timer tidur 30 menit",
            actionCommand = "timer tidur 30 menit",
        ),
        HowToEntry(
            keywords = listOf("terjemah lirik", "terjemahan lirik", "translate lirik", "romanisasi", "romaji"),
            title = "Terjemahan & romanisasi lirik",
            body = "Di pemutar, buka lirik lalu menu lirik untuk memilih bahasa terjemahan/romanisasi.\nPenyedia bawaannya gratis; kalau mau pakai model AI sendiri, isi API key di Pengaturan AI.",
            actionLabel = "Buka Pengaturan AI",
            actionCommand = "__nav:settings/ai",
        ),
        HowToEntry(
            keywords = listOf("api key", "hubungkan ai", "ai kustom", "openrouter", "openai", "antidop ai"),
            title = "Hubungkan Antidop AI",
            body = "Antidop AI bisa menjawab pertanyaan umum pakai API key milikmu sendiri (OpenAI-compatible: OpenRouter, OpenAI, Gemini, dll).\nIsi base URL, API key, dan model di Pengaturan AI — tersimpan lokal di HP ini saja, sama seperti yang dipakai terjemahan lirik AI.",
            actionLabel = "Atur API key",
            actionCommand = "__ai_dialog",
        ),
        HowToEntry(
            keywords = listOf("download lagu", "unduh lagu", "simpan lagu offline", "offline"),
            title = "Unduh lagu",
            body = "Buka menu lagu (titik tiga) lalu pilih Unduh. Lagu unduhan bisa diputar offline dari Pustaka.\nUkuran cache unduhan bisa diatur di Pengaturan Penyimpanan.",
            actionLabel = "Buka Pustaka",
            actionCommand = "__nav:library",
        ),
        HowToEntry(
            keywords = listOf("playlist", "buat daftar putar"),
            title = "Buat playlist",
            body = "Dari menu lagu pilih Tambahkan ke playlist, lalu buat playlist baru atau pilih yang sudah ada.\nSemua playlistmu ada di Pustaka.",
            actionLabel = "Buka Pustaka",
            actionCommand = "__nav:library",
        ),
        HowToEntry(
            keywords = listOf("tema", "ikon aplikasi", "ganti ikon", "logo"),
            title = "Tema & Ikon",
            body = "Buka Pengaturan, Tampilan, lalu Tema & Ikon untuk mengganti tema warna dan ikon/logo aplikasi.",
            actionLabel = "Buka",
            actionCommand = "__nav:settings/appearance/theme",
        ),
        HowToEntry(
            keywords = listOf("naik level", "level up", "xp", "streak"),
            title = "Level & streak",
            body = "Level pendengar naik dari XP yang terkumpul saat kamu mendengarkan lagu (1–10).\nStreak bertambah kalau kamu memutar musik tiap hari sebelum tengah malam. Keduanya membuka border profil khusus.",
            actionLabel = "Buka Profil",
            actionCommand = "__nav:profile",
        ),
        HowToEntry(
            keywords = listOf("dengar bersama", "listen together", "titik temu", "denger bareng"),
            title = "Dengar Bersama",
            body = "Buka Dengar Bersama dari Profil untuk membuat/masuk ruangan dan mendengarkan lagu yang sama bareng teman secara sinkron.",
            actionLabel = "Buka",
            actionCommand = "__nav:listen_together",
        ),
        HowToEntry(
            keywords = listOf("anime", "nonton anime"),
            title = "Mode Anime",
            body = "Mode Anime berisi katalog anime dan link nonton resmi. Buka dari pemilih mode atau suruh aku: \"buka mode anime\".",
            actionLabel = "Buka",
            actionCommand = "__mode:anime",
        ),
        HowToEntry(
            keywords = listOf("baca komik", "mode baca", "webtoon", "manhwa"),
            title = "Mode Baca & Hatsu",
            body = "Mode Baca untuk komik/cerita di dalam aplikasi sambil musik tetap jalan. Hatsu mode terpisah untuk komik & manhwa.",
            actionLabel = "Buka Mode Baca",
            actionCommand = "__mode:story",
        ),
        HowToEntry(
            keywords = listOf("drama", "pinedrama", "melolo"),
            title = "Drama pendek",
            body = "Ada dua mode drama pendek: PineDrama dan Melolo. Episode gratisnya bisa langsung ditonton dari masing-masing mode.",
            actionLabel = "Buka PineDrama",
            actionCommand = "__mode:pine",
        ),
        HowToEntry(
            keywords = listOf("tools", "alat"),
            title = "Tools",
            body = "Halaman Tools berisi banyak alat: downloader, AI foto, utilitas, berita, maker, meme, game, info, dan lainnya.\nKamu juga bisa suruh aku membuka tool tertentu, contoh: \"buka tool cek resi\".",
            actionLabel = "Buka Tools",
            actionCommand = "__nav:tools",
        ),
        HowToEntry(
            keywords = listOf("cache", "bersihkan cache", "hapus cache", "penyimpanan penuh"),
            title = "Cache & penyimpanan",
            body = "Ukuran cache lagu/gambar dan batasnya diatur di Pengaturan Penyimpanan, di sana juga ada tombol membersihkannya.\nTanya aku \"ukuran cache\" kalau mau tahu angka pastinya sekarang.",
            actionLabel = "Buka",
            actionCommand = "__nav:settings/storage",
        ),
        HowToEntry(
            keywords = listOf("equalizer", "eq", "bass"),
            title = "Equalizer",
            body = "Buka Equalizer untuk mengatur bass, treble, dan preset suara sesuai selera/headset kamu.",
            actionLabel = "Buka",
            actionCommand = "__nav:equalizer",
        ),
        HowToEntry(
            keywords = listOf("alarm"),
            title = "Alarm musik",
            body = "Atur alarm bangun dengan lagu pilihanmu di Pengaturan Alarm.",
            actionLabel = "Buka",
            actionCommand = "__nav:settings/alarm",
        ),
        HowToEntry(
            keywords = listOf("backup", "cadangkan", "pindah hp", "pulihkan data"),
            title = "Cadangkan & pulihkan",
            body = "Di Pengaturan, Cadangkan & Pulihkan, kamu bisa mengekspor data aplikasi (termasuk statistik/streak) ke file dan memulihkannya di HP lain.",
            actionLabel = "Buka",
            actionCommand = "__nav:settings/backup_restore",
        ),
    )
}
