package com.shamoil.fairsplit.media

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.io.InputStream
import java.security.MessageDigest

/**
 * Photos and voice notes kept on this phone. Files live in app storage (files/media),
 * and a small SQLite table indexes them. Nothing here goes to the cloud.
 */
class LocalMedia(private val context: Context) :
    SQLiteOpenHelper(context, "media.db", null, 1) {

    private val dir = File(context.filesDir, "media").apply { mkdirs() }
    private val _available = MutableStateFlow<Set<String>>(emptySet())
    val available: StateFlow<Set<String>> = _available

    init { refresh() }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE media (id TEXT PRIMARY KEY, kind TEXT, sha TEXT, size INTEGER, name TEXT, createdAt INTEGER)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    private fun refresh() {
        val ids = mutableSetOf<String>()
        readableDatabase.rawQuery("SELECT id, name FROM media", null).use { c ->
            while (c.moveToNext()) if (File(dir, c.getString(1)).exists()) ids += c.getString(0)
        }
        _available.value = ids
    }

    fun has(id: String) = id in _available.value

    fun file(id: String): File? {
        readableDatabase.rawQuery("SELECT name FROM media WHERE id = ?", arrayOf(id)).use { c ->
            if (c.moveToFirst()) return File(dir, c.getString(0)).takeIf { it.exists() }
        }
        return null
    }

    /** Moves [source] into storage under [id]. Returns false if the hash doesn't match. */
    @Synchronized
    fun put(id: String, kind: String, source: File, expectedSha: String? = null): Boolean {
        val sha = sha256(source)
        if (expectedSha != null && expectedSha.isNotEmpty() && sha != expectedSha) {
            source.delete()
            return false
        }
        val ext = if (kind == MediaKindExt.VOICE) "m4a" else "webp"
        val name = "$id.$ext"
        val target = File(dir, name)
        if (!source.renameTo(target)) {
            source.copyTo(target, overwrite = true)
            source.delete()
        }
        writableDatabase.insertWithOnConflict(
            "media", null,
            ContentValues().apply {
                put("id", id); put("kind", kind); put("sha", sha); put("size", target.length())
                put("name", name); put("createdAt", System.currentTimeMillis())
            },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
        _available.value = _available.value + id
        return true
    }

    /** Deletes the file but keeps nothing else; the thumbnail in Firestore still shows. */
    fun remove(id: String) {
        file(id)?.delete()
        writableDatabase.delete("media", "id = ?", arrayOf(id))
        _available.value = _available.value - id
    }

    /** Removes every stored file and the index (used when deleting the account). */
    @Synchronized
    fun clearAll() {
        dir.listFiles()?.forEach { it.delete() }
        writableDatabase.delete("media", null, null)
        _available.value = emptySet()
    }

    fun totalBytes(): Long = dir.listFiles()?.sumOf { it.length() } ?: 0L

    fun tempFile(suffix: String): File = File.createTempFile("tmp", suffix, context.cacheDir)

    companion object {
        fun sha256(file: File): String = file.inputStream().use { sha256(it) }

        fun sha256(input: InputStream): String {
            val md = MessageDigest.getInstance("SHA-256")
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
            return md.digest().joinToString("") { "%02x".format(it) }
        }
    }
}

object MediaKindExt {
    const val VOICE = "VOICE"
}
