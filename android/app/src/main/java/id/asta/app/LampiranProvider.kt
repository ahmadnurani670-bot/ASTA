package id.asta.app

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.FileNotFoundException

/**
 * Memberi aplikasi lain akses baca sementara ke dokumen lampiran acara, supaya bisa dibuka dengan aplikasi pembaca pilihan
 * pengguna. Tidak diekspor: hanya yang menerima izin URI dari Asta yang bisa membaca, dan hanya untuk berkas lampiran.
 */
class LampiranProvider : ContentProvider() {
    companion object {
        const val OTORITAS = "id.asta.app.lampiran"
    }

    override fun onCreate(): Boolean = true

    private fun idDari(uri: Uri): String? = uri.pathSegments.singleOrNull()

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        if (mode != "r") throw SecurityException("Lampiran hanya bisa dibaca.")
        val c = context ?: throw FileNotFoundException()
        val id = idDari(uri) ?: throw FileNotFoundException()
        val f = GudangAcara.fileLampiran(c, id)
        if (f == null || !f.exists()) throw FileNotFoundException()
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? {
        val c = context ?: return null
        val id = idDari(uri) ?: return null
        val l = GudangAcara.cariLampiran(c, id) ?: return null
        val ukuran = GudangAcara.fileLampiran(c, id)?.length() ?: l.ukuran
        val kolom: Array<String> = if (projection == null) arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        else Array(projection.size) { i -> projection[i] }
        val baris = arrayOfNulls<Any>(kolom.size)
        for ((i, k) in kolom.withIndex()) {
            baris[i] = when (k) {
                OpenableColumns.DISPLAY_NAME -> l.judul
                OpenableColumns.SIZE -> ukuran
                else -> null
            }
        }
        val cur = MatrixCursor(kolom)
        cur.addRow(baris)
        return cur
    }

    override fun getType(uri: Uri): String? {
        val c = context ?: return null
        val id = idDari(uri) ?: return null
        return GudangAcara.cariLampiran(c, id)?.mime?.ifEmpty { null }
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
