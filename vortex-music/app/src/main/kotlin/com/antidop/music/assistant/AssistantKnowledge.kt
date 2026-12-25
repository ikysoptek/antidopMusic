/**
 * Antidop Musik Project (C) 2026
 *
 * Peta pengetahuan lokal "Antidop AI": cara pakai fitur + tujuan navigasi.
 * Semua route di sini adalah route nyata yang terdaftar di NavigationBuilder,
 * dan semua mode adalah mode nyata aplikasi (lihat ui/mode/ModeAccess).
 */

package com.antidop.music.assistant

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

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

    /** Nama pencipta, ditulis persis seperti ini di semua jawaban. */
    const val CREATOR_NAME = "ɪᴋʏ ᴠᴏʀᴛᴇx | 技術者"
    const val CREATOR_TITLE = "Founder Of Antidop Music"
    const val CREATOR_TIKTOK = "@ikysoptek_"

    /** Jawaban deterministik pencipta (dipakai mesin lokal, tanpa API). */
    val CREATOR_ANSWER =
        "Antidop Musik dibuat dan dikembangkan oleh $CREATOR_NAME — $CREATOR_TITLE. " +
            "TikTok penciptanya: $CREATOR_TIKTOK."

    private val dayNames = listOf(
        "Minggu", "Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu",
    )
    private val monthNames = listOf(
        "Januari", "Februari", "Maret", "April", "Mei", "Juni",
        "Juli", "Agustus", "September", "Oktober", "November", "Desember",
    )

    /**
     * Singkatan zona dari zona waktu perangkat: zona Indonesia dipetakan
     * pasti (WIB/WITA/WIT), zona lain memakai nama singkat TimeZone.
     */
    fun deviceZoneAbbreviation(
        zone: TimeZone = TimeZone.getDefault(),
        nowMillis: Long = System.currentTimeMillis(),
    ): String {
        when (zone.id) {
            "Asia/Jakarta", "Asia/Pontianak" -> return "WIB"
            "Asia/Makassar", "Asia/Ujung_Pandang" -> return "WITA"
            "Asia/Jayapura" -> return "WIT"
        }
        val cal = Calendar.getInstance(zone).apply { timeInMillis = nowMillis }
        val short = zone.getDisplayName(
            zone.inDaylightTime(cal.time),
            TimeZone.SHORT,
            Locale("id", "ID"),
        ).orEmpty().trim()
        return short.ifBlank { zone.id }
    }

    /**
     * Jam + tanggal perangkat sekarang, format Indonesia, mis.
     * "17.16 WIB, Jumat 25 Desember 2026". Selalu dari jam dan zona waktu
     * HP pengguna — bukan jam server API.
     */
    fun deviceNowLine(
        nowMillis: Long = System.currentTimeMillis(),
        zone: TimeZone = TimeZone.getDefault(),
    ): String {
        val cal = Calendar.getInstance(zone).apply { timeInMillis = nowMillis }
        val hour = cal.get(Calendar.HOUR_OF_DAY).toString().padStart(2, '0')
        val minute = cal.get(Calendar.MINUTE).toString().padStart(2, '0')
        val day = dayNames[(cal.get(Calendar.DAY_OF_WEEK) - 1).coerceIn(0, 6)]
        val month = monthNames[cal.get(Calendar.MONTH).coerceIn(0, 11)]
        return "$hour.$minute ${deviceZoneAbbreviation(zone, nowMillis)}, " +
            "$day ${cal.get(Calendar.DAY_OF_MONTH)} $month ${cal.get(Calendar.YEAR)}"
    }

    /**
     * Basis pengetahuan aplikasi untuk prompt provider (versi penuh).
     * [versionName] dari BuildConfig pemanggil; waktu selalu waktu
     * perangkat saat prompt dibuat. Tanpa email/secret/key apa pun.
     */
    fun promptKnowledge(versionName: String): String = buildString {
        appendLine("FAKTA APLIKASI ANTIDOP (sumber kebenaran; jangan dibantah, jangan bilang tidak tahu untuk hal-hal ini):")
        appendLine("- Antidop Musik (antidopMusic) dibuat dan dikembangkan oleh $CREATOR_NAME — $CREATOR_TITLE. TikTok penciptanya $CREATOR_TIKTOK. Kalau ditanya pencipta/pembuat/developer/founder Antidop, jawab nama itu persis seperti tertulis, jangan sebut nama lain.")
        appendLine("- Versi aplikasi yang terpasang di HP pengguna: ${versionName.ifBlank { "(tidak terbaca)" }}. Kalau ditanya versi aplikasi, sebut versi terpasang itu; untuk tahu ada pembaruan atau tidak arahkan ke Pengaturan, Pembaruan.")
        appendLine("- Waktu perangkat pengguna sekarang: ${deviceNowLine()} (zona ${TimeZone.getDefault().id}). Jam, tanggal, dan hari SELALU pakai waktu perangkat ini; JANGAN pakai jam/zona server API (mis. EST) dan jangan menebak waktu dari pengetahuanmu.")
        appendLine("- Musik: streaming dan putar lagu, playlist, unduh untuk offline, lirik sinkron karaoke per kata, terjemahan dan romanisasi lirik, geser offset lirik per lagu lewat chat ini (\"lirik terlalu cepat\", \"lirik lebih lambat\", \"sinkronkan lirik\"), lompat ke reff, timer tidur, equalizer, poster lagu, statistik, riwayat, Wrapped, pengenalan lagu, alarm musik.")
        appendLine("- Tampilan pemutar: Klasik dan Kaca 3D (latar foto custom dengan subjek tajam, pill pemutar, cover kotak, lirik di kanan), Ambient (tampilan suasana lagu), Dynamic Island (pill melayang lagu berjalan, diatur di Pengaturan Dynamic Island). Tema dan ikon aplikasi diganti di Pengaturan, Tampilan, Tema & Ikon.")
        appendLine("- Dengar Bersama: tab Ruang dan Obrolan umum. Buat atau gabung ruang (dari daftar ruang, kode, QR, atau undangan), dengar lagu yang sama secara sinkron bareng host dan pendengar lain, obrolan ruang, \"Minta lagu\" untuk memasukkan lagu ke antrean, \"Berikutnya\" untuk melihat antrean, Undang untuk mengajak teman. Host bisa mengganti atau menghapus latar ruang dari menu titik tiga di dalam ruang (Ganti latar ruang / Hapus latar, foto/GIF/video kecil) dan menyematkan pesan; member tidak bisa mengganti latar. Host menutup ruang mengakhiri ruang untuk semua pendengar dan menghapus antrean. Border balon chat diganti dari menu titik tiga Dengar Bersama, Border chat, Pilih gaya balon, lalu Simpan; border balon terpisah dari border avatar.")
        appendLine("- Mode lain: Template (video template, ganti slot foto dengan foto sendiri, ekspor), Sokuja (anime), PiuPiu (nonton/streaming video), PineDrama dan Melolo (drama pendek; episode gratis ditonton di mode masing-masing), Hatsu (komik dan manhwa), Peta Cuaca (radar hujan, satelit, angin, peringatan, gempa, petir, topan di atas peta), Kompres Video HD (perkecil video, mis. untuk status WhatsApp), Tools (banyak alat termasuk edit foto AI; bisa disuruh \"buka tool ...\" di chat ini), Studio Video Lirik (buat video lirik dari pemutar/menu lagu, atur gaya, latar, dan offset, lalu ekspor).")
        appendLine("- Profil: level pendengar naik dari XP saat mendengarkan lagu, streak bertambah kalau memutar musik tiap hari sebelum tengah malam, ada misi harian. Border avatar dibuka lewat jalur gratis, level, streak, misi, atau khusus developer; TIDAK ada border berbayar. Ganti border di Profil, ketuk avatar/border, pilih yang sudah terbuka.")
        appendLine("- Pengaturan penting: \"Hapus riwayat saat aplikasi ditutup\" ada di Pengaturan Pemutar (membersihkan riwayat lagu dan antrean tersimpan saat aplikasi dihapus dari recent apps); ukuran dan batas cache di Pengaturan Penyimpanan; Cadangkan & Pulihkan untuk pindah HP; Tentang berisi info aplikasi dan developer.")
        appendLine("- Antidop AI (kamu): perintah lokal yang diketik di chat ini dijalankan aplikasi, mis. \"putar lagu sesi potret\", \"jeda\", \"ke reff\", \"lirik terlalu cepat\", \"timer tidur 30 menit\", \"lagu teratas bulan ini\", \"buka tools\", dan edit foto dari ikon kamera di chat. Kalau pengguna menyuruh aksi itu, beri tahu perintahnya bisa diketik langsung di chat ini.")
        append("Jangan mengarang fitur, harga, atau tautan di luar fakta ini. Kalau sesuatu tidak ada di fakta ini, bilang belum tahu untuk bagian itu saja, bukan untuk pencipta, versi, jam, atau fitur di atas.")
    }

    /**
     * Versi ringkas basis pengetahuan untuk provider yang prompt-nya
     * berjalan di query URL GET (Cuki): fakta inti yang sama, jauh lebih
     * pendek supaya URL tetap aman.
     */
    fun compactPromptKnowledge(versionName: String): String = buildString {
        appendLine("FAKTA APLIKASI ANTIDOP (sumber kebenaran, jangan dibantah):")
        appendLine("- Pencipta/pembuat/developer/founder Antidop Musik: $CREATOR_NAME — $CREATOR_TITLE, TikTok $CREATOR_TIKTOK. Jawab nama itu persis, jangan bilang tidak tahu.")
        appendLine("- Versi terpasang di HP pengguna: ${versionName.ifBlank { "(tidak terbaca)" }} (cek pembaruan di Pengaturan, Pembaruan).")
        appendLine("- Waktu perangkat pengguna sekarang: ${deviceNowLine()} (zona ${TimeZone.getDefault().id}). Jam/tanggal/hari SELALU dari waktu perangkat ini, JANGAN pakai jam server (mis. EST).")
        appendLine("- Fitur: Musik (streaming, playlist, unduh offline, lirik karaoke per kata, terjemahan/romanisasi, offset lirik per lagu, ke reff, timer tidur, equalizer, poster, statistik/riwayat/Wrapped), pemutar Klasik dan Kaca 3D (foto custom), Ambient, Dynamic Island, tema & ikon (Pengaturan, Tampilan, Tema & Ikon).")
        appendLine("- Dengar Bersama (tab Ruang + Obrolan umum): buat/gabung ruang, dengar sinkron bareng, obrolan ruang, Minta lagu masuk antrean, Berikutnya lihat antrean, Undang teman; host ganti/hapus latar ruang dari menu titik tiga di ruang (member tidak bisa); border balon chat dari menu titik tiga Dengar Bersama, Border chat, Pilih gaya balon, Simpan (terpisah dari border avatar).")
        appendLine("- Mode: Template (ganti slot foto, ekspor video), Sokuja (anime), PiuPiu (streaming video), PineDrama, Melolo, Hatsu (komik/manhwa), Peta Cuaca (radar hujan/satelit/angin/gempa/petir/topan), Kompres Video HD (mis. status WhatsApp), Tools (termasuk edit foto AI), Studio Video Lirik (dari pemutar, atur gaya/latar/offset, ekspor).")
        appendLine("- Profil: level dari XP dengar, streak harian sebelum tengah malam, misi; border avatar gratis/level/streak/misi/developer, tidak ada yang berbayar; ganti di Profil, ketuk avatar/border.")
        appendLine("- \"Hapus riwayat saat aplikasi ditutup\" di Pengaturan Pemutar; cache di Pengaturan Penyimpanan; Tentang berisi info aplikasi/developer.")
        append("Perintah lokal di chat ini dijalankan aplikasi (putar judul lagu, jeda, ke reff, geser lirik, timer tidur, buka halaman/mode/tool, edit foto ikon kamera). Jangan mengarang fitur/harga/tautan di luar fakta ini.")
    }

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
            keywords = listOf("studio video lirik", "video lirik", "lirik video", "lyric video"),
            title = "Studio Video Lirik",
            body = "Putar lagunya, buka menu di pemutar, pilih buat video lirik untuk masuk Studio Video Lirik.\nAtur gaya, latar, dan offset liriknya, lalu ekspor. Hasilnya tersimpan di galeri.",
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
            body = "Buka Profil, ketuk avatar/border kamu, lalu pilih bordernya.\nBorder dibuka lewat jalur gratis, level, streak, misi, atau khusus developer — tidak ada border berbayar. Yang belum terbuka terkunci sampai syaratnya terpenuhi. Border avatar ini terpisah dari border balon chat Dengar Bersama.",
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
            keywords = listOf(
                "lirik tidak sinkron", "lirik nggak sinkron", "lirik ga sinkron",
                "lirik gak sinkron", "lirik tidak pas", "lirik meleset",
                "geser lirik", "sinkron lirik", "lirik telat", "lirik cepat",
                "lirik lambat", "offset lirik",
            ),
            title = "Lirik tidak sinkron / geser lirik",
            body = "Kalau liriknya tidak sinkron, geser offset-nya langsung dari chat ini:\n• \"lirik terlalu cepat\" — lirik muncul duluan, dimundurkan 0,5 detik\n• \"lirik terlalu lambat\" — lirik ketinggalan, dimajukan 0,5 detik\n• Sebut angkanya juga bisa, mis. \"lirik lebih lambat 1 detik\"\n• \"kembalikan\" — reset geseran lagu ini\n• \"sinkronkan lirik\" — kembali ke timing asli\nGeserannya tersimpan untuk lagu itu saja, lagu lain tidak ikut berubah.",
            actionLabel = "Sinkronkan lirik",
            actionCommand = "sinkronkan lirik",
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
            body = "Level pendengar naik dari XP yang terkumpul saat kamu mendengarkan lagu.\nStreak bertambah kalau kamu memutar musik tiap hari sebelum tengah malam, dan ada misi harian juga. Level, streak, dan misi membuka border profil khusus — tidak ada border berbayar.",
            actionLabel = "Buka Profil",
            actionCommand = "__nav:profile",
        ),
        HowToEntry(
            keywords = listOf("dengar bersama", "listen together", "titik temu", "denger bareng", "obrolan umum"),
            title = "Dengar Bersama & Obrolan umum",
            body = "Buka Dengar Bersama, ada tab Ruang dan Obrolan umum.\nDi tab Ruang kamu bisa membuat ruang atau gabung ruang orang lain (dari daftar, kode, QR, atau undangan), lalu mendengarkan lagu yang sama secara sinkron bareng host dan pendengar lain sambil ngobrol di obrolan ruang.\nDi dalam ruang: \"Minta lagu\" memasukkan lagu ke antrean, \"Berikutnya\" melihat antrean, \"Undang\" mengajak teman. Host yang menutup ruang mengakhiri ruang untuk semua pendengar dan menghapus antrean; member yang keluar, lagu di HP-nya tetap berputar.\nObrolan umum adalah chat global semua pengguna Antidop di luar ruang.",
            actionLabel = "Buka Dengar Bersama",
            actionCommand = "__nav:listen_together",
        ),
        HowToEntry(
            keywords = listOf("border balon", "border chat", "gaya balon", "balon chat"),
            title = "Ganti border balon chat",
            body = "Di Dengar Bersama, ketuk menu titik tiga di kanan atas, pilih Border chat, lalu di \"Pilih gaya balon\" pilih gayanya (pratinjaunya langsung kelihatan) dan ketuk Simpan.\nBorder balon ini untuk balon pesan chat kamu dan terpisah dari border avatar profil.",
            actionLabel = "Buka Dengar Bersama",
            actionCommand = "__nav:listen_together",
        ),
        HowToEntry(
            keywords = listOf("ganti latar ruang", "latar ruang", "background ruang", "hapus latar"),
            title = "Ganti latar ruang",
            body = "Latar ruang hanya bisa diganti host. Di dalam ruangmu, ketuk menu titik tiga di kanan atas, pilih \"Ganti latar ruang\", lalu pilih foto, GIF, atau video kecil dari galeri.\nUntuk mengembalikan latar bawaan, menu yang sama lalu \"Hapus latar\". Member tidak melihat menu ini dan tidak bisa mengganti latar ruang orang lain.",
            actionLabel = "Buka Dengar Bersama",
            actionCommand = "__nav:listen_together",
        ),
        HowToEntry(
            keywords = listOf("minta lagu di ruang", "minta lagu", "request lagu", "antrean ruang"),
            title = "Minta lagu di ruang",
            body = "Di dalam ruang Dengar Bersama, ketuk \"Minta lagu\", cari lagunya, lalu kirim — lagu itu masuk antrean ruang dan diputar bergiliran, nama pemintanya ikut tampil.\nAntreannya bisa dilihat dari tombol \"Berikutnya\".",
            actionLabel = "Buka Dengar Bersama",
            actionCommand = "__nav:listen_together",
        ),
        HowToEntry(
            keywords = listOf(
                "hapus riwayat saat aplikasi ditutup", "hapus riwayat saat ditutup",
                "riwayat saat aplikasi ditutup", "riwayat saat ditutup",
            ),
            title = "Hapus riwayat saat aplikasi ditutup",
            body = "Pengaturannya ada di Pengaturan, Pengaturan Pemutar, namanya \"Hapus riwayat saat aplikasi ditutup\".\nKalau dinyalakan, riwayat lagu dan antrean tersimpan dibersihkan saat aplikasi dihapus dari recent apps. Kalau dimatikan, riwayat dan antrean tetap tersimpan untuk dibuka lagi nanti.",
            actionLabel = "Buka Pengaturan Pemutar",
            actionCommand = "__nav:settings/player",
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
