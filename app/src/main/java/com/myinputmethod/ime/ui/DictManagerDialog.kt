package com.myinputmethod.ime.ui

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.myinputmethod.ime.core.dict.DictCategory
import com.myinputmethod.ime.core.dict.DictPackInfo
import com.myinputmethod.ime.core.dict.DictPackManager
import com.myinputmethod.ime.core.dict.DictPreviewData
import com.myinputmethod.ime.core.engine.InstalledExtraPack
import com.myinputmethod.ime.core.prefs.ImePreferences
import com.myinputmethod.ime.ui.UiLayoutSpec.appScaffoldContent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DictManagerDialog(
    preferences: ImePreferences,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var installedPacks by remember { mutableStateOf<List<InstalledExtraPack>>(emptyList()) }
    // Independent per-pack status map enables parallel downloads + simultaneous uninstalls with zero UI lag
    var downloadingStages by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var removingIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var isImportingLocal by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    // Preview dialog state
    var previewTitle by remember { mutableStateOf<String?>(null) }
    var previewLoading by remember { mutableStateOf(false) }
    var previewData by remember { mutableStateOf<DictPreviewData?>(null) }
    var previewError by remember { mutableStateOf<String?>(null) }

    suspend fun refreshInstalled() {
        installedPacks = DictPackManager.listInstalledPacks(context)
    }

    LaunchedEffect(Unit) {
        refreshInstalled()
    }

    fun openPreviewForCatalog(pack: DictPackInfo, isInstalled: Boolean) {
        previewTitle = pack.name
        previewLoading = true
        previewData = null
        previewError = null
        scope.launch {
            val res = if (isInstalled) {
                DictPackManager.previewInstalledPack(context, pack.id, pack.name)
            } else {
                DictPackManager.previewRemotePack(pack)
            }
            res.onSuccess { previewData = it }
                .onFailure { previewError = it.message ?: it.javaClass.simpleName }
            previewLoading = false
        }
    }

    fun openPreviewForLocal(pack: InstalledExtraPack) {
        previewTitle = pack.displayName
        previewLoading = true
        previewData = null
        previewError = null
        scope.launch {
            val res = DictPackManager.previewInstalledPack(context, pack.id, pack.displayName)
            res.onSuccess { previewData = it }
                .onFailure { previewError = it.message ?: it.javaClass.simpleName }
            previewLoading = false
        }
    }

    fun startParallelDownload(pack: DictPackInfo) {
        if (pack.id in downloadingStages) return
        downloadingStages = downloadingStages + (pack.id to "连接中…")
        statusMessage = "开始下载「${pack.name}」（流式写入磁盘索引，支持多包并行且可随时滑动/卸载）"
        scope.launch {
            val res = DictPackManager.downloadAndInstallPack(context, pack) { stage ->
                scope.launch(Dispatchers.Main.immediate) {
                    if (pack.id in downloadingStages) {
                        downloadingStages = downloadingStages + (pack.id to stage)
                    }
                }
            }
            downloadingStages = downloadingStages - pack.id
            res.onSuccess { count ->
                preferences.bumpDictReloadVersion()
                refreshInstalled()
                statusMessage = "已安装「${pack.name}」（+$count 条词条，已写入磁盘索引）"
            }.onFailure { err ->
                statusMessage = "「${pack.name}」下载失败：${err.message ?: err.javaClass.simpleName}"
            }
        }
    }

    fun startUninstall(packId: String, displayName: String) {
        if (packId in removingIds) return
        removingIds = removingIds + packId
        scope.launch {
            DictPackManager.removePack(context, packId)
            preferences.bumpDictReloadVersion()
            refreshInstalled()
            removingIds = removingIds - packId
            statusMessage = "已卸载「$displayName」"
        }
    }

    val localImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isImportingLocal = true
            statusMessage = "正在流式导入本地词库（零内存峰值）…"
            val displayName = withContext(Dispatchers.IO) {
                queryDisplayName(context, uri)
            } ?: "custom.dict.yaml"
            val result = DictPackManager.importLocalDictUri(context, uri, displayName)
            result.onSuccess { (_, count) ->
                preferences.bumpDictReloadVersion()
                refreshInstalled()
                statusMessage = "导入成功：$displayName（+$count 条词条，已写入磁盘索引）"
            }.onFailure { err ->
                statusMessage = "导入失败：${err.message ?: err.javaClass.simpleName}"
            }
            isImportingLocal = false
        }
    }

    val installedById = remember(installedPacks) { installedPacks.associateBy { it.id } }
    val customImports = remember(installedPacks) { installedPacks.filter { it.isCustomImport } }
    val expansionPacks = remember { DictPackManager.CATALOG.filter { it.category == DictCategory.EXPANSION } }
    val specialtyPacks = remember { DictPackManager.CATALOG.filter { it.category == DictCategory.SPECIALTY } }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = {
                            Column {
                                Text("词库扩展与分类词库", fontWeight = FontWeight.Bold)
                                Text(
                                    buildString {
                                        append("内置 12 万核心词库 · 已装 ${installedPacks.size} 个扩展")
                                        if (downloadingStages.isNotEmpty()) {
                                            append(" · ${downloadingStages.size} 个处理中")
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        },
                        navigationIcon = {
                            TextButton(onClick = onDismiss) { Text("返回") }
                        }
                    )
                }
            ) { innerPadding ->
                LazyColumn(
                    modifier = Modifier.appScaffoldContent(innerPadding),
                    contentPadding = UiLayoutSpec.ListContentPadding,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF8E6))
                        ) {
                            Text(
                                text = "网络提示：开源词库托管于 GitHub 与公共 CDN，若下载或预览失败，请检查网络连接或尝试开启系统代理后重试。",
                                modifier = Modifier.padding(12.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF7A5600)
                            )
                        }
                    }

                    item {
                        Text(
                            "扩展词库采用本地 SQLite 磁盘索引，安装再多词库也几乎不占运行内存；点击任意词库卡片可预览词条。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (statusMessage != null) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFFE6F3EF))
                            ) {
                                Text(
                                    text = statusMessage!!,
                                    modifier = Modifier.padding(12.dp),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF144542)
                                )
                            }
                        }
                    }

                    // Local Rime .dict.yaml importer (supports Wanxiang / Rime-Ice / Moqi dicts)
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text("导入本地大词库（支持万象 / 雾凇 / 墨奇）", fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "如果你手头有万象（wanxiang）或其它 Rime 方案里的 .dict.yaml / .txt 词库，可直接从手机流式导入到高速磁盘索引。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(10.dp))
                                OutlinedButton(
                                    onClick = { localImportLauncher.launch(arrayOf("*/*")) },
                                    enabled = !isImportingLocal,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    if (isImportingLocal) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                        Spacer(Modifier.width(8.dp))
                                        Text("流式导入中…")
                                    } else {
                                        Text("选择本地 .dict.yaml / .txt 词库文件")
                                    }
                                }
                            }
                        }
                    }

                    if (customImports.isNotEmpty()) {
                        item {
                            Text(
                                "已导入的本地词库（点击可预览）",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                        items(customImports, key = { it.id }) { pack ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { openPreviewForLocal(pack) },
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(pack.displayName, fontWeight = FontWeight.Medium)
                                        Text(
                                            "本地导入 · ${pack.entryCount} 条词条 · 约 ${DictPackManager.formatBytes(pack.approxSizeBytes)} · 点击预览",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (pack.id in removingIds) {
                                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                    } else {
                                        TextButton(onClick = { startUninstall(pack.id, pack.displayName) }) {
                                            Text("卸载", color = Color(0xFFDC2626))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Text(
                            DictCategory.EXPANSION.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }

                    items(expansionPacks, key = { it.id }) { pack ->
                        val installed = installedById[pack.id]
                        DictPackRow(
                            pack = pack,
                            installed = installed,
                            downloadStage = downloadingStages[pack.id],
                            isRemoving = pack.id in removingIds,
                            onPreview = { openPreviewForCatalog(pack, isInstalled = installed != null) },
                            onDownload = { startParallelDownload(pack) },
                            onRemove = { startUninstall(pack.id, pack.name) }
                        )
                    }

                    item {
                        Text(
                            DictCategory.SPECIALTY.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }

                    items(specialtyPacks, key = { it.id }) { pack ->
                        val installed = installedById[pack.id]
                        DictPackRow(
                            pack = pack,
                            installed = installed,
                            downloadStage = downloadingStages[pack.id],
                            isRemoving = pack.id in removingIds,
                            onPreview = { openPreviewForCatalog(pack, isInstalled = installed != null) },
                            onDownload = { startParallelDownload(pack) },
                            onRemove = { startUninstall(pack.id, pack.name) }
                        )
                    }
                }
            }
        }
    }

    if (previewTitle != null) {
        DictPreviewDialog(
            title = previewTitle!!,
            loading = previewLoading,
            data = previewData,
            error = previewError,
            onDismiss = {
                previewTitle = null
                previewData = null
                previewError = null
            }
        )
    }
}

@Composable
private fun DictPackRow(
    pack: DictPackInfo,
    installed: InstalledExtraPack?,
    downloadStage: String?,
    isRemoving: Boolean,
    onPreview: () -> Unit,
    onDownload: () -> Unit,
    onRemove: () -> Unit
) {
    val remoteSizeText = DictPackManager.formatBytes(pack.remoteSizeBytes)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onPreview() },
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(pack.name, fontWeight = FontWeight.Medium)
                Text(
                    pack.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = when {
                        downloadStage != null -> "$downloadStage（原包 $remoteSizeText）"
                        isRemoving -> "正在卸载清理索引…"
                        installed != null -> "已安装 · ${installed.entryCount} 条词条（原包 $remoteSizeText）· 点击预览"
                        else -> "原包大小：$remoteSizeText · 点击预览"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (installed != null) Color(0xFF1F5F5B) else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            when {
                downloadStage != null || isRemoving -> {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                }
                installed != null -> {
                    TextButton(onClick = onRemove) {
                        Text("卸载", color = Color(0xFFDC2626))
                    }
                }
                else -> {
                    Button(onClick = onDownload) {
                        Text("下载")
                    }
                }
            }
        }
    }
}

@Composable
private fun DictPreviewDialog(
    title: String,
    loading: Boolean,
    data: DictPreviewData?,
    error: String?,
    onDismiss: () -> Unit
) {
    var filterQuery by remember(title) { mutableStateOf("") }
    val filteredEntries = remember(data, filterQuery) {
        val list = data?.entries.orEmpty()
        val q = filterQuery.trim().lowercase()
        if (q.isEmpty()) list else list.filter {
            it.word.contains(q) || it.pinyin.contains(q)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("词库预览 · $title", fontWeight = FontWeight.Bold)
                if (data != null) {
                    Text(
                        data.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            when {
                loading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                            Spacer(Modifier.height(10.dp))
                            Text("正在拉取词条样本…", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                error != null -> {
                    Text("预览失败：$error", color = Color(0xFFDC2626))
                }

                data != null -> {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = filterQuery,
                            onValueChange = { filterQuery = it },
                            label = { Text("在预览样本中筛选汉字或拼音") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 140.dp, max = 320.dp)
                        ) {
                            items(filteredEntries) { entry ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        entry.word,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        entry.pinyin,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1.2f)
                                    )
                                    Text(
                                        entry.freq.toString(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF1F5F5B)
                                    )
                                }
                                HorizontalDivider(color = Color(0xFFEDF1F5))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        }
    )
}

private fun queryDisplayName(context: android.content.Context, uri: android.net.Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
    }.getOrNull()
}
