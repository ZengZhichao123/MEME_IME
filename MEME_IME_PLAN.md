# MemeIME — Android 个人智能表情输入法
## 完整技术方案文档 (Claude Code 开发专用)

> **本文档用途**：交给 Claude Code 作为完整开发上下文。每个开发阶段开始时，将对应章节复制给 Claude Code 即可。

---

## 目录

1. [项目概述](#1-项目概述)
2. [技术选型与理由](#2-技术选型与理由)
3. [整体架构](#3-整体架构)
4. [目录结构](#4-目录结构)
5. [UI 设计规范](#5-ui-设计规范)
6. [模块详细设计](#6-模块详细设计)
   - 6.1 输入法核心 (IME Core)
   - 6.2 表情匹配模块
   - 6.3 AI 热梗查询模块
   - 6.4 图片入库管道（配套 App）
7. [后端服务设计](#7-后端服务设计)
8. [所有依赖与 API 配置](#8-所有依赖与-api-配置)
9. [开发阶段与任务拆解](#9-开发阶段与任务拆解)
10. [关键注意事项与已知坑](#10-关键注意事项与已知坑)

---

## 1. 项目概述

### 1.1 产品定位

一款**个人专属**的 Android 输入法，核心差异化功能：
- **智能表情推荐**：打字停顿后，自动从个人表情包库中匹配并展示语义相近的表情包（GIF/图片）
- **AI 热梗查询**：长按词语，一键查询该词的含义、网络梗来源、使用语境（支持最新网梗，联网实时查询）

### 1.2 使用场景

```
用户打字："这个人真的很烦..."  →  停顿 1 秒
→  候选栏展示：[翻白眼GIF] [无语图] [已阅表情]

用户输入："蚌埠住了"  →  长按词语
→  弹出卡片：「蚌埠住了」来自B站，意为"绷不住了"，用于表达...
```

### 1.3 目标平台

- Android 8.0（API 26）及以上
- 仅供个人使用，无需应用商店上架
- 直接 APK 安装

---

## 2. 技术选型与理由

### 2.1 输入法框架：从零基于 Android IME API

**选型**：不使用 trime/fcitx5 等第三方框架，直接基于 Android 官方 `InputMethodService` 开发，键盘 UI 用 Jetpack Compose 实现。

**理由**：
- trime 依赖 C++ Rime 引擎，JNI 层复杂，加 AI 功能耦合度高
- fcitx5-android 架构复杂，插件体系理解成本高
- 从零写，Claude Code 可完整理解和控制所有代码，无黑盒
- 拼音引擎使用独立开源库接入，不依赖 Rime

**拼音引擎**：
- 使用 `AndroidPinyinIME`（AOSP 开源）的词库和转换逻辑，或接入 `pinyin4j` 库
- 备选：直接复用 AOSP LatinIME 的中文词库资源包

### 2.2 键盘 UI：Jetpack Compose

**选型理由**：
- 声明式 UI，键盘布局/主题切换代码量少
- 动画/自定义 View 支持好，满足高 UI 质量要求
- Kotlin 原生，与 IME 业务逻辑无缝整合

### 2.3 表情匹配：云端向量检索

| 组件 | 选型 | 说明 |
|------|------|------|
| 图片理解 | 通义千问-VL (`qwen-vl-max`) | 国内可用，理解 GIF 关键帧+图片内容，生成文字描述 |
| 文字向量化 | 通义 `text-embedding-v3` | 与图片描述在同一平台，接口统一 |
| 向量数据库 | Qdrant（自建，Docker） | 轻量开源，国内服务器部署，延迟低 |
| OCR | PaddleOCR（服务端） | 提取表情图中的文字，增强匹配精度 |
| GIF 处理 | 服务端抽帧（FFmpeg） | 取首帧/中间帧/末帧做多帧描述 |

### 2.4 热梗查询：Kimi API（联网版）

**选型**：月之暗面 `moonshot-v1-8k`，开启 `web_search` 工具

**理由**：
- 国内备案，调用稳定无需翻墙
- 自带联网搜索，能查当天最新热梗
- API 兼容 OpenAI 格式，接入简单
- 中文语料训练充分，网络用语理解能力强

### 2.5 本地缓存：Room + 文件系统

- 热梗查询结果缓存到 Room 数据库（同词 24h 内不重复请求）
- 表情包图片本地缓存到私有目录（避免重复下载）

### 2.6 配套图片入库 App

独立 Android App（或同一 APK 内的 Activity），用于：
- 批量选择/拍摄图片上传
- 手动添加标签（用于意义不明的表情包）
- 触发云端向量化入库流程
- 管理已入库的表情包（预览/删除/重新标注）

---

## 3. 整体架构

```
┌──────────────────────────────────────────────────────────┐
│                    Android 设备                           │
│                                                          │
│  ┌─────────────────────────────────────────────────────┐ │
│  │              MemeIME (InputMethodService)            │ │
│  │                                                      │ │
│  │  ┌──────────────┐   ┌──────────────────────────┐   │ │
│  │  │  键盘主体 UI  │   │    表情候选栏 (Compose)   │   │ │
│  │  │  (Compose)   │   │  [GIF] [图1] [图2] [图3] │   │ │
│  │  └──────┬───────┘   └──────────┬───────────────┘   │ │
│  │         │                      │                    │ │
│  │  ┌──────▼──────────────────────▼───────────────┐   │ │
│  │  │              IME 核心引擎                     │   │ │
│  │  │  • 拼音转换 & 候选词                          │   │ │
│  │  │  • 输入状态管理                               │   │ │
│  │  │  • 停顿检测（1s debounce）                   │   │ │
│  │  │  • 词语选中检测（长按触发热梗查询）             │   │ │
│  │  └──────┬─────────────────────┬────────────────┘   │ │
│  │         │                     │                    │ │
│  │  ┌──────▼──────┐    ┌─────────▼────────┐          │ │
│  │  │ 表情匹配模块 │    │  热梗查询模块     │          │ │
│  │  │             │    │                  │          │ │
│  │  │ 文本→向量   │    │  Kimi API        │          │ │
│  │  │    ↓        │    │  (联网搜索)       │          │ │
│  │  │ 查 Qdrant   │    │                  │          │ │
│  │  │    ↓        │    │  Room 缓存层      │          │ │
│  │  │ 返回图片URL  │    │                  │          │ │
│  │  └──────┬──────┘    └─────────┬────────┘          │ │
│  │         │                     │                    │ │
│  │  ┌──────▼─────────────────────▼────────────────┐  │ │
│  │  │          本地缓存层                           │  │ │
│  │  │  Room DB（热梗缓存）+ 文件缓存（表情图片）     │  │ │
│  │  └─────────────────────────────────────────────┘  │ │
│  └─────────────────────────────────────────────────────┘ │
│                                                          │
│  ┌─────────────────────────────────────────────────────┐ │
│  │         配套管理 App（表情包入库）                    │ │
│  │  批量上传 → 标签标注 → 触发入库 → 管理表情库          │ │
│  └─────────────────────────────────────────────────────┘ │
└──────────────────────────────────────────────────────────┘
                              │
                    ┌─────────▼──────────┐
                    │   国内云服务器 (ECS) │
                    │                    │
                    │  ┌──────────────┐  │
                    │  │ 入库服务      │  │
                    │  │ (FastAPI)    │  │
                    │  │              │  │
                    │  │ PaddleOCR    │  │
                    │  │ FFmpeg抽帧   │  │
                    │  │ 通义VL描述   │  │
                    │  │ Embedding化  │  │
                    │  │     ↓        │  │
                    │  │   Qdrant     │  │
                    │  └──────────────┘  │
                    │                    │
                    │  ┌──────────────┐  │
                    │  │ 检索服务      │  │
                    │  │ (FastAPI)    │  │
                    │  │              │  │
                    │  │ 文本→向量    │  │
                    │  │ Qdrant检索   │  │
                    │  │ 返回图片URL  │  │
                    │  └──────────────┘  │
                    └────────────────────┘
```

---

## 4. 目录结构

```
MemeIME/
├── app/
│   ├── src/main/
│   │   ├── java/com/memeime/
│   │   │   ├── ime/
│   │   │   │   ├── MemeInputMethodService.kt    # IME 主服务入口
│   │   │   │   ├── ImeState.kt                 # 输入状态数据类
│   │   │   │   └── PinyinEngine.kt             # 拼音转换封装
│   │   │   │
│   │   │   ├── ui/
│   │   │   │   ├── keyboard/
│   │   │   │   │   ├── KeyboardView.kt         # 键盘主体 Compose UI
│   │   │   │   │   ├── KeyboardViewModel.kt    # 键盘状态管理
│   │   │   │   │   ├── KeyboardTheme.kt        # 主题/颜色系统
│   │   │   │   │   └── keys/
│   │   │   │   │       ├── AlphaKey.kt         # 字母键
│   │   │   │   │       ├── FunctionKey.kt      # 功能键（删除/换行/空格）
│   │   │   │   │       └── NumberKey.kt        # 数字/符号键
│   │   │   │   │
│   │   │   │   ├── candidate/
│   │   │   │   │   ├── CandidateBar.kt         # 拼音候选词条栏
│   │   │   │   │   └── MemeBar.kt              # 表情候选栏（停顿触发）
│   │   │   │   │
│   │   │   │   └── slang/
│   │   │   │       └── SlangCard.kt            # 热梗解释弹出卡片
│   │   │   │
│   │   │   ├── meme/
│   │   │   │   ├── MemeRepository.kt           # 表情匹配入口
│   │   │   │   ├── MemeSearchService.kt        # 调用云端检索 API
│   │   │   │   ├── MemeCache.kt                # 本地图片缓存管理
│   │   │   │   └── model/
│   │   │   │       └── MemeResult.kt           # 表情匹配结果数据类
│   │   │   │
│   │   │   ├── slang/
│   │   │   │   ├── SlangRepository.kt          # 热梗查询入口
│   │   │   │   ├── KimiApiService.kt           # Kimi API 调用
│   │   │   │   └── model/
│   │   │   │       └── SlangExplanation.kt     # 热梗解释数据类
│   │   │   │
│   │   │   ├── data/
│   │   │   │   ├── db/
│   │   │   │   │   ├── AppDatabase.kt          # Room 数据库
│   │   │   │   │   ├── SlangCacheDao.kt        # 热梗缓存 DAO
│   │   │   │   │   └── SlangCacheEntity.kt     # 热梗缓存实体
│   │   │   │   └── prefs/
│   │   │   │       └── UserPrefs.kt            # 用户设置（DataStore）
│   │   │   │
│   │   │   └── manager/
│   │   │       ├── ManagerActivity.kt          # 表情库管理入口 Activity
│   │   │       ├── UploadActivity.kt           # 批量上传表情包
│   │   │       ├── LabelActivity.kt            # 标注界面
│   │   │       └── ManagerViewModel.kt
│   │   │
│   │   ├── res/
│   │   │   ├── xml/
│   │   │   │   └── method.xml                  # IME 声明（必须）
│   │   │   └── values/
│   │   │       └── strings.xml
│   │   │
│   │   └── AndroidManifest.xml
│   │
│   └── build.gradle.kts
│
├── backend/                                    # 云端服务（Python）
│   ├── ingest/
│   │   ├── main.py                             # 入库服务 FastAPI
│   │   ├── ocr.py                              # PaddleOCR 封装
│   │   ├── gif_extract.py                      # GIF 抽帧
│   │   ├── vl_describe.py                      # 通义VL图片描述
│   │   └── embed.py                            # Embedding 向量化
│   │
│   ├── search/
│   │   ├── main.py                             # 检索服务 FastAPI
│   │   └── vector_search.py                    # Qdrant 检索封装
│   │
│   ├── docker-compose.yml                      # Qdrant + 服务编排
│   └── requirements.txt
│
├── gradle/
├── build.gradle.kts
└── settings.gradle.kts
```

---

## 5. UI 设计规范

> **核心原则**：UI 是这个输入法的重要竞争力，要求精致、现代、有设计感，绝不能是默认的 Material Design 堆砌。

### 5.1 设计风格

**方向**：暗色调极简主义 + 磨砂玻璃质感（Glassmorphism）

参考审美：
- 按键：磨砂玻璃效果，轻微圆角，按下有弹性缩放动画
- 背景：深色半透明，隐约透出当前 App 的内容
- 表情候选栏：水平滑动，卡片式展示，GIF 自动播放
- 热梗卡片：从底部弹出，毛玻璃背景，排版精致

### 5.2 颜色系统（Compose Theme）

```kotlin
// KeyboardTheme.kt
object MemeImeColors {
    // 背景
    val keyboardBg = Color(0xCC1A1A2E)        // 深蓝黑，70% 不透明
    val keyBg = Color(0x33FFFFFF)              // 白色 20% 透明（磨砂键）
    val keyBgPressed = Color(0x55FFFFFF)       // 按下态更亮
    val keyBgSpecial = Color(0x22FFFFFF)       // 空格/删除等特殊键

    // 文字
    val keyText = Color(0xFFE8E8E8)            // 主键文字
    val keyTextSecondary = Color(0xFF9999AA)   // 次要标注
    val candidateText = Color(0xFFFFFFFF)      // 候选词
    val candidateHighlight = Color(0xFF6C63FF) // 选中候选词（紫色强调）

    // 功能色
    val accent = Color(0xFF6C63FF)             // 主强调色：紫罗兰
    val accentSecondary = Color(0xFFFF6584)    // 次强调色：珊瑚粉（表情推荐指示）
    val success = Color(0xFF43E97B)            // 成功/已缓存
    val cardBg = Color(0xDD1E1E3F)             // 热梗卡片背景
}
```

### 5.3 尺寸与间距规范

```kotlin
object MemeImeDimens {
    val keyHeight = 46.dp                  // 标准键高
    val keyCornerRadius = 10.dp            // 键圆角
    val keyHorizontalPadding = 3.dp        // 键间距（水平）
    val keyVerticalPadding = 5.dp          // 键间距（垂直）
    val keyboardHorizontalPadding = 4.dp   // 键盘左右边距

    val candidateBarHeight = 40.dp         // 候选词栏高度
    val memeBarHeight = 88.dp             // 表情候选栏高度
    val memeCardWidth = 80.dp             // 表情卡片宽度
    val memeCardCorner = 12.dp            // 表情卡片圆角

    val slangCardCorner = 20.dp           // 热梗卡片圆角（顶部）
    val slangCardPadding = 20.dp          // 热梗卡片内边距
}
```

### 5.4 动画规范

```kotlin
// 所有动画均使用 Compose 动画 API
// 原则：快进慢出，物理感强

// 按键按下
keyPress: scale(0.92) + duration(80ms) + EaseOut
keyRelease: scale(1.0) + duration(120ms) + Spring(stiffness=400)

// 表情候选栏出现
memeBarSlideIn: slideInVertically(from=bottom) + duration(280ms) + EaseOutCubic
memeCardAppear: fadeIn + scaleIn(0.85→1.0) + staggerDelay(30ms per card)

// 热梗卡片
slangCardSlideUp: slideInVertically + duration(320ms) + Spring(damping=0.8)
slangCardDismiss: slideOutVertically + duration(200ms)

// Loading 状态
shimmer: 横向光扫效果，颜色从 0x20FFFFFF → 0x50FFFFFF

// 表情栏 GIF：使用 Coil 库自动播放
```

### 5.5 键盘布局结构（Compose 层级）

```
Column {
    // 层 1：表情候选栏（条件显示，停顿1s后出现）
    AnimatedVisibility(showMemeBar) {
        MemeBar()   // 高度 88dp，水平滚动
    }

    // 层 2：候选词栏（始终显示）
    CandidateBar()  // 高度 40dp

    // 层 3：键盘主体
    KeyboardBody()  // 4行按键

    // 层 4：底部工具栏（可选）
    BottomToolbar() // Emoji快捷键、设置入口等
}
```

### 5.6 表情候选栏 MemeBar 设计

```
┌────────────────────────────────────────────────┐  ← 88dp
│  ✨ │ [GIF] │ [图片] │ [图片] │ [图片] │ [+更多] │
│     │  80dp │  80dp  │  80dp  │  80dp  │        │
│     │ 圆角卡 │ 圆角卡  │ 圆角卡  │ 圆角卡  │        │
└────────────────────────────────────────────────┘
  指示       ← 可横向滑动，最多展示 20 个匹配结果 →
  图标
```

- 左侧 `✨` 图标指示这是 AI 推荐
- 每个卡片 80×72dp，圆角 12dp，磨砂背景
- GIF 自动播放（Coil GIF 支持）
- 点击表情 → 直接发送到输入框（`currentInputConnection.commitImage()`）
- 长按表情 → 弹出操作菜单（复制/删除/查看原图）
- 右侧"更多"展开全屏表情库

### 5.7 热梗卡片 SlangCard 设计

```
┌─────────────────────────────────────┐
│                               [ × ] │  ← 关闭按钮
│  「蚌埠住了」                         │  ← 词语标题，大字
│  ─────────────────────────────────  │
│  📖 含义                             │
│  "绷不住了"的谐音梗，表示无法保持      │
│  冷静或淡定                           │
│                                     │
│  🎯 来源                             │
│  源自 B 站弹幕文化，因"绷"与"蚌"       │
│  谐音走红...                          │
│                                     │
│  💬 用法示例                          │
│  A：今天又加班到12点                  │
│  B：蚌埠住了，辞职吧                  │
│                                     │
│  🕐 流行时间：约 2021 年至今          │
└─────────────────────────────────────┘
```

---

## 6. 模块详细设计

### 6.1 输入法核心 (IME Core)

#### MemeInputMethodService.kt

```kotlin
class MemeInputMethodService : InputMethodService() {

    // Compose 入口：onCreateInputView 返回 ComposeView
    override fun onCreateInputView(): View {
        return ComposeView(this).apply {
            setContent {
                MemeImeTheme {
                    KeyboardRoot(
                        viewModel = keyboardViewModel,
                        onKeyPress = ::handleKeyPress,
                        onMemeSelected = ::commitMeme,
                        onSlangQuery = ::showSlangCard,
                    )
                }
            }
        }
    }

    // 输入事件处理
    private fun handleKeyPress(key: KeyEvent) { ... }

    // 提交表情到目标 App
    private fun commitMeme(meme: MemeResult) {
        val inputConnection = currentInputConnection ?: return
        // 发送图片 URI
        val uri = FileProvider.getUriForFile(...)
        InputConnectionCompat.commitContent(inputConnection, ...)
    }
}
```

#### 停顿检测机制

```kotlin
// KeyboardViewModel.kt
private val debounceJob: Job? = null
private val DEBOUNCE_MS = 1000L

fun onTextChanged(text: String) {
    currentText = text
    debounceJob?.cancel()
    debounceJob = viewModelScope.launch {
        delay(DEBOUNCE_MS)
        // 1 秒无新输入，触发表情搜索
        triggerMemeSearch(text)
    }
}
```

#### 长按词语检测

```kotlin
// 候选词被选中后，对其监听长按
// 或在已上屏的文字区域长按（使用 InputConnection.getTextBeforeCursor）
fun onCandidateWordLongPress(word: String) {
    showSlangCard(word)
}
```

### 6.2 表情匹配模块

#### 搜索调用链

```kotlin
// MemeSearchService.kt
suspend fun searchMemes(text: String): List<MemeResult> {
    val response = apiService.searchMemes(
        SearchRequest(
            text = text,
            top_k = 8,           // 最多返回 8 个
            threshold = 0.65f    // 相似度阈值，低于此不展示
        )
    )
    return response.results.map { it.toMemeResult() }
}
```

#### 云端检索 API（Android 侧调用）

```
POST https://your-server.com/search
Content-Type: application/json
Authorization: Bearer {YOUR_SEARCH_TOKEN}

{
  "text": "这个人真的很烦",
  "top_k": 8,
  "threshold": 0.65
}

Response:
{
  "results": [
    {
      "id": "abc123",
      "url": "https://your-cdn.com/memes/abc123.gif",
      "score": 0.89,
      "thumbnail_url": "https://your-cdn.com/thumbs/abc123.jpg",
      "labels": ["无语", "烦躁"]
    }
  ]
}
```

#### MemeBar 展示逻辑

```kotlin
// MemeBar.kt (Compose)
@Composable
fun MemeBar(
    memes: List<MemeResult>,
    isLoading: Boolean,
    onMemeClick: (MemeResult) -> Unit,
    onMemeLongPress: (MemeResult) -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Loading 态：显示 shimmer 占位卡
        if (isLoading) {
            items(4) { ShimmerMemeCard() }
        } else {
            items(memes) { meme ->
                MemeCard(
                    meme = meme,
                    onClick = { onMemeClick(meme) },
                    onLongPress = { onMemeLongPress(meme) }
                )
            }
        }
    }
}

@Composable
fun MemeCard(meme: MemeResult, ...) {
    AsyncImage(
        model = ImageRequest.Builder(LocalContext.current)
            .data(meme.url)
            .decoderFactory(GifDecoder.Factory()) // Coil GIF 支持
            .build(),
        modifier = Modifier
            .size(width = 80.dp, height = 72.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MemeImeColors.keyBg)
            .combinedClickable(
                onClick = { onClick() },
                onLongClick = { onLongPress() }
            )
    )
}
```

### 6.3 AI 热梗查询模块

#### Kimi API 调用

```kotlin
// KimiApiService.kt
private val client = OkHttpClient.Builder()
    .connectTimeout(10, TimeUnit.SECONDS)
    .readTimeout(30, TimeUnit.SECONDS)
    .build()

suspend fun querySlang(word: String): SlangExplanation {
    // 先查本地缓存
    val cached = slangCacheDao.getByWord(word)
    if (cached != null && !cached.isExpired()) {
        return cached.toExplanation()
    }

    // 调用 Kimi API
    val requestBody = buildKimiRequest(word)
    val response = client.newCall(requestBody).execute()
    val explanation = parseResponse(response)

    // 写入缓存（24h 有效期）
    slangCacheDao.insert(explanation.toCacheEntity())

    return explanation
}

private fun buildSystemPrompt() = """
你是一个专门解释中文网络用语的助手。
用简洁口语化的方式回答，总字数不超过 150 字。
回复格式必须是 JSON，字段如下：
{
  "meaning": "一句话含义",
  "origin": "来源出处",
  "example": "对话示例（A说/B说格式）",
  "period": "大概流行时间"
}
不要输出 JSON 以外的任何内容。
""".trimIndent()

private fun buildUserPrompt(word: String) = "请解释「$word」"
```

#### 缓存策略

```kotlin
// SlangCacheEntity.kt
@Entity(tableName = "slang_cache")
data class SlangCacheEntity(
    @PrimaryKey val word: String,
    val meaning: String,
    val origin: String,
    val example: String,
    val period: String,
    val createdAt: Long = System.currentTimeMillis(),
    val expireAfterMs: Long = 24 * 60 * 60 * 1000L  // 24 小时
) {
    fun isExpired() = System.currentTimeMillis() > createdAt + expireAfterMs
}
```

#### SlangCard UI

```kotlin
// SlangCard.kt
@Composable
fun SlangCard(
    explanation: SlangExplanation,
    onDismiss: () -> Unit,
) {
    // BottomSheet 风格，从底部滑入
    Box(modifier = Modifier.fillMaxSize()) {
        // 背景遮罩
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.4f))
                .clickable { onDismiss() }
        )
        // 卡片主体
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(horizontal = 8.dp),
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            colors = CardDefaults.cardColors(containerColor = MemeImeColors.cardBg)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                SlangTitle(word = explanation.word)
                SlangSection(icon = "📖", title = "含义", content = explanation.meaning)
                SlangSection(icon = "🎯", title = "来源", content = explanation.origin)
                SlangSection(icon = "💬", title = "用法示例", content = explanation.example)
                SlangSection(icon = "🕐", title = "流行时间", content = explanation.period)
            }
        }
    }
}
```

### 6.4 图片入库管道（配套管理 App）

#### 入库流程（用户侧）

```
1. 打开管理 App → 点击"批量上传"
2. 选择相册图片（支持多选，包含 GIF）
3. 每张图片显示缩略图 + 输入标签框
   - 预置情绪标签：[无语][笑死][破防][尴尬][赞][怒][悲][蚌埠住了][好耶]...
   - 支持自由输入标签，回车确认
4. 点击"开始入库"→ 上传到云端服务
5. 进度条展示每张图处理状态
6. 完成后展示入库成功数量
```

#### 云端入库服务（Python FastAPI）

```python
# backend/ingest/main.py

@app.post("/ingest")
async def ingest_image(
    file: UploadFile,
    labels: List[str],  # 用户标签
    user_token: str,    # 简单鉴权
):
    # Step 1: 保存图片到 OSS/本地存储
    image_url = await save_to_storage(file)

    # Step 2: GIF 处理 - 抽取关键帧
    frames = []
    if file.content_type == "image/gif":
        frames = await extract_gif_frames(file, count=3)  # 首/中/末帧
    else:
        frames = [file]

    # Step 3: 通义VL 描述图片内容
    vl_descriptions = []
    for frame in frames:
        desc = await qwen_vl_describe(frame)
        vl_descriptions.append(desc)
    combined_description = " | ".join(vl_descriptions)

    # Step 4: OCR 提取图中文字
    ocr_text = await paddleocr_extract(frames[0])

    # Step 5: 合并所有文本信息
    full_text = f"{combined_description} {ocr_text} {' '.join(labels)}"

    # Step 6: 向量化
    embedding = await get_embedding(full_text)

    # Step 7: 存入 Qdrant
    await qdrant_client.upsert(
        collection_name="memes",
        points=[PointStruct(
            id=generate_id(),
            vector=embedding,
            payload={
                "url": image_url,
                "labels": labels,
                "description": combined_description,
                "ocr_text": ocr_text,
                "created_at": datetime.now().isoformat(),
            }
        )]
    )
    return {"status": "ok", "url": image_url}
```

#### 通义VL 描述实现

```python
# backend/ingest/vl_describe.py
import dashscope
from dashscope import MultiModalConversation

async def qwen_vl_describe(image_path: str) -> str:
    """使用通义千问VL描述图片内容和情绪语境"""
    messages = [{
        "role": "user",
        "content": [
            {"image": image_path},
            {"text": """请用20-40字描述这张图片的：
1. 画面内容（人物/动作/表情）
2. 传达的情绪或态度
3. 适合在什么对话场景使用
只输出描述文字，不要编号。"""}
        ]
    }]
    response = MultiModalConversation.call(
        model='qwen-vl-max',
        messages=messages,
        api_key=DASHSCOPE_API_KEY,
    )
    return response.output.choices[0].message.content[0]['text']
```

---

## 7. 后端服务设计

### 7.1 部署架构

```yaml
# docker-compose.yml
version: '3.8'
services:
  qdrant:
    image: qdrant/qdrant:latest
    ports:
      - "6333:6333"
    volumes:
      - ./qdrant_data:/qdrant/storage

  ingest-service:
    build: ./ingest
    ports:
      - "8001:8001"
    environment:
      - DASHSCOPE_API_KEY=${DASHSCOPE_API_KEY}
      - QDRANT_HOST=qdrant
    depends_on:
      - qdrant

  search-service:
    build: ./search
    ports:
      - "8002:8002"
    environment:
      - DASHSCOPE_API_KEY=${DASHSCOPE_API_KEY}
      - QDRANT_HOST=qdrant
    depends_on:
      - qdrant
```

### 7.2 Qdrant Collection 初始化

```python
# 首次运行时执行
await qdrant_client.create_collection(
    collection_name="memes",
    vectors_config=VectorParams(
        size=1536,        # text-embedding-v3 维度
        distance=Distance.COSINE
    )
)
```

### 7.3 检索服务

```python
# backend/search/main.py
@app.post("/search")
async def search_memes(request: SearchRequest):
    # 文本向量化
    query_embedding = await get_embedding(request.text)

    # Qdrant 检索
    results = await qdrant_client.search(
        collection_name="memes",
        query_vector=query_embedding,
        limit=request.top_k,
        score_threshold=request.threshold,
    )

    return {
        "results": [
            {
                "id": str(r.id),
                "url": r.payload["url"],
                "score": r.score,
                "labels": r.payload.get("labels", []),
            }
            for r in results
        ]
    }
```

### 7.4 API 安全

- 简单 Token 鉴权（个人使用无需复杂 OAuth）
- Token 存储在 Android DataStore，不写入代码
- 服务器仅监听指定端口，防火墙限制来源 IP（可选）

---

## 8. 所有依赖与 API 配置

### 8.1 Android 端依赖（build.gradle.kts）

```kotlin
dependencies {
    // Compose
    implementation(platform("androidx.compose:compose-bom:2024.05.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.activity:activity-compose:1.9.0")

    // 图片加载（含 GIF 支持）
    implementation("io.coil-kt:coil-compose:2.6.0")
    implementation("io.coil-kt:coil-gif:2.6.0")

    // 网络
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")

    // 数据库
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    kapt("androidx.room:room-compiler:2.6.1")

    // 设置存储
    implementation("androidx.datastore:datastore-preferences:1.1.1")

    // 协程
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.0")

    // ViewModel
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.0")

    // JSON
    implementation("com.google.code.gson:gson:2.10.1")
}
```

### 8.2 Python 后端依赖（requirements.txt）

```
fastapi==0.111.0
uvicorn==0.30.0
qdrant-client==1.9.0
dashscope==1.19.0        # 通义千问 SDK
paddleocr==2.7.3         # PaddleOCR
paddlepaddle==2.6.1
Pillow==10.3.0
python-multipart==0.0.9  # 文件上传
httpx==0.27.0
python-dotenv==1.0.1
```

### 8.3 API 密钥配置

#### Android 端（local.properties，不提交 git）
```properties
SEARCH_API_URL=https://your-server.com
SEARCH_API_TOKEN=your_search_token
KIMI_API_KEY=sk-xxxxxxxx
```

#### 服务器端（.env，不提交 git）
```env
DASHSCOPE_API_KEY=sk-xxxxxxxx      # 通义千问（VL + Embedding）
INGEST_TOKEN=your_ingest_token     # 入库鉴权 Token
SEARCH_TOKEN=your_search_token     # 检索鉴权 Token
STORAGE_PATH=/data/meme_images     # 图片存储路径
```

### 8.4 第三方平台注册

| 平台 | 用途 | 注册地址 | 费用估算 |
|------|------|----------|----------|
| 阿里云 DashScope | 通义VL + Embedding | dashscope.aliyun.com | 有免费额度，个人用量极低 |
| 月之暗面 Kimi | 热梗查询 | platform.moonshot.cn | 有免费额度 |
| 阿里云/腾讯云 ECS | 部署后端 + Qdrant | 按需选购 | 最低配 2核4G 约 60元/月 |

---

## 9. 开发阶段与任务拆解

### Phase 1：基础 IME（目标：能打字）

**预计耗时**：2-3 周

```
任务 1.1：Android 项目初始化
- 创建项目，配置 Kotlin + Compose
- 配置 AndroidManifest.xml 的 IME 声明
- 编写 method.xml（输入法 subtypes）

任务 1.2：MemeInputMethodService 骨架
- 继承 InputMethodService
- onCreateInputView 返回 ComposeView
- 基本输入事件转发

任务 1.3：键盘 UI（Compose）
- 26键字母键盘布局
- 数字/符号键盘（切换）
- 删除、换行、空格等功能键
- 按键按下动画（scale + haptic）
- 主题系统（颜色/尺寸规范见第5章）

任务 1.4：候选词栏
- 拼音转候选词（接入 pinyin 库）
- CandidateBar Compose 组件
- 候选词点击上屏

任务 1.5：基础验证
- 安装到手机，能在微信/其他 App 正常打字
- 候选词正确展示
```

### Phase 2：表情匹配功能（目标：打字出表情）

**预计耗时**：2-3 周

```
任务 2.1：后端服务搭建
- 云服务器配置
- Docker 部署 Qdrant
- 部署入库服务（ingest）
- 部署检索服务（search）
- 接口联调测试

任务 2.2：表情包入库管道
- 通义VL 图片描述接口
- PaddleOCR 文字提取
- GIF 抽帧（FFmpeg）
- Embedding 向量化
- Qdrant 存储

任务 2.3：管理 App UI
- 批量图片选择界面
- 标签输入界面（含预置标签）
- 上传进度展示
- 表情库管理（列表/删除）

任务 2.4：Android IME 侧接入
- MemeSearchService（HTTP 调用检索 API）
- 停顿检测（1s debounce）
- MemeBar Compose 组件（含 GIF 播放）
- 表情点击提交（commitContent）
- 本地图片缓存

任务 2.5：联调测试
- 上传 20 张测试图片
- 验证打字后表情推荐准确度
- 调整相似度阈值
```

### Phase 3：热梗查询功能（目标：长按查梗）

**预计耗时**：1 周

```
任务 3.1：Kimi API 接入
- KimiApiService 实现
- System Prompt 调优
- JSON 响应解析

任务 3.2：Room 缓存层
- 数据库建表
- DAO 实现
- 缓存读写逻辑（24h 过期）

任务 3.3：SlangCard UI
- 底部弹出卡片 Compose 组件
- 数据加载 Loading 状态
- 滑动关闭手势
- 排版精致（见第5章设计稿）

任务 3.4：触发机制
- 候选词长按事件
- 已上屏文字选中触发（可选，后续迭代）
```

### Phase 4：打磨与优化（目标：好用）

**预计耗时**：持续迭代

```
- 键盘皮肤切换（深色/浅色/自定义背景）
- 表情栏展示逻辑优化（相关度过低不展示）
- 词库扩展（热词更新）
- 性能优化（避免 IME 内存泄漏）
- 手势输入（可选）
- 剪贴板快捷访问（可选）
```

---

## 10. 关键注意事项与已知坑

### 10.1 IME 开发必知

```
⚠️  IME 是 Service，不是 Activity！
    - 不能用 startActivity()，需用 FLAG_ACTIVITY_NEW_TASK
    - 不能直接弹 Dialog，需用 WindowManager 或 Compose Popup

⚠️  Compose + IME 的坑：
    - onCreateInputView 必须返回 View，用 ComposeView 包装
    - ComposeView 在 IME 中要设置 setViewCompositionStrategy(
        ViewCompositionStrategy.DisposeOnDetachedFromWindow)
    - 避免在 IME 中使用 ViewModel.Factory 依赖 ViewModelStoreOwner

⚠️  图片提交到其他 App：
    - 必须用 ContentProvider（FileProvider）暴露图片 URI
    - 目标 App 不一定支持 commitContent（微信支持，部分 App 不支持）
    - 不支持时降级到复制图片到剪贴板的方案

⚠️  权限问题：
    - READ_EXTERNAL_STORAGE（选图片用）
    - INTERNET（联网查询）
    - VIBRATE（按键震动）
    - 不需要申请特殊权限，但 IME 需要用户手动在设置中启用
```

### 10.2 网络请求注意事项

```
⚠️  IME 中的网络请求必须在协程/子线程中执行
    - 用 lifecycleScope 或 viewModelScope
    - IME 没有 lifecycleScope，需自己创建 CoroutineScope

⚠️  停顿检测的防抖：
    - 用户快速删改文字时要及时取消上一次搜索请求
    - debounceJob?.cancel() 在每次文字变化时调用

⚠️  表情图片 URL 安全：
    - 服务器响应的 URL 需要验证来源，防止 SSRF
    - Coil 加载图片时配置允许的域名白名单
```

### 10.3 表情匹配准确度调优

```
建议入库时的标签策略：
- 每张图至少打 2-3 个标签
- 标签用场景描述而非情绪名词，效果更好
  ✅ "说到一半突然沉默" "对方说了傻话" "不知道说什么好"
  ❌ "无语" "尴尬"（太泛）

相似度阈值建议：
- 开发阶段从 0.60 开始测试
- 结果太多/不准：提高到 0.70-0.75
- 结果太少：降低到 0.55
- 个人表情库数量少时，阈值可以适当降低

GIF 多帧描述策略：
- 合并首帧+末帧描述效果优于只取一帧
- 如果 VL 描述差异很大，取情绪色彩更强的那帧
```

### 10.4 Android 版本兼容

```
commitContent（发送图片）：
- 完整支持需要 Android 7.1 (API 25) + EditorInfo.MIME_TYPES
- 微信、QQ 等主流 App 已支持
- 降级方案：写入剪贴板后提示用户手动粘贴

Compose + IME：
- 推荐最低支持 Android 8.0 (API 26)
- 更低版本 Compose 有已知 Bug
```

### 10.5 个人使用注意

```
由于是个人专用 App：
- 签名用 Debug 签名即可，无需 Release 签名
- 后端 Token 可以写死在 local.properties（不提交 git）
- 服务器可以用家里闲置机器或最低配 ECS
- 表情库入库可以分批做，不急着一次处理完
```

---

## 附录：Claude Code 开发提示

每次开始一个新的开发任务时，建议给 Claude Code 的上下文结构：

```
1. 粘贴本文档的"整体架构"章节（第3章）
2. 粘贴当前任务对应的"模块详细设计"小节（第6章）
3. 粘贴"UI 设计规范"（第5章）- 有 UI 工作时
4. 说明当前已完成的代码结构
5. 明确本次任务目标
```

**给 Claude Code 的 UI 开发指令模板**：
```
参考 UI 规范中的颜色系统（MemeImeColors）和动画规范，
实现 [组件名] Compose 组件。
要求：
- 深色磨砂玻璃风格，使用规范中定义的颜色变量
- 按键/卡片有弹性动画（spring）
- 代码完整可运行，包含 @Preview
```
