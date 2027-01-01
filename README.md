# MyInputMethod（墨韵双拼）

面向 Android 手机打造的现代开源双拼输入法，目标是兼顾 **Windows 墨奇自然码形辅手感**、**华米 OV 国产 ROM 极速稳固拉起**、**内置无缝中英混合语音输入** 以及 **高度可自定义键盘皮肤**。

## 核心特性规划

- **Phase 1（已完成）**：原生稳固键盘底座
  - 单一数据源状态机（`ImeStateMachine`）：自动识别密码框/网址框/数字框并切英文，切回普通输入框自动恢复中文，根治中英状态错乱。
  - 原生 `Canvas` 极速键盘渲染：支持多指快速连打、长按连删、空格左右滑动移光标、X 轴线性马达震动反馈。
  - 全面屏手势底栏适配：自动消费 `WindowInsets` 导航栏高度，支持在设置页实时调节底部抬高与键盘高度。
- **Phase 2（当前已完成）**：全量中文双拼 + 墨奇自然码词内形辅 + 自定义双拼编辑器
  - 内置开源 8,529 常用单字（含自然码/墨奇/小鹤三套形辅）+ 120,000 高频词库（压缩资产仅 ~1.5 MB，后台异步毫秒级加载）。
  - 精准实现 **墨奇+自然码双拼·自然码** 词内单形辅（如 `xyfu` / `xypfu` / `xypfui` / `xyfui` → `形辅`）与单字双形辅精确定位（如 `xypk` → `形`），同时内置小鹤、自然码、微软、搜狗、智能 ABC、紫光双拼。
  - 支持 Viterbi 整句组词、长词分段选词、本地 SQLite 用户词频自学习与长按候选词删词/降权、单字形辅反查提示。
  - App 内置可视化 26 键**自定义双拼键位编辑器**（支持自由调整声母/韵母、零声母规则与叠加形辅，保存 0ms 热生效）。
- **Phase 3**：键盘内置中英混合语音输入（`sherpa-onnx` + `SenseVoiceSmall` + Silero VAD + 前后防吞字环形缓冲，并预留云端 ASR API 接口）。
- **Phase 4**：完整 JSON/ZIP 皮肤包系统（相册底图 + 模糊度 + 透明按键 + 自定义字体 + 所见即所得编辑器）。
- **Phase 5**：剪贴板历史、快捷短语、词库/配置备份同步。

## 模块结构

```text
app/src/main/java/com/myinputmethod/ime/
├── core/
│   ├── engine/   # 双拼方案模型、InputEngine 接口、Phase 1 墨奇自然码预览引擎
│   ├── prefs/    # DataStore 响应式设置
│   ├── state/    # 单一状态机与 EditorInfo 解析
│   ├── theme/    # JSON 可序列化皮肤模型与内置皮肤
│   └── voice/    # 语音识别统一接口（Phase 3 接入 Sherpa-ONNX）
├── ime/
│   ├── model/    # 键位定义与 QWERTY/数字/符号动态布局
│   ├── view/     # 高性能 Canvas 键盘与候选词/工具栏
│   └── MyInputMethodService.kt
└── ui/
    └── MainActivity.kt  # Jetpack Compose 启用向导、真机测试沙盒与设置页
```
