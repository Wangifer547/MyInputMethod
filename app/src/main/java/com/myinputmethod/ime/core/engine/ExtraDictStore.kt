package com.myinputmethod.ime.core.engine

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.LruCache
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

data class InstalledExtraPack(
    val id: String,
    val displayName: String,
    val entryCount: Int,
    val approxSizeBytes: Long,
    val isCustomImport: Boolean
)

/**
 * On-disk B-tree indexed SQLite store for optional downloaded & imported extra dictionaries.
 *
 * Why SQLite instead of in-memory HashMap:
 * - Android IME processes have a 256 MB Java heap limit.
 * - Loading 500k–1M+ expansion words (ext, game, medication, food, wanxiang) into Java heap
 *   causes GC thrashing and OutOfMemoryError crashes.
 * - Storing extra packs in WAL-mode SQLite indexed by `pinyin` uses <2 MB RAM regardless of how
 *   many packs are installed, with <0.5ms indexed queries backed by a small bounded LRU cache.
 */
class ExtraDictStore(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    private val queryCache = LruCache<String, List<WordEntry>>(QUERY_CACHE_SIZE)

    init {
        // Auto-clean legacy OOM-inducing .dat files left by earlier versions
        cleanupLegacyDatFiles(context.applicationContext)
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.enableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS extra_packs (
                pack_id TEXT PRIMARY KEY,
                display_name TEXT NOT NULL,
                entry_count INTEGER NOT NULL,
                size_bytes INTEGER NOT NULL,
                is_custom INTEGER NOT NULL DEFAULT 0,
                installed_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS extra_words (
                pack_id TEXT NOT NULL,
                word TEXT NOT NULL,
                pinyin TEXT NOT NULL,
                freq INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_extra_words_pinyin ON extra_words(pinyin)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_extra_words_pack ON extra_words(pack_id)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun clearQueryCache() {
        queryCache.evictAll()
    }

    fun getWords(pinyinKey: String): List<WordEntry> {
        queryCache.get(pinyinKey)?.let { return it }
        val result = runCatching {
            val map = LinkedHashMap<String, Int>(8)
            readableDatabase.rawQuery(
                "SELECT word, freq FROM extra_words WHERE pinyin = ? ORDER BY freq DESC LIMIT 24",
                arrayOf(pinyinKey)
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val word = cursor.getString(0)
                    val freq = cursor.getInt(1)
                    val prev = map[word]
                    if (prev == null || freq > prev) {
                        map[word] = freq
                    }
                }
            }
            if (map.isEmpty()) {
                emptyList()
            } else {
                map.entries.map { (w, f) -> WordEntry(w, pinyinKey, f) }
            }
        }.getOrElse { emptyList() }
        queryCache.put(pinyinKey, result)
        return result
    }

    fun listInstalledPacks(): List<InstalledExtraPack> {
        return runCatching {
            val out = ArrayList<InstalledExtraPack>()
            readableDatabase.rawQuery(
                "SELECT pack_id, display_name, entry_count, size_bytes, is_custom FROM extra_packs ORDER BY installed_at DESC",
                null
            ).use { c ->
                while (c.moveToNext()) {
                    out.add(
                        InstalledExtraPack(
                            id = c.getString(0),
                            displayName = c.getString(1),
                            entryCount = c.getInt(2),
                            approxSizeBytes = c.getLong(3),
                            isCustomImport = c.getInt(4) != 0
                        )
                    )
                }
            }
            out
        }.getOrElse { emptyList() }
    }

    fun previewPack(packId: String, limit: Int = 150): Pair<InstalledExtraPack?, List<WordEntry>> {
        val pack = listInstalledPacks().firstOrNull { it.id == packId } ?: return null to emptyList()
        val entries = runCatching {
            val out = ArrayList<WordEntry>(limit)
            readableDatabase.rawQuery(
                "SELECT word, pinyin, freq FROM extra_words WHERE pack_id = ? ORDER BY freq DESC LIMIT ?",
                arrayOf(packId, limit.toString())
            ).use { c ->
                while (c.moveToNext()) {
                    out.add(WordEntry(c.getString(0), c.getString(1), c.getInt(2)))
                }
            }
            out
        }.getOrElse { emptyList() }
        return pack to entries
    }

    /**
     * Streams parsed entries into SQLite in batched transactions with O(1) Java heap usage.
     * Serialized via [writeMutex] so parallel downloads never trigger SQLITE_BUSY.
     */
    suspend fun replacePackStreaming(
        packId: String,
        displayName: String,
        isCustomImport: Boolean,
        sourceBytes: Long,
        producer: (emit: (word: String, pinyin: String, freq: Int) -> Unit) -> Unit
    ): Int = writeMutex.withLock {
        val db = writableDatabase
        db.execSQL("PRAGMA synchronous = NORMAL")

        // Delete any older rows for this pack first
        db.beginTransactionNonExclusive()
        try {
            db.delete("extra_words", "pack_id = ?", arrayOf(packId))
            db.delete("extra_packs", "pack_id = ?", arrayOf(packId))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }

        val insertStmt = db.compileStatement(
            "INSERT INTO extra_words (pack_id, word, pinyin, freq) VALUES (?, ?, ?, ?)"
        )
        var totalInserted = 0
        var batchCount = 0
        var txActive = false

        fun beginBatch() {
            db.beginTransactionNonExclusive()
            txActive = true
            batchCount = 0
        }

        fun commitBatch() {
            if (txActive) {
                db.setTransactionSuccessful()
                db.endTransaction()
                txActive = false
            }
        }

        try {
            beginBatch()
            producer { word, pinyin, freq ->
                insertStmt.clearBindings()
                insertStmt.bindString(1, packId)
                insertStmt.bindString(2, word)
                insertStmt.bindString(3, pinyin)
                insertStmt.bindLong(4, freq.toLong())
                insertStmt.executeInsert()
                totalInserted++
                batchCount++
                if (batchCount >= BATCH_SIZE) {
                    commitBatch()
                    beginBatch()
                }
            }
            if (totalInserted > 0) {
                val cv = ContentValues().apply {
                    put("pack_id", packId)
                    put("display_name", displayName)
                    put("entry_count", totalInserted)
                    // Approximate indexed storage footprint (~64 bytes/row on disk)
                    put("size_bytes", (totalInserted.toLong() * 64L).coerceAtLeast(sourceBytes.coerceAtMost(4096L)))
                    put("is_custom", if (isCustomImport) 1 else 0)
                    put("installed_at", System.currentTimeMillis())
                }
                db.insertWithOnConflict("extra_packs", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }
            commitBatch()
        } catch (t: Throwable) {
            if (txActive) {
                runCatching { db.endTransaction() }
            }
            // Roll back partial pack on error so DB stays clean
            runCatching {
                db.delete("extra_words", "pack_id = ?", arrayOf(packId))
                db.delete("extra_packs", "pack_id = ?", arrayOf(packId))
            }
            throw t
        } finally {
            insertStmt.close()
            queryCache.evictAll()
        }

        totalInserted
    }

    suspend fun removePack(packId: String): Boolean = writeMutex.withLock {
        val db = writableDatabase
        db.beginTransactionNonExclusive()
        var deleted = false
        try {
            db.delete("extra_words", "pack_id = ?", arrayOf(packId))
            deleted = db.delete("extra_packs", "pack_id = ?", arrayOf(packId)) > 0
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
            queryCache.evictAll()
        }
        deleted
    }

    private fun cleanupLegacyDatFiles(context: Context) {
        runCatching {
            val legacyDir = File(context.filesDir, "extra_dicts")
            if (legacyDir.exists() && legacyDir.isDirectory) {
                legacyDir.listFiles()?.forEach { it.delete() }
            }
        }
    }

    companion object {
        private const val DB_NAME = "extra_dicts.db"
        private const val DB_VERSION = 1
        private const val BATCH_SIZE = 4000
        private const val QUERY_CACHE_SIZE = 2048

        @Volatile
        private var instance: ExtraDictStore? = null

        private val writeMutex = Mutex()

        fun getInstance(context: Context): ExtraDictStore {
            return instance ?: synchronized(this) {
                instance ?: ExtraDictStore(context.applicationContext).also { instance = it }
            }
        }
    }
}
