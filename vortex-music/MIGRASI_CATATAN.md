# Antidop Musik 5.0.1 — catatan migrasi

Status: BELUM dikompilasi (tanpa Gradle/jaringan saat penggabungan). Jalankan
`./gradlew assembleFossMobileArm64Release` lalu perbaiki error kompilasi bila ada.

Perlu dikerjakan/dicek manual:
1. Logo: ikon & logo saat ini adalah PLACEHOLDER buatan otomatis. Ganti dengan logo asli:
   res/mipmap-*/ic_launcher*.png, drawable/antidop_icon.jpg, drawable/antidop_mark.jpg,
   drawable-nodpi/ic_antidop_style_*.webp, drawable/ic_launcher_antidop_*.xml.
   Gambar emblem dalam kode (AntidopLogo*.kt, AntidopFlameAndEmblem.kt) masih menggambar bentuk lama.
2. Identitas developer dipertahankan apa adanya (email & ID Supabase di DeveloperRealtimeManager/ToolsCore).
3. Poster Lirik/Playlist memakai versi dari zip Vortex (repo Git/tag green-wave3b3 tidak tersedia).
4. Widget & layanan khusus Vortex (PhotoWidget, AccessibilityService lockscreen, alias ikon Vortex) tidak ikut digabung.
5. Daftar tab: Beranda, Cari, Perpustakaan, Tools, Profil (Explore tetap rute "explore").
6. Aset eksternal lama (video/suara intro, GIF level) belum diganti.
7. build.yml: sesuaikan nama repo rilis (antidop/update-AntidopMusik).
