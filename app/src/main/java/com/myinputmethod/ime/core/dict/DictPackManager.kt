package com.myinputmethod.ime.core.dict

import android.content.Context
import android.net.Uri
import com.myinputmethod.ime.core.engine.ExtraDictStore
import com.myinputmethod.ime.core.engine.InstalledExtraPack
import com.myinputmethod.ime.core.engine.WordEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

enum class DictCategory(val title: String) {
    EXPANSION("大词库扩展"),
    SPECIALTY("分类专业词库")
}

data class DictPackInfo(
    val id: String,
    val name: String,
    val description: String,
    val category: DictCategory,
    val remotePath: String,
    /** Exact raw remote file size in bytes. */
    val remoteSizeBytes: Long
)

data class DictPreviewData(
    val title: String,
    val subtitle: String,
    val entries: List<WordEntry>,
    val totalCount: Int? = null,
    val isRemoteSample: Boolean = false
)

/**
 * Memory-safe dictionary pack manager (O(1) Java heap usage during download, parse, and preview).
 *
 * Key anti-OOM / anti-jank design:
 * 1. Network downloads stream straight to a temporary disk file (never buffered in RAM) in parallel.
 * 2. Zero-Regex hand-written line parser streams directly into [ExtraDictStore] SQLite batched inserts.
 * 3. Uninstalling a pack deletes from SQLite immediately without blocking active network downloads.
 */
object DictPackManager {

    private const val REPO_OWNER = "gaboolic"
    private const val REPO_NAME = "rime-shuangpin-fuzhuma"
    private const val REPO_BRANCH = "main"
    private const val JSDELIVR_MAX_BYTES = 19_000_000L

    val CATALOG: List<DictPackInfo> = listOf(
        DictPackInfo(
            id = "ext",
            name = "雾凇扩展大词库",
            description = "补充数万条常用现代词汇、口语短语与新词",
            category = DictCategory.EXPANSION,
            remotePath = "cn_dicts/ext.dict.yaml",
            remoteSizeBytes = 34_187_871L
        ),
        DictPackInfo(
            id = "tencent_core",
            name = "腾讯高频扩展词库",
            description = "基于腾讯词向量提炼的高频常用词与网络表达",
            category = DictCategory.EXPANSION,
            remotePath = "cn_dicts_common/tencent_core.dict.yaml",
            remoteSizeBytes = 392_538L
        ),
        DictPackInfo(
            id = "cell_computer",
            name = "计算机与编程",
            description = "软件工程、硬件、网络与互联网科技词汇",
            category = DictCategory.SPECIALTY,
            remotePath = "cn_dicts_cell/computer.dict.yaml",
            remoteSizeBytes = 3_960L
        ),
        DictPackInfo(
            id = "cell_idiom",
            name = "成语俗语大全",
            description = "高频成语、四字短语与经典俗语",
            category = DictCategory.SPECIALTY,
            remotePath = "cn_dicts_common/chengyu.dict.yaml",
            remoteSizeBytes = 236_230L
        ),
        DictPackInfo(
            id = "cell_game",
            name = "游戏与二次元",
            description = "热门游戏、角色名与玩家常用语",
            category = DictCategory.SPECIALTY,
            remotePath = "cn_dicts_cell/game.dict.yaml",
            remoteSizeBytes = 24_702_675L
        ),
        DictPackInfo(
            id = "cell_food",
            name = "美食与生活",
            description = "各地菜名、食材、饮品与生活词汇",
            category = DictCategory.SPECIALTY,
            remotePath = "cn_dicts_cell/food.dict.yaml",
            remoteSizeBytes = 19_865_365L
        ),
        DictPackInfo(
            id = "cell_place",
            name = "中国地名与地理",
            description = "省市区县、名胜景点与常见地名",
            category = DictCategory.SPECIALTY,
            remotePath = "cn_dicts_cell/place.dict.yaml",
            remoteSizeBytes = 788_997L
        ),
        DictPackInfo(
            id = "cell_medication",
            name = "医学与健康",
            description = "常见症状、药品、医学与健康词汇",
            category = DictCategory.SPECIALTY,
            remotePath = "cn_dicts_cell/medication.dict.yaml",
            remoteSizeBytes = 24_918_821L
        ),
        DictPackInfo(
            id = "cell_literature",
            name = "文学与诗词",
            description = "名著书名、诗词名句与人文表达",
            category = DictCategory.SPECIALTY,
            remotePath = "cn_dicts_cell/literature.dict.yaml",
            remoteSizeBytes = 6_439_064L
        ),
        DictPackInfo(
            id = "cell_shulihua",
            name = "数理化科技",
            description = "数学、物理、化学与理工专业术语",
            category = DictCategory.SPECIALTY,
            remotePath = "cn_dicts_cell/shulihua.dict.yaml",
            remoteSizeBytes = 5_992_569L
        ),
        DictPackInfo(
            id = "cell_history",
            name = "历史人文",
            description = "历史朝代、人物与经典事件词汇",
            category = DictCategory.SPECIALTY,
            remotePath = "cn_dicts_cell/history.dict.yaml",
            remoteSizeBytes = 1_974_735L
        ),
        DictPackInfo(
            id = "cell_sport",
            name = "体育与运动",
            description = "球类赛事、健身与运动词汇",
            category = DictCategory.SPECIALTY,
            remotePath = "cn_dicts_cell/sport.dict.yaml",
            remoteSizeBytes = 2_067_276L
        )
    )

    fun formatBytes(bytes: Long): String {
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
            else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        }
    }

    suspend fun listInstalledPacks(context: Context): List<InstalledExtraPack> =
        withContext(Dispatchers.IO) {
            ExtraDictStore.getInstance(context).listInstalledPacks()
        }

    suspend fun removePack(context: Context, packId: String): Boolean =
        withContext(Dispatchers.IO) {
            ExtraDictStore.getInstance(context).removePack(packId)
        }

    suspend fun previewInstalledPack(
        context: Context,
        packId: String,
        fallbackTitle: String,
        sampleLimit: Int = 150
    ): Result<DictPreviewData> = withContext(Dispatchers.IO) {
        runCatching {
            val (pack, entries) = ExtraDictStore.getInstance(context).previewPack(packId, sampleLimit)
            if (pack == null) error("本地词库记录不存在")
            DictPreviewData(
                title = pack.displayName.ifBlank { fallbackTitle },
                subtitle = "已安装 · 共 ${pack.entryCount} 条词条 · 磁盘索引约 ${formatBytes(pack.approxSizeBytes)}",
                entries = entries,
                totalCount = pack.entryCount,
                isRemoteSample = false
            )
        }
    }

    /**
     * Lightweight remote preview: fetches only the first ~96 KB (HTTP Range) and parses <=80 entries
     * with zero Regex and tiny bounded RAM.
     */
    suspend fun previewRemotePack(
        pack: DictPackInfo,
        sampleLimit: Int = 80
    ): Result<DictPreviewData> = withContext(Dispatchers.IO) {
        val urls = buildCandidateUrls(pack)
        var lastError: Throwable? = null

        for (urlStr in urls) {
            try {
                val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10_000
                    readTimeout = 15_000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "MyInputMethod-Android/0.2")
                    setRequestProperty("Range", "bytes=0-98303")
                }
                try {
                    val code = conn.responseCode
                    if (code !in 200..299) {
                        lastError = IllegalStateException("HTTP $code")
                        continue
                    }
                    val samples = ArrayList<WordEntry>(sampleLimit)
                    conn.inputStream.use { stream ->
                        streamParseRimeDict(stream, maxEntries = sampleLimit) { w, py, f ->
                            samples.add(WordEntry(w, py, f))
                        }
                    }
                    if (samples.isNotEmpty()) {
                        return@withContext Result.success(
                            DictPreviewData(
                                title = pack.name,
                                subtitle = "远端样本预览（前 ${samples.size} 条）· 原包 ${formatBytes(pack.remoteSizeBytes)}",
                                entries = samples,
                                totalCount = null,
                                isRemoteSample = true
                            )
                        )
                    } else {
                        lastError = IllegalStateException("未解析到预览词条")
                    }
                } finally {
                    conn.disconnect()
                }
            } catch (e: Throwable) {
                lastError = e
            }
        }
        Result.failure(lastError ?: IllegalStateException("预览加载失败，请检查网络"))
    }

    /**
     * Step 1 (fully parallel across packs): stream HTTP response directly to a temp cache file (16KB buffer).
     * Step 2 (serialized via ExtraDictStore mutex): stream-parse temp file line-by-line into SQLite with O(1) RAM.
     */
    suspend fun downloadAndInstallPack(
        context: Context,
        pack: DictPackInfo,
        onStageChange: ((String) -> Unit)? = null
    ): Result<Int> = withContext(Dispatchers.IO) {
        val urls = buildCandidateUrls(pack)
        val tempFile = File(context.cacheDir, "dict_dl_${pack.id}_${System.nanoTime()}.tmp")
        var lastError: Throwable? = null

        try {
            var downloadedBytes = -1L
            onStageChange?.invoke("下载中…")
            for (urlStr in urls) {
                try {
                    val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 12_000
                        readTimeout = 45_000
                        instanceFollowRedirects = true
                        setRequestProperty("User-Agent", "MyInputMethod-Android/0.2")
                    }
                    try {
                        val code = conn.responseCode
                        if (code !in 200..299) {
                            lastError = IllegalStateException("HTTP $code")
                            continue
                        }
                        downloadedBytes = copyStreamToFile(conn.inputStream, tempFile)
                        if (downloadedBytes > 0) break
                    } finally {
                        conn.disconnect()
                    }
                } catch (e: Throwable) {
                    lastError = e
                }
            }

            if (downloadedBytes <= 0L) {
                return@withContext Result.failure(lastError ?: IllegalStateException("下载失败，请检查网络"))
            }

            onStageChange?.invoke("写入索引…")
            val store = ExtraDictStore.getInstance(context)
            val inserted = store.replacePackStreaming(
                packId = pack.id,
                displayName = pack.name,
                isCustomImport = false,
                sourceBytes = downloadedBytes
            ) { emit ->
                BufferedInputStream(FileInputStream(tempFile), 32 * 1024).use { bis ->
                    streamParseRimeDict(bis, maxEntries = Int.MAX_VALUE, emit = emit)
                }
            }
            if (inserted <= 0) {
                Result.failure(IllegalStateException("词库内容为空"))
            } else {
                Result.success(inserted)
            }
        } catch (e: Throwable) {
            Result.failure(e)
        } finally {
            tempFile.delete()
        }
    }

    /**
     * Imports any local Rime `.dict.yaml` (including Wanxiang / Rime-Ice / Moqi dicts) or TSV `.txt`
     * with O(1) memory streaming straight into [ExtraDictStore].
     */
    suspend fun importLocalDictUri(
        context: Context,
        uri: Uri,
        displayName: String
    ): Result<Pair<String, Int>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanBase = displayName.substringBeforeLast('.').ifBlank { "local_dict" }
            val safeId = "local_" + buildString {
                for (c in cleanBase) {
                    if (c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c == '_' || c == '-' || c.code in 0x4E00..0x9FFF) {
                        append(c)
                    } else {
                        append('_')
                    }
                    if (length >= 24) break
                }
            }.ifBlank { System.currentTimeMillis().toString() }

            val store = ExtraDictStore.getInstance(context)
            val inserted = store.replacePackStreaming(
                packId = safeId,
                displayName = cleanBase,
                isCustomImport = true,
                sourceBytes = 0L
            ) { emit ->
                val rawStream = context.contentResolver.openInputStream(uri) ?: error("无法读取所选文件")
                BufferedInputStream(rawStream, 32 * 1024).use { bis ->
                    streamParseRimeDict(bis, maxEntries = Int.MAX_VALUE, emit = emit)
                }
            }
            if (inserted <= 0) {
                error("未解析到有效词条（需要 Rime .dict.yaml 或 词条\\t拼音\\t权重 格式）")
            }
            safeId to inserted
        }
    }

    private fun copyStreamToFile(input: InputStream, target: File): Long {
        val buf = ByteArray(16 * 1024)
        var total = 0L
        BufferedOutputStream(FileOutputStream(target), 32 * 1024).use { out ->
            input.use { src ->
                while (true) {
                    val read = src.read(buf)
                    if (read <= 0) break
                    out.write(buf, 0, read)
                    total += read
                }
            }
        }
        return total
    }

    private fun buildCandidateUrls(pack: DictPackInfo): List<String> {
        val rawUrl = "https://raw.githubusercontent.com/$REPO_OWNER/$REPO_NAME/$REPO_BRANCH/${pack.remotePath}"
        val jsdelivrUrl = "https://cdn.jsdelivr.net/gh/$REPO_OWNER/$REPO_NAME@$REPO_BRANCH/${pack.remotePath}"
        val ghProxyUrl = "https://ghfast.top/$rawUrl"
        return if (pack.remoteSizeBytes <= JSDELIVR_MAX_BYTES) {
            listOf(jsdelivrUrl, rawUrl, ghProxyUrl)
        } else {
            listOf(rawUrl, ghProxyUrl)
        }
    }

    /**
     * Zero-Regex, O(1)-memory streaming parser for Rime `.dict.yaml` (plain or aux-annotated) and TSV files.
     * Reuses a single [StringBuilder] across hundreds of thousands of lines to avoid GC pauses!
     */
    internal fun streamParseRimeDict(
        inputStream: InputStream,
        maxEntries: Int = Int.MAX_VALUE,
        emit: (word: String, pinyin: String, freq: Int) -> Unit
    ) {
        var sawYamlStart = false
        var passedYamlEnd = false
        var emitted = 0
        val pyBuilder = StringBuilder(64)

        BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8), 32 * 1024).use { br ->
            var line: String? = null
            while (emitted < maxEntries && br.readLine().also { line = it } != null) {
                val raw = line ?: continue
                val rawLen = raw.length
                if (rawLen == 0) continue

                if (!passedYamlEnd) {
                    if (raw == "---") {
                        sawYamlStart = true
                        continue
                    }
                    if (raw == "...") {
                        passedYamlEnd = true
                        continue
                    }
                    if (sawYamlStart) continue
                }
                if (raw[0] == '#') continue

                val tab1 = raw.indexOf('\t')
                if (tab1 <= 0) continue
                val tab2 = raw.indexOf('\t', tab1 + 1)

                val word = raw.substring(0, tab1).trim()
                val wordLen = word.length
                if (wordLen < 2 || wordLen > 8) continue

                // Fast ASCII/CJK check without lambda allocations
                var allCjk = true
                for (i in 0 until wordLen) {
                    val code = word[i].code
                    if (code < 0x4E00 || code > 0x9FFF) {
                        allCjk = false
                        break
                    }
                }
                if (!allCjk) continue

                val pyEnd = if (tab2 >= 0) tab2 else rawLen
                if (!extractCleanPinyin(raw, tab1 + 1, pyEnd, wordLen, pyBuilder)) continue

                val freq = if (tab2 >= 0 && tab2 + 1 < rawLen) {
                    parsePositiveInt(raw, tab2 + 1, rawLen, fallback = 50)
                } else {
                    50
                }

                emit(word, pyBuilder.toString(), freq)
                emitted++
            }
        }
    }

    /**
     * Parses space-separated Rime pinyin tokens (stripping `;aux...` annotations) into [out]
     * with ZERO intermediate String/Regex/List allocations.
     */
    private fun extractCleanPinyin(
        src: String,
        start: Int,
        end: Int,
        expectedSyllables: Int,
        out: StringBuilder
    ): Boolean {
        out.setLength(0)
        var i = start
        var count = 0

        while (i < end) {
            while (i < end && src[i] <= ' ') i++
            if (i >= end) break
            val tokStart = i
            while (i < end && src[i] > ' ') i++
            val tokEnd = i

            // Stop at ';' if this token carries Moqi/ZRM aux suffixes
            var pyEnd = tokStart
            while (pyEnd < tokEnd && src[pyEnd] != ';') pyEnd++
            val pyLen = pyEnd - tokStart
            if (pyLen <= 0 || pyLen > 6) return false
            if (pyLen == 2 && src[tokStart] == 'x' && src[tokStart + 1] == 'x') return false

            if (count > 0) out.append(' ')
            for (k in tokStart until pyEnd) {
                val ch = src[k].lowercaseChar()
                if (ch < 'a' || ch > 'z') return false
                out.append(ch)
            }
            count++
            if (count > expectedSyllables) return false
        }
        return count == expectedSyllables
    }

    private fun parsePositiveInt(src: String, start: Int, end: Int, fallback: Int): Int {
        var i = start
        while (i < end && src[i] <= ' ') i++
        var value = 0
        var digits = 0
        while (i < end) {
            val ch = src[i]
            if (ch in '0'..'9') {
                value = value * 10 + (ch - '0')
                digits++
                if (digits > 9) break
            } else {
                break
            }
            i++
        }
        return if (digits > 0 && value > 0) value else fallback
    }
}
