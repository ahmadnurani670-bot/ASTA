package id.asta.app

/** Pembungkus mesin model bahasa di ponsel. Isinya diisi oleh salah satu varian: litert (sungguhan) atau kosong (tanpa model). */
interface MesinLokal {
    /** Memuat model ke memori. Lambat (beberapa detik); panggil di luar thread utama. */
    fun siap()

    /** Satu pertanyaan tanpa riwayat, mengembalikan teks mentah model. */
    fun jawab(prompt: String): String

    /** Melepas model dari memori. */
    fun tutup()
}
