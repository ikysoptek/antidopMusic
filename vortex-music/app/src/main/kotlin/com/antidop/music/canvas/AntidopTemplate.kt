package com.antidop.music.canvas

import android.graphics.Color
import android.net.Uri

/**
 * Posisi wajah dalam pecahan ukuran foto.
 *
 * @param centerX pusat horizontal wajah (0..1) dibagi lebar foto.
 * @param centerY pusat vertikal wajah (0..1) dibagi tinggi foto.
 * @param width    lebar wajah (0..1) dibagi lebar foto. Makin besar, potret makin kecil.
 */
data class FaceAnchor(
    val centerX: Float = 0.50f,
    val centerY: Float = 0.28f,
    val width: Float = 0.25f
) {
    init {
        require(centerX in 0f..1f) { "centerX harus 0..1" }
        require(centerY in 0f..1f) { "centerY harus 0..1" }
        require(width in 0.025f..1f) { "width harus 0.025..1" }
    }
}

/**
 * Konfigurasi template video Antidop Music.
 *
 * Semua teks, warna, foto, musik, dan klip bisa diganti tanpa menyentuh kode animasi.
 * Gerak, kamera, tipografi, dan urutan adegan tetap mengikuti choreography bawaan.
 */
data class AntidopTemplate(
    /** Foto utama (JPG/PNG). PNG transparan langsung dipakai sebagai cutout. */
    val photo: Uri,
    /** Foto kedua untuk bayangan hitam-putih di huruf N. Jika null, foto utama dipakai dua kali. */
    val backPhoto: Uri? = null,
    /** Posisi wajah manual. Ini cara paling akurat untuk menyesuaikan crop. */
    val face: FaceAnchor = FaceAnchor(),
    /** Posisi wajah untuk foto kedua. Jika null, memakai [face]. */
    val backFace: FaceAnchor? = null,
    /** Dua baris caption kecil di samping potret. */
    val captionLines: List<String> = listOf(
        "why antidop? because antidop",
        "is me and me is antidop"
    ),
    /** Judul lagu pada kartu penutup. */
    val songTitle: String = "KASIH ABA-ABA",
    /** Kredit artis pada kartu penutup. */
    val credits: String = "Rayi Putra, Tenxi, Rimsial",
    /** Watermark wajib yang tampil di penutup. */
    val watermark: String = "ANTIDOP MUSIC",
    /** Warna logo hijau Antidop Music. */
    val brandColor: Int = Color.rgb(15, 197, 142),
    /** Warna watermark ungu di penutup. */
    val watermarkColor: Int = Color.rgb(255, 48, 117),
    /** Audio M4A/AAC. Jika null memakai assets/Kasih-Aba-Aba.m4a. */
    val music: Uri? = null,
    /** Klip video 1,2 detik (36 frame @30fps) untuk adegan Tenxi. Jika null memakai assets/04-tenxi.mp4. */
    val clip: Uri? = null,
    /** Deteksi wajah otomatis dengan ML Kit. Jika false, memakai [face] manual. */
    val autoDetectFace: Boolean = false,
    /** Tampilkan lingkaran bantu posisi wajah di preview. */
    val showFaceOverlay: Boolean = true,
    /** Ukuran render. 720 untuk preview, 1440 untuk export. */
    val resolution: Int = 1440,
    /** Frame rate export untuk bagian 60 fps. */
    val fps: Int = 60
) {
    val effectiveBackPhoto: Uri get() = backPhoto ?: photo
    val effectiveBackFace: FaceAnchor get() = backFace ?: face
}
