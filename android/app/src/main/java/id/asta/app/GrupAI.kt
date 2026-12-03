package id.asta.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Grup AI: beberapa model dengan bidang masing-masing dalam satu ruang obrolan di dalam Asta.
 * Anggota dan percakapan tersimpan di HP ini (grup_ai.json) dan tidak ikut sinkronisasi. Kunci OpenRouter disimpan terenkripsi.
 */
object GrupAI {
    private const val BERKAS = "grup_ai.json"
    private const val MAKS_PESAN_SIMPAN = 200
    private const val DASAR_OPENROUTER = "https://openrouter.ai/api/v1/chat/completions"
    private val kunci = Any()

    // ---------- penyimpanan ----------

    class Isi(val anggota: List<Anggota>, val pesan: List<PesanGrup>)

    private fun berkas(ctx: Context) = File(ctx.filesDir, BERKAS)

    fun muat(ctx: Context): Isi = synchronized(kunci) { bacaBerkas(ctx) }

    private fun bacaBerkas(ctx: Context): Isi {
        return try {
            val f = berkas(ctx)
            if (!f.exists()) return Isi(GrupAturan.bawaan(), emptyList())
            val o = JSONObject(f.readText(Charsets.UTF_8))
            val a = ArrayList<Anggota>()
            val ja = o.optJSONArray("anggota") ?: JSONArray()
            for (i in 0 until ja.length()) {
                val x = ja.getJSONObject(i)
                a.add(Anggota(x.getString("id"), x.getString("nama"), x.optString("bidang"), x.optString("penyedia", GrupAturan.PENYEDIA_OPENROUTER),
                    x.optString("model"), x.optString("instruksi"), x.optBoolean("aktif", true)))
            }
            val p = ArrayList<PesanGrup>()
            val jp = o.optJSONArray("pesan") ?: JSONArray()
            for (i in 0 until jp.length()) {
                val x = jp.getJSONObject(i)
                p.add(PesanGrup(x.optString("dari"), x.optString("teks"), x.optLong("waktu")))
            }
            Isi(if (a.isEmpty()) GrupAturan.bawaan() else a, p)
        } catch (e: Exception) {
            Isi(GrupAturan.bawaan(), emptyList())
        }
    }

    private fun tulis(ctx: Context, isi: Isi) = synchronized(kunci) {
        try {
            val o = JSONObject()
            val ja = JSONArray()
            for (a in isi.anggota) {
                ja.put(JSONObject().put("id", a.id).put("nama", a.nama).put("bidang", a.bidang).put("penyedia", a.penyedia)
                    .put("model", a.model).put("instruksi", a.instruksi).put("aktif", a.aktif))
            }
            val jp = JSONArray()
            for (p in isi.pesan.takeLast(MAKS_PESAN_SIMPAN)) jp.put(JSONObject().put("dari", p.pengirim).put("teks", p.teks).put("waktu", p.waktu))
            o.put("anggota", ja).put("pesan", jp)
            val sementara = File(ctx.filesDir, "$BERKAS.tmp")
            sementara.writeText(o.toString(), Charsets.UTF_8)
            if (!sementara.renameTo(berkas(ctx))) {
                berkas(ctx).writeText(o.toString(), Charsets.UTF_8)
                sementara.delete()
            }
        } catch (e: Exception) {
            // gagal menulis tidak boleh menjatuhkan obrolan
        }
    }

    fun simpanAnggota(ctx: Context, a: Anggota): String? {
        val isi = muat(ctx)
        val bersih = a.salin(nama = GrupAturan.rapikanNama(a.nama), model = a.model.trim(), instruksi = a.instruksi.trim(), bidang = a.bidang.trim())
        GrupAturan.periksa(bersih, isi.anggota)?.let { return it }
        val ada = isi.anggota.any { it.id == a.id }
        if (!ada && isi.anggota.size >= GrupAturan.MAKS_ANGGOTA) return "Anggota grup paling banyak ${GrupAturan.MAKS_ANGGOTA}."
        val baru = if (ada) isi.anggota.map { if (it.id == a.id) bersih else it } else isi.anggota + bersih
        tulis(ctx, Isi(baru, isi.pesan))
        return null
    }

    fun hapusAnggota(ctx: Context, id: String): Boolean {
        val isi = muat(ctx)
        if (isi.anggota.size <= 1 || isi.anggota.none { it.id == id }) return false
        tulis(ctx, Isi(isi.anggota.filter { it.id != id }, isi.pesan.filter { it.pengirim != id }))
        return true
    }

    fun pulihkanBawaan(ctx: Context) {
        val isi = muat(ctx)
        tulis(ctx, Isi(GrupAturan.bawaan(), isi.pesan))
    }

    fun kosongkanObrolan(ctx: Context) {
        tulis(ctx, Isi(muat(ctx).anggota, emptyList()))
    }

    fun idBaru(ctx: Context): String = "a" + System.currentTimeMillis().toString(36)

    fun kunciOpenRouter(ctx: Context): String = Setelan.rahasia(ctx, "openrouter")

    fun simpanKunciOpenRouter(ctx: Context, k: String) = Setelan.simpanRahasia(ctx, "openrouter", k)

    // ---------- pemanggilan model ----------

    class GalatModel(pesan: String) : Exception(pesan)

    private fun ramah(e: Throwable): String = if (e is GalatModel) e.message ?: "Gangguan." else Galat.ramah(e)

    private fun panggilGemini(ctx: Context, a: Anggota, sistem: String, giliran: List<Pair<String, String>>): String {
        val k = Setelan.kunciApi(ctx)
        if (k.isBlank()) throw GalatModel("Kunci API Gemini belum diisi di Setelan.")
        val model = a.model.ifBlank { Setelan.modelChat(ctx) }
        val isi = JSONObject()
        isi.put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", sistem))))
        val contents = JSONArray()
        for ((peran, teks) in giliran) {
            contents.put(JSONObject().put("role", if (peran == "assistant") "model" else "user").put("parts", JSONArray().put(JSONObject().put("text", teks))))
        }
        isi.put("contents", contents)
        val data = Gemini.panggil(k, model, isi)
        if (data.optJSONObject("promptFeedback")?.optString("blockReason", "")?.isNotEmpty() == true) throw GalatModel("Diblokir oleh filter keamanan Gemini.")
        val parts = data.optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts") ?: JSONArray()
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val p = parts.getJSONObject(i)
            if (p.has("text") && !p.optBoolean("thought", false)) sb.append(p.getString("text"))
        }
        return sb.toString()
    }

    private fun panggilOpenRouter(ctx: Context, a: Anggota, sistem: String, giliran: List<Pair<String, String>>): String {
        val k = kunciOpenRouter(ctx)
        if (k.isBlank()) throw GalatModel("Kunci OpenRouter belum diisi. Buka Grup AI, menu Kunci OpenRouter.")
        val pesan = JSONArray()
        pesan.put(JSONObject().put("role", "system").put("content", sistem))
        for ((peran, teks) in giliran) pesan.put(JSONObject().put("role", peran).put("content", teks))
        val isi = JSONObject().put("model", a.model).put("messages", pesan).put("max_tokens", 900)

        var percobaan = 0
        while (true) {
            val c = URL(DASAR_OPENROUTER).openConnection() as HttpURLConnection
            try {
                c.requestMethod = "POST"
                c.connectTimeout = 15000
                c.readTimeout = 90000
                c.setRequestProperty("Content-Type", "application/json")
                c.setRequestProperty("Authorization", "Bearer $k")
                c.setRequestProperty("X-Title", "Asta")
                c.doOutput = true
                c.outputStream.use { it.write(isi.toString().toByteArray(Charsets.UTF_8)) }
                val kode = c.responseCode
                val teks = (if (kode in 200..299) c.inputStream else c.errorStream)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
                if (kode in 200..299) {
                    val o = JSONObject(teks)
                    // OpenRouter kadang membalas HTTP 200 dengan objek error.
                    o.optJSONObject("error")?.let { throw GalatModel("OpenRouter: " + it.optString("message", "gangguan").take(160)) }
                    val isiJawab = o.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")?.optString("content", "") ?: ""
                    return if (isiJawab == "null") "" else isiJawab
                }
                if (percobaan == 0 && (kode == 429 || kode == 503)) {
                    percobaan++
                    Thread.sleep(3000)
                    continue
                }
                var detail = "HTTP $kode"
                try { detail = JSONObject(teks).getJSONObject("error").getString("message") } catch (e: Exception) { }
                throw GalatModel(
                    when (kode) {
                        401 -> "Kunci OpenRouter ditolak. Periksa kuncinya."
                        402 -> "Saldo OpenRouter tidak cukup untuk model ${a.model}. Isi saldo atau pilih model gratis."
                        404 -> "Model ${a.model} tidak ditemukan. Periksa namanya di openrouter.ai/models lalu ubah anggota ini."
                        429 -> "Model ${a.model} sedang dibatasi atau kuotanya habis. Coba lagi sebentar."
                        else -> "OpenRouter: " + detail.take(160)
                    },
                )
            } finally {
                c.disconnect()
            }
        }
    }

    /** Jawaban satu anggota untuk percakapan sekarang. Melempar GalatModel bila gagal. */
    private fun jawab(ctx: Context, a: Anggota, isi: Isi): String {
        val giliran = GrupAturan.giliran(a, isi.pesan, isi.anggota)
        if (giliran.isEmpty()) throw GalatModel("Belum ada pesan untuk dijawab.")
        val sistem = GrupAturan.instruksiSistem(a, isi.anggota, Setelan.teks(ctx, "nama"))
        val mentah = if (a.penyedia == GrupAturan.PENYEDIA_GEMINI) panggilGemini(ctx, a, sistem, giliran) else panggilOpenRouter(ctx, a, sistem, giliran)
        val bersih = GrupAturan.bersihkanJawaban(a, mentah)
        if (bersih.isEmpty()) throw GalatModel("${a.nama} tidak memberi jawaban.")
        return bersih
    }

    /** Hasil satu anggota dalam satu pengiriman: jawaban atau galat. */
    class Balasan(val anggota: Anggota, val jawaban: String?, val galat: String?)

    /**
     * Mengirim pesan pengguna ke grup. Penerima menjawab satu per satu; yang berikutnya sudah membaca jawaban sebelumnya.
     * [saatBalasan] dipanggil setelah tiap anggota selesai, di thread pemanggil.
     */
    fun kirim(ctx: Context, teks: String, saatBalasan: (Balasan) -> Unit): List<Balasan> {
        val app = ctx.applicationContext
        var isi = muat(app)
        val tujuan = GrupAturan.tentukan(teks, isi.anggota)
        if (tujuan.penerima.isEmpty()) return listOf(Balasan(isi.anggota.first(), null, "Tidak ada anggota yang aktif."))
        val pesanPengguna = PesanGrup("", teks.trim().take(GrupAturan.MAKS_TEKS), System.currentTimeMillis())
        isi = Isi(isi.anggota, isi.pesan + pesanPengguna)
        tulis(app, isi)

        val hasil = ArrayList<Balasan>()
        for (a in tujuan.penerima) {
            val b = try {
                val j = jawab(app, a, isi)
                isi = Isi(isi.anggota, isi.pesan + PesanGrup(a.id, j, System.currentTimeMillis()))
                tulis(app, isi)
                Balasan(a, j, null)
            } catch (e: Exception) {
                Balasan(a, null, ramah(e))
            }
            hasil.add(b)
            saatBalasan(b)
        }
        return hasil
    }

    /** Uji cepat satu anggota (tombol Uji): mengirim satu sapaan tanpa menyimpan apa pun. */
    fun uji(ctx: Context, a: Anggota): String {
        val isi = Isi(listOf(a), listOf(PesanGrup("", "Perkenalkan dirimu dalam satu kalimat.", System.currentTimeMillis())))
        return try { jawab(ctx.applicationContext, a, isi) } catch (e: Exception) { "Gagal: " + ramah(e) }
    }
}
