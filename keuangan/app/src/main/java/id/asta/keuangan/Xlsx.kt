package id.asta.keuangan

import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Satu lembar kerja Excel yang sudah berupa XML. */
class LembarXlsx(val nama: String, val xml: String)

/** Penulis xlsx minimal dengan banyak sheet (paket OOXML tanpa pustaka). Murni JVM supaya bisa diuji. */
object Xlsx {
    const val GAYA_BIASA = 0
    const val GAYA_TEBAL = 1
    const val GAYA_RIBUAN = 2
    const val GAYA_TANGGAL = 3

    private const val XML = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"
    private const val NS = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
    private const val NS_REL = "http://schemas.openxmlformats.org/package/2006/relationships"
    private const val NS_TIPE = "http://schemas.openxmlformats.org/package/2006/content-types"
    private const val REL_DOK = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"

    private fun esc(s: String): String = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private fun kolom(n: Int): String {
        var x = n
        val sb = StringBuilder()
        while (x >= 0) {
            sb.insert(0, 'A' + (x % 26))
            x = x / 26 - 1
        }
        return sb.toString()
    }

    private fun gaya(g: Int) = if (g == GAYA_BIASA) "" else " s=\"$g\""

    /** Isi sel. Teks, angka, tanggal, atau rumus dengan nilai tersimpan. */
    sealed class Sel {
        class Teks(val isi: String, val gaya: Int = Xlsx.GAYA_BIASA) : Sel()
        class Angka(val nilai: Long, val gaya: Int = Xlsx.GAYA_RIBUAN) : Sel()
        class Tanggal(val nilai: LocalDate) : Sel()
        class Rumus(val rumus: String, val nilai: Long, val gaya: Int = Xlsx.GAYA_RIBUAN) : Sel()
    }

    private fun serial(d: LocalDate): Long = ChronoUnit.DAYS.between(LocalDate.of(1899, 12, 30), d)

    /** [baris] adalah daftar baris; baris pertama biasanya judul kolom. [lebar] dalam karakter. */
    fun lembar(nama: String, lebar: List<Int>, baris: List<List<Sel>>): LembarXlsx {
        val data = StringBuilder()
        for ((r, sel) in baris.withIndex()) {
            data.append("<row r=\"").append(r + 1).append("\">")
            for ((k, s) in sel.withIndex()) {
                val ref = kolom(k) + (r + 1)
                when (s) {
                    is Sel.Teks -> data.append("<c r=\"$ref\"").append(gaya(s.gaya)).append(" t=\"inlineStr\"><is><t xml:space=\"preserve\">")
                        .append(esc(s.isi)).append("</t></is></c>")
                    is Sel.Angka -> data.append("<c r=\"$ref\"").append(gaya(s.gaya)).append("><v>").append(s.nilai).append("</v></c>")
                    is Sel.Tanggal -> data.append("<c r=\"$ref\"").append(gaya(GAYA_TANGGAL)).append("><v>").append(serial(s.nilai)).append("</v></c>")
                    is Sel.Rumus -> data.append("<c r=\"$ref\"").append(gaya(s.gaya)).append("><f>").append(esc(s.rumus)).append("</f><v>")
                        .append(s.nilai).append("</v></c>")
                }
            }
            data.append("</row>")
        }
        val cols = StringBuilder()
        if (lebar.isNotEmpty()) {
            cols.append("<cols>")
            for ((i, w) in lebar.withIndex()) {
                cols.append("<col min=\"${i + 1}\" max=\"${i + 1}\" width=\"$w\" customWidth=\"1\"/>")
            }
            cols.append("</cols>")
        }
        return LembarXlsx(nama, XML + "<worksheet xmlns=\"$NS\">" + cols + "<sheetData>" + data + "</sheetData></worksheet>")
    }

    /** Nama sheet Excel: maksimal 31 karakter, tanpa [ ] : * ? / \, dan tidak boleh kembar. */
    fun namaAman(asal: String, terpakai: Set<String>): String {
        val dasar = asal.replace(Regex("[\\[\\]:*?/\\\\]"), "_").trim().ifEmpty { "Lembar" }.take(31)
        var n = dasar
        var i = 2
        while (terpakai.any { it.equals(n, ignoreCase = true) }) {
            val akhiran = " ($i)"
            n = dasar.take(31 - akhiran.length) + akhiran
            i++
        }
        return n
    }

    private const val STYLES = XML +
        "<styleSheet xmlns=\"$NS\">" +
        "<fonts count=\"2\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font><font><b/><sz val=\"11\"/><name val=\"Calibri\"/></font></fonts>" +
        "<fills count=\"2\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill patternType=\"gray125\"/></fill></fills>" +
        "<borders count=\"1\"><border><left/><right/><top/><bottom/><diagonal/></border></borders>" +
        "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>" +
        "<cellXfs count=\"4\">" +
        "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/>" +
        "<xf numFmtId=\"0\" fontId=\"1\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyFont=\"1\"/>" +
        "<xf numFmtId=\"3\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyNumberFormat=\"1\"/>" +
        "<xf numFmtId=\"14\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyNumberFormat=\"1\"/>" +
        "</cellXfs>" +
        "<cellStyles count=\"1\"><cellStyle name=\"Normal\" xfId=\"0\" builtinId=\"0\"/></cellStyles></styleSheet>"

    fun bungkus(sheet: List<LembarXlsx>): ByteArray {
        require(sheet.isNotEmpty()) { "Minimal satu sheet." }
        val tipe = StringBuilder(
            XML + "<Types xmlns=\"$NS_TIPE\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
                "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
                "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>" +
                "<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>",
        )
        val daftar = StringBuilder()
        val relBuku = StringBuilder(XML + "<Relationships xmlns=\"$NS_REL\">")
        for ((i, s) in sheet.withIndex()) {
            val n = i + 1
            tipe.append("<Override PartName=\"/xl/worksheets/sheet$n.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>")
            daftar.append("<sheet name=\"").append(esc(s.nama)).append("\" sheetId=\"$n\" r:id=\"rId$n\"/>")
            relBuku.append("<Relationship Id=\"rId$n\" Type=\"$REL_DOK/worksheet\" Target=\"worksheets/sheet$n.xml\"/>")
        }
        relBuku.append("<Relationship Id=\"rId${sheet.size + 1}\" Type=\"$REL_DOK/styles\" Target=\"styles.xml\"/></Relationships>")
        tipe.append("</Types>")
        val buku = XML + "<workbook xmlns=\"$NS\" xmlns:r=\"$REL_DOK\"><sheets>" + daftar + "</sheets></workbook>"
        val rel = XML + "<Relationships xmlns=\"$NS_REL\"><Relationship Id=\"rId1\" Type=\"$REL_DOK/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>"

        val bagian = ArrayList<Pair<String, String>>()
        bagian.add("[Content_Types].xml" to tipe.toString())
        bagian.add("_rels/.rels" to rel)
        bagian.add("xl/workbook.xml" to buku)
        bagian.add("xl/_rels/workbook.xml.rels" to relBuku.toString())
        bagian.add("xl/styles.xml" to STYLES)
        for ((i, s) in sheet.withIndex()) bagian.add("xl/worksheets/sheet${i + 1}.xml" to s.xml)

        val keluar = ByteArrayOutputStream()
        ZipOutputStream(keluar).use { z ->
            for ((nama, isi) in bagian) {
                z.putNextEntry(ZipEntry(nama))
                z.write(isi.toByteArray(Charsets.UTF_8))
                z.closeEntry()
            }
        }
        return keluar.toByteArray()
    }
}
