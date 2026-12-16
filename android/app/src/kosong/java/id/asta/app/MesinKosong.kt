package id.asta.app

/** Varian tanpa pustaka model (asta.offline=false). Jalur cepat berbasis aturan tetap bekerja. */
object Mesin {
    const val TERSEDIA = false

    fun buat(jalur: String): MesinLokal = object : MesinLokal {
        override fun siap() = throw IllegalStateException("Build ini tidak menyertakan mesin model lokal.")
        override fun jawab(prompt: String): String = throw IllegalStateException("Build ini tidak menyertakan mesin model lokal.")
        override fun tutup() {}
    }
}
