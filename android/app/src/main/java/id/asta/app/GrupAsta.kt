package id.asta.app

import android.content.Context
import android.content.Intent

/** Alat suara untuk Grup AI. */
object GrupAsta {
    /** Menanyakan sesuatu ke anggota grup dan mengembalikan jawaban mereka. [anggota] kosong berarti dipilih otomatis; "semua" memanggil semua. */
    fun tanya(ctx: Context, pertanyaan: String, anggota: String): String {
        if (pertanyaan.isBlank()) return "Pertanyaan kosong."
        val sebutan = anggota.trim().removePrefix("@")
        val teks = if (sebutan.isEmpty()) pertanyaan.trim() else "@$sebutan " + pertanyaan.trim()
        val hasil = GrupAI.kirim(ctx, teks) { }
        CatatanAsta.tulis(ctx, "Bertanya ke Grup AI (" + hasil.joinToString(", ") { it.anggota.nama } + ")")
        return hasil.joinToString("\n") { it.anggota.nama + ": " + (it.jawaban ?: ("gagal, " + it.galat)) }
    }

    fun buka(ctx: Context): String = Pembuka.buka(ctx, Intent(ctx, GrupActivity::class.java), "Grup AI")
}
