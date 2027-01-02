package com.myinputmethod.ime.ui

import android.content.res.Configuration
import android.widget.LinearLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.myinputmethod.ime.core.prefs.ImeSettings
import com.myinputmethod.ime.core.state.ImeSessionState
import com.myinputmethod.ime.core.theme.KeyboardTheme
import com.myinputmethod.ime.core.theme.PresetThemes
import com.myinputmethod.ime.ime.model.KeyboardLayouts
import com.myinputmethod.ime.ime.view.CandidateBarView
import com.myinputmethod.ime.ime.view.KeyboardCanvasView
import kotlin.math.roundToInt

/**
 * Interactive 1:1 real-scale keyboard size & full-screen bottom lift tuner.
 * Upper half holds the sliders; lower edge pins the actual [CandidateBarView] + [KeyboardCanvasView]
 * + pixel-accurate bottom lift bar so users see real-time keyboard changes as they drag!
 */
@Composable
fun KeyboardSizePreviewPage(
    settings: ImeSettings,
    onHeightScaleChange: (Float) -> Unit,
    onBottomPaddingChange: (Int) -> Unit,
    onResetDefault: () -> Unit
) {
    val configuration = LocalConfiguration.current
    val activeScheme = remember(settings.schemeId, settings.customSchemeJson) {
        settings.resolvedActiveScheme()
    }
    val activeTheme = remember(settings.themeId, settings.followSystemDark, configuration.uiMode) {
        resolvePreviewTheme(settings, configuration.uiMode)
    }
    val previewState = remember { ImeSessionState() }
    val previewRows = remember(activeScheme, settings.showShuangpinHints, settings.enableSwipeUpSymbols) {
        KeyboardLayouts.buildRows(
            state = previewState,
            scheme = activeScheme,
            showShuangpinHints = settings.showShuangpinHints,
            enableSwipeUpSymbols = settings.enableSwipeUpSymbols
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Upper controls area
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(
                    start = UiLayoutSpec.HorizontalPadding,
                    end = UiLayoutSpec.HorizontalPadding,
                    top = UiLayoutSpec.TopPadding,
                    bottom = 16.dp
                ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.5.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "实时尺寸与全面屏适配",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "拖动下方滑块，屏幕底部的 1:1 真实键盘会同步缩放与抬高，方便直接对照全面屏手势条微调。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(14.dp))

                    Text(
                        "键盘高度缩放：${(settings.keyboardHeightScale * 100).roundToInt()}%",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Slider(
                        value = settings.keyboardHeightScale,
                        onValueChange = onHeightScaleChange,
                        valueRange = 0.85f..1.25f
                    )

                    Spacer(Modifier.height(6.dp))
                    Text(
                        "全面屏手势底部额外抬高：${settings.bottomPaddingExtraDp} dp",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Slider(
                        value = settings.bottomPaddingExtraDp.toFloat(),
                        onValueChange = { onBottomPaddingChange(it.roundToInt()) },
                        valueRange = 0f..32f
                    )

                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onResetDefault,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("恢复默认尺寸（100% · 底部抬高 8 dp）")
                    }
                }
            }
        }

        // Bottom 1:1 real-scale live keyboard dock
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(activeTheme.backgroundColor))
        ) {
            AndroidView(
                modifier = Modifier.fillMaxWidth(),
                factory = { ctx ->
                    val bar = CandidateBarView(ctx)
                    val kb = KeyboardCanvasView(ctx)
                    LinearLayout(ctx).apply {
                        orientation = LinearLayout.VERTICAL
                        tag = Pair(bar, kb)
                        addView(
                            bar,
                            LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.MATCH_PARENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT
                            )
                        )
                        addView(
                            kb,
                            LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.MATCH_PARENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT
                            )
                        )
                    }
                },
                update = { container ->
                    val bar = container.getChildAt(0) as CandidateBarView
                    val kb = container.getChildAt(1) as KeyboardCanvasView
                    container.setBackgroundColor(activeTheme.backgroundColor)
                    bar.render(
                        state = previewState,
                        schemeName = "${activeScheme.shortName} · 实时预览",
                        theme = activeTheme,
                        showAuxHints = false
                    )
                    kb.updateState(
                        rows = previewRows,
                        theme = activeTheme,
                        heightScale = settings.keyboardHeightScale,
                        hapticEnabled = false
                    )
                }
            )

            // Exact dp-accurate visual bottom lift spacer right above system gesture bar
            if (settings.bottomPaddingExtraDp > 0) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(settings.bottomPaddingExtraDp.dp)
                        .background(Color(activeTheme.accentKeyColor).copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (settings.bottomPaddingExtraDp >= 12) {
                        Text(
                            text = "底部抬高 +${settings.bottomPaddingExtraDp} dp",
                            fontSize = 10.sp,
                            color = Color(activeTheme.subLabelTextColor)
                        )
                    }
                }
            }
        }
    }
}

private fun resolvePreviewTheme(settings: ImeSettings, uiMode: Int): KeyboardTheme {
    val selected = PresetThemes.findById(settings.themeId)
    if (!settings.followSystemDark) return selected
    val systemIsDark = (uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    return when {
        systemIsDark && !selected.isDark -> PresetThemes.OBSIDIAN_DARK
        !systemIsDark && selected.isDark -> PresetThemes.MOQI_CELADON
        else -> selected
    }
}
