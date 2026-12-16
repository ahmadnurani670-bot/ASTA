package id.asta.app

import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig

/** Varian dengan LiteRT-LM (berkas model .litertlm). Dipakai kalau gradle diberi asta.offline selain false. */
object Mesin {
    const val TERSEDIA = true

    fun buat(jalur: String): MesinLokal = MesinLiteRt(jalur)
}

private class MesinLiteRt(private val jalur: String) : MesinLokal {
    private var mesin: Engine? = null

    override fun siap() {
        if (mesin != null) return
        val e = Engine(EngineConfig(modelPath = jalur, backend = Backend.CPU()))
        e.initialize()
        mesin = e
    }

    override fun jawab(prompt: String): String {
        val e = mesin ?: throw IllegalStateException("Model belum dimuat.")
        val percakapan = e.createConversation()
        try {
            return percakapan.sendMessage(prompt).toString()
        } finally {
            try { percakapan.close() } catch (x: Exception) { }
        }
    }

    override fun tutup() {
        try { mesin?.close() } catch (x: Exception) { }
        mesin = null
    }
}
