package com.myinputmethod.ime.ui

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.myinputmethod.ime.core.dict.DictPackManager
import com.myinputmethod.ime.core.dict.InstalledSymbolPack
import com.myinputmethod.ime.core.dict.SymbolPackGroup
import com.myinputmethod.ime.core.dict.SymbolPackInfo
import com.myinputmethod.ime.core.dict.SymbolPackManager
import com.myinputmethod.ime.core.prefs.ImePreferences
import com.myinputmethod.ime.ime.model.SymbolCategory
import com.myinputmethod.ime.ui.UiLayoutSpec.appScaffoldContent
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SymbolPackManagerDialog(
    preferences: ImePreferences,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var installedPacks by remember { mutableStateOf<List<InstalledSymbolPack>>(emptyList()) }
    var downloadingIds by remember { mutableStateOf(setOf<String>()) }
    var removingIds by remember { mutableStateOf(setOf<String>()) }
    var isImportingLocal by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    var previewTitle by remember { mutableStateOf<String?>(null) }
    var previewLoading by remember { mutableStateOf(false) }
    var previewCategory by remember { mutableStateOf<SymbolCategory?>(null) }
    var previewError by remember { mutableStateOf<String?>(null) }

    suspend fun refreshInstalled() {
        installedPacks = SymbolPackManager.listInstalledPacks(context)
    }

    LaunchedEffect(Unit) {
        refreshInstalled()
    }

    fun startParallelDownload(pack: SymbolPackInfo) {
        if (pack.id in downloadingIds) return
        downloadingIds = downloadingIds + pack.id
        statusMessage = "正在下载「${pack.name}」…"
        scope.launch {
            val res = SymbolPackManager.downloadAndInstallPack(context, pack)
            downloadingIds = downloadingIds - pack.id
            res.onSuccess { count ->
                preferences.bumpSymbolPackReloadVersion()
                refreshInstalled()
                statusMessage = "已安装「${pack.name}」（共 $count 个符号，已自动加入符号键盘分类栏）"
            }.onFailure { err ->
                statusMessage = "「${pack.name}」下载失败：${err.message ?: err.javaClass.simpleName}"
            }
        }
    }

    fun startUninstall(pack: SymbolPackInfo) {
        if (pack.id in removingIds) return
        removingIds = removingIds + pack.id
        scope.launch {
            SymbolPackManager.removePack(context, pack.id)
            preferences.bumpSymbolPackReloadVersion()
            refreshInstalled()
            removingIds = removingIds - pack.id
            statusMessage = "已卸载「${pack.name}」"
        }
    }

    fun openPreview(pack: SymbolPackInfo, isInstalled: Boolean) {
        previewTitle = pack.name
        previewLoading = true
        previewCategory = null
        previewError = null
        scope.launch {
            val res = SymbolPackManager.previewPack(context, pack, isInstalled)
            res.onSuccess { previewCategory = it }
                .onFailure { previewError = it.message ?: it.javaClass.simpleName }
            previewLoading = false
        }
    }

    fun openPreviewById(packId: String, title: String) {
        previewTitle = title
        previewLoading = true
        previewCategory = null
        previewError = null
        scope.launch {
            val res = SymbolPackManager.previewInstalledById(context, packId)
            res.onSuccess { previewCategory = it }
                .onFailure { previewError = it.message ?: it.javaClass.simpleName }
            previewLoading = false
        }
    }

    val localImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isImportingLocal = true
            statusMessage = "正在导入本地符号包…"
            val displayName = querySymbolDisplayName(context, uri) ?: "custom_symbols.txt"
            val res = SymbolPackManager.importLocalSymbolPack(context, uri, displayName)
            res.onSuccess { (title, count) ->
                preferences.bumpSymbolPackReloadVersion()
                refreshInstalled()
                statusMessage = "导入成功：「$title」（共 $count 个符号，已加入符号键盘分类栏）"
            }.onFailure { err ->
                statusMessage = "导入失败：${err.message ?: err.javaClass.simpleName}"
            }
            isImportingLocal = false
        }
    }

    val installedById = remember(installedPacks) { installedPacks.associateBy { it.id } }
    val customImports = remember(installedPacks) { installedPacks.filter { it.isCustomImport } }
    val groupedCatalog = remember {
        SymbolPackGroup.entries.map { group ->
            group to SymbolPackManager.CATALOG.filter { it.group == group }
        }
    }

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
                                Text("符号与 Emoji 扩展包", fontWeight = FontWeight.Bold)
                                Text(
                                    buildString {
                                        append("已安装 ${installedPacks.size} / ${SymbolPackManager.CATALOG.size} 个扩展包")
                                        if (downloadingIds.isNotEmpty()) {
                                            append(" · ${downloadingIds.size} 个下载中")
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
                                text = "网络提示：符号与表情扩展包托管于 GitHub 与公共 CDN，若下载或预览失败，请检查网络连接或尝试开启系统代理后重试。",
                                modifier = Modifier.padding(12.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF7A5600)
                            )
                        }
                    }

                    item {
                        Text(
                            "每个扩展包仅约 0.4~1.2 KB，按需下载后自动出现在符号键盘顶部分类栏；点击卡片可预览全部字符，支持并行下载与随时卸载。",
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

                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text("导入本地符号 / 颜文字包", fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "支持导入标准 JSON 或纯文本 TXT（用空格或换行分隔符号/颜文字即可）。",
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
                                        Text("导入中…")
                                    } else {
                                        Text("选择本地 .json / .txt 符号文件")
                                    }
                                }
                            }
                        }
                    }

                    if (customImports.isNotEmpty()) {
                        item {
                            Text(
                                "已导入的本地符号包（点击预览）",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        items(customImports, key = { it.id }) { pack ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { openPreviewById(pack.id, pack.title) },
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
                                        Text(pack.title, fontWeight = FontWeight.Medium)
                                        Text(
                                            "本地导入 · ${pack.itemCount} 个符号（${DictPackManager.formatBytes(pack.sizeBytes)}）· 点击预览",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    TextButton(
                                        onClick = {
                                            scope.launch {
                                                SymbolPackManager.removePack(context, pack.id)
                                                preferences.bumpSymbolPackReloadVersion()
                                                refreshInstalled()
                                                statusMessage = "已卸载本地符号包「${pack.title}」"
                                            }
                                        }
                                    ) {
                                        Text("卸载", color = Color(0xFFDC2626))
                                    }
                                }
                            }
                        }
                    }

                    item {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    preferences.resetCommonSymbolsLru()
                                    statusMessage = "已重置「常用」符号板块的 LRU 排序为默认"
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("重置「常用」板块 LRU 排序")
                        }
                    }

                    groupedCatalog.forEach { (group, packs) ->
                        item {
                            Text(
                                group.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }

                        items(packs, key = { it.id }) { pack ->
                            val installed = installedById[pack.id]
                            SymbolPackRow(
                                pack = pack,
                                installed = installed,
                                isDownloading = pack.id in downloadingIds,
                                isRemoving = pack.id in removingIds,
                                onPreview = { openPreview(pack, installed != null) },
                                onDownload = { startParallelDownload(pack) },
                                onRemove = { startUninstall(pack) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (previewTitle != null) {
        SymbolPackPreviewDialog(
            title = previewTitle!!,
            loading = previewLoading,
            category = previewCategory,
            error = previewError,
            onDismiss = {
                previewTitle = null
                previewCategory = null
                previewError = null
            }
        )
    }
}

@Composable
private fun SymbolPackRow(
    pack: SymbolPackInfo,
    installed: InstalledSymbolPack?,
    isDownloading: Boolean,
    isRemoving: Boolean,
    onPreview: () -> Unit,
    onDownload: () -> Unit,
    onRemove: () -> Unit
) {
    val sizeText = DictPackManager.formatBytes(pack.remoteSizeBytes)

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
                        isDownloading -> "正在下载…（$sizeText）"
                        isRemoving -> "正在卸载…"
                        installed != null -> "已安装 · ${installed.itemCount} 个符号（${DictPackManager.formatBytes(installed.sizeBytes)}）· 点击预览"
                        else -> "包体大小：$sizeText · 点击预览"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (installed != null) Color(0xFF1F5F5B) else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            when {
                isDownloading || isRemoving -> {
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SymbolPackPreviewDialog(
    title: String,
    loading: Boolean,
    category: SymbolCategory?,
    error: String?,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("符号包预览 · $title", fontWeight = FontWeight.Bold)
                if (category != null) {
                    Text(
                        "共 ${category.items.size} 个字符（分类标签：${category.title}）",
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
                            .height(140.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }

                error != null -> {
                    Text("预览失败：$error", color = Color(0xFFDC2626))
                }

                category != null -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp, max = 300.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val isWide = category.columns <= 3
                            category.items.forEach { sym ->
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFFF3F6F5))
                                        .then(
                                            if (isWide) {
                                                Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                            } else {
                                                Modifier.size(38.dp)
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = sym,
                                        fontSize = when {
                                            isWide -> 13.sp
                                            category.id.startsWith("emoji") -> 20.sp
                                            else -> 16.sp
                                        }
                                    )
                                }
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

private fun querySymbolDisplayName(context: android.content.Context, uri: android.net.Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
    }.getOrNull()
}
