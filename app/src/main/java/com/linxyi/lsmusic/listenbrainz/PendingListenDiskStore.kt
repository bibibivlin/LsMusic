package com.linxyi.lsmusic.listenbrainz

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteDatabaseCorruptException
import android.os.ParcelFileDescriptor
import android.util.AtomicFile
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

internal interface PendingListenStorage {
    fun load(): List<PendingListen>
    fun save(records: List<PendingListen>)
    fun saveRecord(id: String, record: PendingListen?)
}

/**
 * Keep both the DB and its transaction files under the existing backup-excluded directory.
 * Each row uses the same lossless codec as the logical backup. Row order survives updates.
 */
internal class PendingListenDiskStore(context: Context) : PendingListenStorage {
    private val directory = File(context.filesDir, "listenbrainz")
    private val legacy = AtomicFile(File(directory, "pending-listens.json"))
    private val database = File(directory, "pending-listens.db")

    override fun load(): List<PendingListen> = transaction { db ->
        // A large embedded DIDL document can exceed Android's CursorWindow. Only select
        // small payloads directly and read larger blobs through a file descriptor.
        db.rawQuery(
            "SELECT rowid, CASE WHEN length(payload) <= 262144 THEN payload END FROM listens ORDER BY rowid",
            null,
        ).use { rows ->
            buildList {
                while (rows.moveToNext()) {
                    val bytes = if (rows.isNull(1)) db.largePayload(rows.getLong(0)) else rows.getBlob(1)
                    add(PendingListenJsonCodec.decode(bytes.toString(Charsets.UTF_8)).single())
                }
            }
        }
    }

    private fun SQLiteDatabase.largePayload(rowId: Long): ByteArray =
        compileStatement("SELECT payload FROM listens WHERE rowid = ?").use { statement ->
            statement.bindLong(1, rowId)
            val descriptor = checkNotNull(statement.simpleQueryForBlobFileDescriptor())
            ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { it.readBytes() }
        }

    override fun save(records: List<PendingListen>) {
        transaction(replace = true) { db ->
            db.delete("listens", null, null)
            records.forEach { db.insertOrThrow("listens", null, it.values()) }
        }
    }

    override fun saveRecord(id: String, record: PendingListen?) {
        transaction { db ->
            if (record == null) {
                db.delete("listens", "id = ?", arrayOf(id))
            } else {
                require(id == record.id)
                val values = record.values()
                if (db.update("listens", values, "id = ?", arrayOf(id)) == 0) {
                    db.insertOrThrow("listens", null, values)
                }
            }
        }
    }

    private fun PendingListen.values() = ContentValues().apply {
        put("id", id)
        put("payload", PendingListenJsonCodec.encode(listOf(this@values)).toByteArray(Charsets.UTF_8))
    }

    private fun <T> transaction(replace: Boolean = false, action: (SQLiteDatabase) -> T): T {
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Pending listen storage unavailable")
        val params = SQLiteDatabase.OpenParams.Builder()
            .addOpenFlags(SQLiteDatabase.CREATE_IF_NECESSARY)
            // Android's default handler deletes corrupt databases. Preserve the original for recovery.
            .setErrorHandler { throw SQLiteDatabaseCorruptException("Unable to read pending listens") }
            .build()
        val result = SQLiteDatabase.openDatabase(database, params).use { db ->
            db.beginTransaction()
            try {
                if (db.version == 0) {
                    db.execSQL("CREATE TABLE listens (id TEXT NOT NULL UNIQUE, payload BLOB NOT NULL)")
                    if (!replace) {
                        readLegacy().forEach { db.insertOrThrow("listens", null, it.values()) }
                    }
                    db.version = 1
                }
                check(db.version == 1) { "Unsupported pending listen database" }
                action(db).also { db.setTransactionSuccessful() }
            } finally {
                db.endTransaction()
            }
        }
        // The committed schema version is authoritative even if the process dies before cleanup.
        legacy.delete()
        return result
    }

    private fun readLegacy(): List<PendingListen> = try {
        legacy.openRead().bufferedReader().use { PendingListenJsonCodec.decode(it.readText()) }
    } catch (error: FileNotFoundException) {
        if (legacy.baseFile.exists() || File("${legacy.baseFile.path}.bak").exists()) throw error
        emptyList()
    }
}
