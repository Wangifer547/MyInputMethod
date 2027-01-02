package com.myinputmethod.ime.core.dict

import android.content.Context
import android.net.Uri
import com.myinputmethod.ime.ime.model.SymbolCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

enum class SymbolPackGroup(val title: String) {
    SPECIAL_SYMBOLS("符号、音标与颜文字"),
    LANGUAGES("民族与外语字符"),
    EMOJI_EXT("Emoji 分类扩展包")
}

data class SymbolPackInfo(
    val id: String,
    val name: String,
    val description: String,
    val group: SymbolPackGroup,
    val remotePath: String,
    val remoteSizeBytes: Long
)

data class InstalledSymbolPack(
    val id: String,
    val title: String,
    val itemCount: Int,
    val sizeBytes: Long,
    val isCustomImport: Boolean = false
)

/**
 * Lightweight, fully async on-demand manager for 16 Symbol, Script, Phonetic & Emoji extension packs.
 *
 * Anti-OOM / anti-jank guarantees:
 * - Each JSON pack is 0.4–1.2 KB on disk (`filesDir/symbol_packs/<id>.json`).
 * - All network and disk operations strictly run on [Dispatchers.IO].
 * - Atomic temp-file write prevents corrupt reads during concurrent downloads or uninstalls.
 */
object SymbolPackManager {

    private const val REPO_OWNER = "Wangifer547"
    private const val REPO_NAME = "MyInputMethod"
    private const val REPO_BRANCH = "main"
    private const val DIR_NAME = "symbol_packs"

    private val json = Json { ignoreUnknownKeys = true }

    val CATALOG: List<SymbolPackInfo> = listOf(
        // Group 1: Special symbols, phonetics & kaomoji
        SymbolPackInfo(
            id = "kaomoji",
            name = "颜文字",
            description = "30 个常用可爱与趣味颜文字表情（(≧▽≦) 等）",
            group = SymbolPackGroup.SPECIAL_SYMBOLS,
            remotePath = "symbol_packs/kaomoji.json",
            remoteSizeBytes = 681L
        ),
        SymbolPackInfo(
            id = "superscript_subscript",
            name = "角标（上下标与分数）",
            description = "完整上标 ⁰¹²³、下标 ₀₁₂₃、角标字母与分数符号",
            group = SymbolPackGroup.SPECIAL_SYMBOLS,
            remotePath = "symbol_packs/superscript_subscript.json",
            remoteSizeBytes = 588L
        ),
        SymbolPackInfo(
            id = "ipa_phonetic",
            name = "国际音标 (IPA)",
            description = "66 个英语及通用国际音标元音、辅音与重音长音符",
            group = SymbolPackGroup.SPECIAL_SYMBOLS,
            remotePath = "symbol_packs/ipa_phonetic.json",
            remoteSizeBytes = 542L
        ),
        SymbolPackInfo(
            id = "pinyin_tones",
            name = "汉语拼音（带声调）",
            description = "全套四声带调韵母 ā á ǎ à、ǖ ǘ ǚ ǜ 及大小写",
            group = SymbolPackGroup.SPECIAL_SYMBOLS,
            remotePath = "symbol_packs/pinyin_tones.json",
            remoteSizeBytes = 479L
        ),
        SymbolPackInfo(
            id = "bopomofo_zhuyin",
            name = "注音符号 (ㄅㄆㄇㄈ)",
            description = "完整 37 个注音字母与四声调号",
            group = SymbolPackGroup.SPECIAL_SYMBOLS,
            remotePath = "symbol_packs/bopomofo_zhuyin.json",
            remoteSizeBytes = 401L
        ),
        SymbolPackInfo(
            id = "box_drawing",
            name = "制表符与方框线条",
            description = "细线、粗线、双线、圆角制表框线与块状填充符",
            group = SymbolPackGroup.SPECIAL_SYMBOLS,
            remotePath = "symbol_packs/box_drawing.json",
            remoteSizeBytes = 494L
        ),
        SymbolPackInfo(
            id = "dialect_phonetic",
            name = "土音与方言符号",
            description = "方言扩展注音（ㄪㄫㆠ…）、五度调值符与常用粤语/方言字",
            group = SymbolPackGroup.SPECIAL_SYMBOLS,
            remotePath = "symbol_packs/dialect_phonetic.json",
            remoteSizeBytes = 540L
        ),

        // Group 2: Minority & world scripts
        SymbolPackInfo(
            id = "tibetan",
            name = "藏文字符",
            description = "完整 30 个基本辅音、元音附标、藏文数字与标点",
            group = SymbolPackGroup.LANGUAGES,
            remotePath = "symbol_packs/tibetan.json",
            remoteSizeBytes = 536L
        ),
        SymbolPackInfo(
            id = "jp_hiragana",
            name = "日语平假名",
            description = "全套清音、浊音、半浊音与小假名（あいうえお…）",
            group = SymbolPackGroup.LANGUAGES,
            remotePath = "symbol_packs/jp_hiragana.json",
            remoteSizeBytes = 727L
        ),
        SymbolPackInfo(
            id = "jp_katakana",
            name = "日语片假名",
            description = "全套片假名与长音符（アイウエオ…ー・）",
            group = SymbolPackGroup.LANGUAGES,
            remotePath = "symbol_packs/jp_katakana.json",
            remoteSizeBytes = 727L
        ),
        SymbolPackInfo(
            id = "ru_cyrillic",
            name = "俄语西里尔字母",
            description = "完整大小写俄语字母（а–я / А–Я）及俄语标点",
            group = SymbolPackGroup.LANGUAGES,
            remotePath = "symbol_packs/ru_cyrillic.json",
            remoteSizeBytes = 564L
        ),
        SymbolPackInfo(
            id = "greek_latin",
            name = "希腊字母与拉丁扩展",
            description = "完整希腊字母（α–ω / Α–Ω）与常见带音符拉丁字母",
            group = SymbolPackGroup.LANGUAGES,
            remotePath = "symbol_packs/greek_latin.json",
            remoteSizeBytes = 647L
        ),

        // Group 3: Emoji packs
        SymbolPackInfo(
            id = "emoji_food",
            name = "Emoji · 美食与饮品",
            description = "108 个水果、菜肴、甜点、咖啡奶茶与酒水 Emoji",
            group = SymbolPackGroup.EMOJI_EXT,
            remotePath = "symbol_packs/emoji_food.json",
            remoteSizeBytes = 1026L
        ),
        SymbolPackInfo(
            id = "emoji_animals",
            name = "Emoji · 动物与自然",
            description = "120 个宠物、野生动物、海洋生物、花草与天气 Emoji",
            group = SymbolPackGroup.EMOJI_EXT,
            remotePath = "symbol_packs/emoji_animals.json",
            remoteSizeBytes = 1143L
        ),
        SymbolPackInfo(
            id = "emoji_flags",
            name = "Emoji · 世界国旗与地区旗",
            description = "66 个常见国家和地区旗帜与国际组织旗帜",
            group = SymbolPackGroup.EMOJI_EXT,
            remotePath = "symbol_packs/emoji_flags.json",
            remoteSizeBytes = 909L
        ),
        SymbolPackInfo(
            id = "emoji_travel",
            name = "Emoji · 交通、运动与物品",
            description = "96 个球类运动、乐器、交通工具、建筑与数码物品",
            group = SymbolPackGroup.EMOJI_EXT,
            remotePath = "symbol_packs/emoji_travel.json",
            remoteSizeBytes = 946L
        )
    )

    private fun packDir(context: Context): File =
        File(context.applicationContext.filesDir, DIR_NAME).apply { mkdirs() }

    suspend fun loadInstalledCategories(context: Context): List<SymbolCategory> =
        withContext(Dispatchers.IO) {
            val dir = packDir(context)
            val catalogOrder = CATALOG.mapIndexed { idx, info -> info.id to idx }.toMap()
            dir.listFiles { f -> f.isFile && f.name.endsWith(".json") }
                .orEmpty()
                .mapNotNull { file ->
                    runCatching {
                        json.decodeFromString<SymbolCategory>(file.readText(Charsets.UTF_8))
                    }.getOrNull()
                }
                .sortedBy { catalogOrder[it.id] ?: Int.MAX_VALUE }
        }

    suspend fun listInstalledPacks(context: Context): List<InstalledSymbolPack> =
        withContext(Dispatchers.IO) {
            val catalogIds = CATALOG.map { it.id }.toSet()
            val dir = packDir(context)
            dir.listFiles { f -> f.isFile && f.name.endsWith(".json") }
                .orEmpty()
                .mapNotNull { file ->
                    runCatching {
                        val cat = json.decodeFromString<SymbolCategory>(file.readText(Charsets.UTF_8))
                        InstalledSymbolPack(
                            id = cat.id,
                            title = cat.title,
                            itemCount = cat.items.size,
                            sizeBytes = file.length(),
                            isCustomImport = cat.id !in catalogIds
                        )
                    }.getOrNull()
                }
        }

    suspend fun previewInstalledById(context: Context, packId: String): Result<SymbolCategory> =
        withContext(Dispatchers.IO) {
            runCatching {
                val file = File(packDir(context), "$packId.json")
                json.decodeFromString<SymbolCategory>(file.readText(Charsets.UTF_8))
            }
        }

    /**
     * Imports a user-provided local symbol pack:
     * - Supports standard JSON (`SymbolCategory`: `{"id":"...","title":"...","columns":6,"items":[...]}`)
     * - Or plain UTF-8 `.txt` where symbols/kaomoji are separated by spaces or newlines!
     */
    suspend fun importLocalSymbolPack(
        context: Context,
        uri: Uri,
        displayName: String
    ): Result<Pair<String, Int>> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)
                ?.use { it.readText() }
                ?: error("无法读取所选文件")

            val baseTitle = displayName.substringBeforeLast('.').ifBlank { "自定义符号" }.take(8)
            val safeId = "local_" + buildString {
                for (c in baseTitle) {
                    if (c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c == '_' || c.code in 0x4E00..0x9FFF) {
                        append(c)
                    } else {
                        append('_')
                    }
                }
            }.ifBlank { System.currentTimeMillis().toString() }

            val parsed: SymbolCategory = if (raw.trimStart().startsWith("{")) {
                val decoded = json.decodeFromString<SymbolCategory>(raw)
                decoded.copy(
                    id = safeId,
                    title = decoded.title.ifBlank { baseTitle }.take(8),
                    columns = decoded.columns.coerceIn(2, 6),
                    items = decoded.items.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
                )
            } else {
                val items = raw.split(Regex("\\s+")).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
                val isWide = items.any { it.length >= 4 }
                SymbolCategory(
                    id = safeId,
                    title = baseTitle,
                    columns = if (isWide) 3 else 6,
                    items = items
                )
            }

            if (parsed.items.isEmpty()) error("未解析到有效符号（支持 JSON 或空格/换行分隔的 TXT）")

            val dir = packDir(context)
            val tmp = File(dir, "$safeId.${System.nanoTime()}.tmp")
            val finalFile = File(dir, "$safeId.json")
            tmp.writeText(json.encodeToString(parsed), Charsets.UTF_8)
            if (finalFile.exists()) finalFile.delete()
            if (!tmp.renameTo(finalFile)) {
                tmp.copyTo(finalFile, overwrite = true)
                tmp.delete()
            }
            parsed.title to parsed.items.size
        }
    }

    suspend fun removePack(context: Context, packId: String): Boolean =
        withContext(Dispatchers.IO) {
            val target = File(packDir(context), "$packId.json")
            target.exists() && target.delete()
        }

    suspend fun previewPack(
        context: Context,
        pack: SymbolPackInfo,
        isInstalled: Boolean
    ): Result<SymbolCategory> = withContext(Dispatchers.IO) {
        if (isInstalled) {
            runCatching {
                val file = File(packDir(context), "${pack.id}.json")
                json.decodeFromString<SymbolCategory>(file.readText(Charsets.UTF_8))
            }
        } else {
            fetchRemoteJson(pack).mapCatching { raw ->
                json.decodeFromString<SymbolCategory>(raw)
            }
        }
    }

    suspend fun downloadAndInstallPack(
        context: Context,
        pack: SymbolPackInfo
    ): Result<Int> = withContext(Dispatchers.IO) {
        fetchRemoteJson(pack).mapCatching { raw ->
            val parsed = json.decodeFromString<SymbolCategory>(raw)
            if (parsed.items.isEmpty()) error("符号包内容为空")

            val dir = packDir(context)
            val tmp = File(dir, "${pack.id}.${System.nanoTime()}.tmp")
            val finalFile = File(dir, "${pack.id}.json")
            tmp.writeText(raw, Charsets.UTF_8)
            if (finalFile.exists()) finalFile.delete()
            if (!tmp.renameTo(finalFile)) {
                tmp.copyTo(finalFile, overwrite = true)
                tmp.delete()
            }
            parsed.items.size
        }
    }

    private fun fetchRemoteJson(pack: SymbolPackInfo): Result<String> {
        val rawUrl = "https://raw.githubusercontent.com/$REPO_OWNER/$REPO_NAME/$REPO_BRANCH/${pack.remotePath}"
        val jsdelivrUrl = "https://cdn.jsdelivr.net/gh/$REPO_OWNER/$REPO_NAME@$REPO_BRANCH/${pack.remotePath}"
        val ghProxyUrl = "https://ghfast.top/$rawUrl"
        val urls = listOf(rawUrl, jsdelivrUrl, ghProxyUrl)

        var lastError: Throwable? = null
        for (urlStr in urls) {
            try {
                val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10_000
                    readTimeout = 15_000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "MyInputMethod-Android/0.3")
                }
                try {
                    val code = conn.responseCode
                    if (code !in 200..299) {
                        lastError = IllegalStateException("HTTP $code")
                        continue
                    }
                    val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    if (text.isNotBlank()) return Result.success(text)
                } finally {
                    conn.disconnect()
                }
            } catch (e: Throwable) {
                lastError = e
            }
        }
        return Result.failure(lastError ?: IllegalStateException("下载失败，请检查网络连接"))
    }
}
