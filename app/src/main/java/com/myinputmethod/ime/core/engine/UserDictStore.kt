package com.myinputmethod.ime.core.engine

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlin.math.ln
import kotlin.math.pow

data class UserWordStats(
    val word: String,
    val pinyin: String,
    val hits: Int,
    val lastUsedAt: Long
)

/**
 * Tracks user frequency learning, custom user phrases, and long-press hidden/demoted words.
 *
 * Uses gradual logarithmic promotion + 14-day recency half-life decay so:
 * - A single accidental tap will NOT hijack candidate #1 over high-frequency words, and naturally decays away.
 * - Words genuinely used repeatedly (3-5+ times) smoothly rise to top positions and stay responsive.
 */
interface UserDictStore {
    fun getUserWords(pinyinKey: String): List<UserWordStats>
    fun getStats(word: String, pinyinKey: String): UserWordStats?
    fun isHidden(word: String, pinyinKey: String): Boolean
    fun recordCommit(word: String, pinyinKey: String, nowMs: Long = System.currentTimeMillis())
    fun hideOrDelete(word: String, pinyinKey: String)

    /**
     * Computes a smooth log-scale ranking bonus compatible with ln(dictFreq + 1).
     *
     * Calibration:
     * - 1 hit (fresh):  +1.84 (~6x freq multiplier: nudges close words up, never lets a rare typo beat a top word)
     * - 2 hits (fresh): +2.86
     * - 4 hits (fresh): +4.13 (promotes a medium-freq word like 形辅 above 幸福)
     * - 10+ hits:       +6.0..+10.0 (capped smoothly so no single word breaks scoring)
     * - 14 days idle:   decays gently via 0.35 + 0.65 * 0.5^(days/14)
     */
    fun computeLogBonus(
        word: String,
        pinyinKey: String,
        nowMs: Long = System.currentTimeMillis()
    ): Double {
        val stats = getStats(word, pinyinKey) ?: return 0.0
        if (stats.hits <= 0) return 0.0
        val daysIdle = ((nowMs - stats.lastUsedAt).coerceAtLeast(0L)) / MILLIS_PER_DAY
        val decay = 0.5.pow(daysIdle / HALF_LIFE_DAYS)
        val effectiveHits = stats.hits * (0.35 + 0.65 * decay)
        return (2.4 * ln(1.0 + effectiveHits * 1.15)).coerceAtMost(MAX_LOG_BONUS)
    }

    companion object {
        private const val MILLIS_PER_DAY = 86_400_000.0
        private const val HALF_LIFE_DAYS = 14.0
        private const val MAX_LOG_BONUS = 10.5
        /** Virtual base frequency for brand-new user-composed phrases not found in the static dictionary. */
        const val CUSTOM_PHRASE_BASE_FREQ = 260
    }
}

class InMemoryUserDictStore : UserDictStore {
    private val entries = hashMapOf<Pair<String, String>, UserWordStats>()
    private val hidden = hashSetOf<Pair<String, String>>()
    private val byPinyin = hashMapOf<String, LinkedHashMap<String, UserWordStats>>()

    override fun getUserWords(pinyinKey: String): List<UserWordStats> {
        return byPinyin[pinyinKey]
            ?.values
            ?.filter { !isHidden(it.word, pinyinKey) }
            ?.sortedByDescending { it.hits }
            .orEmpty()
    }

    override fun getStats(word: String, pinyinKey: String): UserWordStats? =
        entries[word to pinyinKey]

    override fun isHidden(word: String, pinyinKey: String): Boolean =
        (word to pinyinKey) in hidden

    override fun recordCommit(word: String, pinyinKey: String, nowMs: Long) {
        if (word.isEmpty() || pinyinKey.isEmpty()) return
        val key = word to pinyinKey
        hidden.remove(key)
        val prev = entries[key]
        val next = UserWordStats(
            word = word,
            pinyin = pinyinKey,
            hits = (prev?.hits ?: 0) + 1,
            lastUsedAt = nowMs
        )
        entries[key] = next
        byPinyin.getOrPut(pinyinKey) { linkedMapOf() }[word] = next
    }

    override fun hideOrDelete(word: String, pinyinKey: String) {
        val key = word to pinyinKey
        entries.remove(key)
        byPinyin[pinyinKey]?.remove(word)
        hidden.add(key)
    }

    fun restoreEntry(stats: UserWordStats) {
        val key = stats.word to stats.pinyin
        entries[key] = stats
        byPinyin.getOrPut(stats.pinyin) { linkedMapOf() }[stats.word] = stats
    }
}

class SqliteUserDictStore(context: Context) :
    SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION), UserDictStore {

    // Small hot cache mirrored with SQLite so keystroke lookup stays zero-I/O on main thread
    private val cache = InMemoryUserDictStore()

    init {
        preloadCache()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS user_words (
                word TEXT NOT NULL,
                pinyin TEXT NOT NULL,
                hits INTEGER NOT NULL DEFAULT 1,
                hidden INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (word, pinyin)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_user_words_pinyin ON user_words(pinyin)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    private fun preloadCache() {
        runCatching {
            readableDatabase.rawQuery(
                "SELECT word, pinyin, hits, hidden, updated_at FROM user_words",
                null
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val word = cursor.getString(0)
                    val pinyin = cursor.getString(1)
                    val hits = cursor.getInt(2)
                    val hidden = cursor.getInt(3) != 0
                    val updatedAt = cursor.getLong(4)
                    if (hidden) {
                        cache.hideOrDelete(word, pinyin)
                    } else if (hits > 0) {
                        cache.restoreEntry(UserWordStats(word, pinyin, hits, updatedAt))
                    }
                }
            }
        }
    }

    override fun getUserWords(pinyinKey: String): List<UserWordStats> = cache.getUserWords(pinyinKey)

    override fun getStats(word: String, pinyinKey: String): UserWordStats? = cache.getStats(word, pinyinKey)

    override fun isHidden(word: String, pinyinKey: String): Boolean = cache.isHidden(word, pinyinKey)

    override fun recordCommit(word: String, pinyinKey: String, nowMs: Long) {
        if (word.isEmpty() || pinyinKey.isEmpty()) return
        cache.recordCommit(word, pinyinKey, nowMs)
        val updated = cache.getStats(word, pinyinKey) ?: return
        runCatching {
            val cv = ContentValues().apply {
                put("word", word)
                put("pinyin", pinyinKey)
                put("hits", updated.hits)
                put("hidden", 0)
                put("updated_at", nowMs)
            }
            writableDatabase.insertWithOnConflict(
                "user_words",
                null,
                cv,
                SQLiteDatabase.CONFLICT_REPLACE
            )
        }
    }

    override fun hideOrDelete(word: String, pinyinKey: String) {
        cache.hideOrDelete(word, pinyinKey)
        runCatching {
            val cv = ContentValues().apply {
                put("word", word)
                put("pinyin", pinyinKey)
                put("hits", 0)
                put("hidden", 1)
                put("updated_at", System.currentTimeMillis())
            }
            writableDatabase.insertWithOnConflict(
                "user_words",
                null,
                cv,
                SQLiteDatabase.CONFLICT_REPLACE
            )
        }
    }

    companion object {
        private const val DB_NAME = "user_dict.db"
        private const val DB_VERSION = 1
    }
}
