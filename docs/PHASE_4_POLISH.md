# Phase 4：打磨与优化

---

## 1. 阶段目标与验收标准

### 目标

在前三阶段功能完整的基础上，全面提升用户体验。覆盖主题切换、动画细节、性能优化、异常处理、多设备适配等。

### 验收标准（可测试的具体行为）

1. **深色/浅色主题切换**：键盘底部工具栏有主题切换入口，切换后在 300ms 内完成颜色过渡
2. **表情栏展示逻辑优化**：无意义短输入（<2 字）不触发表情搜索；表情栏出现后 5 秒无交互自动收起
3. **按键声音支持**：系统键盘音效设置生效（跟随系统设置）
4. **键盘高度自适应**：不同屏幕密度和尺寸下键盘比例合理（占屏幕 35-45%）
5. **连续输入不卡顿**：快速打字时帧率保持 60fps（通过开发者选项 GPU 渲染分析验证）
6. **词库热词更新**：可从 assets 中加载扩展词库，或通过剪贴板检测新增热词
7. **剪贴板快捷访问**：长按粘贴按钮弹出剪贴板历史（最近 10 条）
8. **IME 内存稳定**：连续使用 30 分钟内存增长不超过 20MB（通过 Android Profiler 验证）
9. **表情栏长按菜单**：长按 MemeCard 弹出操作菜单（复制/删除/查看原图）

---

## 2. 前置条件

### 2.1 依赖 Phase 3 的产出

- 完整输入法功能（打字 + 表情匹配 + 热梗查询）
- Room 数据库已搭建
- MemeCache 本地图片缓存已实现
- 后端服务正常运行

### 2.2 环境/工具准备

| 项目 | 说明 |
|------|------|
| Android Studio Profiler | 内存/CPU 分析 |
| 开发者选项 → GPU 呈现模式 | 帧率检测 |
| 多台测试设备（可选） | 不同屏幕尺寸/密度验证 |

---

## 3. 任务列表

Phase 4 的任务之间独立性较强，可并行进行：

| 序号 | 任务 | 涉及文件 | 复杂度 | 优先级 |
|------|------|----------|--------|--------|
| 4.1 | 浅色主题支持 | `KeyboardTheme.kt`, `UserPrefs.kt` | 中等 | P0 |
| 4.2 | 表情栏交互优化 | `MemeBar.kt`, `KeyboardViewModel.kt` | 中等 | P0 |
| 4.3 | 长按表情操作菜单 | `MemeBar.kt`, `MemeInputMethodService.kt` | 中等 | P1 |
| 4.4 | 键盘音效 | `MemeInputMethodService.kt` | 简单 | P1 |
| 4.5 | 词库扩展 | `PinyinEngine.kt`, assets/ | 中等 | P1 |
| 4.6 | 剪贴板快捷访问 | `ClipboardHelper.kt`, UI 组件 | 中等 | P2 |
| 4.7 | 性能优化 + 内存排查 | 多文件 | 复杂 | P0 |
| 4.8 | 屏幕适配 | `KeyboardTheme.kt`, `KeyboardView.kt` | 中等 | P1 |
| 4.9 | 手势输入（可选） | `GestureInputEngine.kt` | 复杂 | P2 |
| 4.10 | 键盘底部工具栏 | `BottomToolbar.kt`, `KeyboardView.kt` | 中等 | P1 |

---

## 4. 每个任务的详细实现说明

### 任务 4.1：浅色主题支持

#### 目标

在深色主题基础上新增浅色主题，用户可通过底部工具栏按钮切换。

#### 文件清单

| 文件 | 操作 |
|------|------|
| `app/src/main/.../ui/keyboard/KeyboardTheme.kt` | 修改（添加浅色颜色 + Theme 枚举） |
| `app/src/main/.../ui/keyboard/KeyboardRoot` | 修改（包一层 MemeImeTheme） |

#### KeyboardTheme.kt 修改

```kotlin
enum class MemeImeThemeMode {
    Dark,
    Light,
}

class MemeImeColorSet(
    val keyboardBg: Color,
    val keyBg: Color,
    val keyBgPressed: Color,
    val keyBgSpecial: Color,
    val cardBg: Color,
    val candidateBarBg: Color,
    val keyText: Color,
    val keyTextSecondary: Color,
    val candidateText: Color,
    val candidateHighlight: Color,
    val accent: Color,
    val accentSecondary: Color,
    val success: Color,
    val divider: Color,
    val keyStroke: Color,
) {
    companion object {
        val Dark = MemeImeColorSet(
            keyboardBg = Color(0xCC1A1A2E),
            keyBg = Color(0x33FFFFFF),
            keyBgPressed = Color(0x55FFFFFF),
            keyBgSpecial = Color(0x22FFFFFF),
            cardBg = Color(0xDD1E1E3F),
            candidateBarBg = Color(0xBB12122A),
            keyText = Color(0xFFE8E8E8),
            keyTextSecondary = Color(0xFF9999AA),
            candidateText = Color(0xFFFFFFFF),
            candidateHighlight = Color(0xFF6C63FF),
            accent = Color(0xFF6C63FF),
            accentSecondary = Color(0xFFFF6584),
            success = Color(0xFF43E97B),
            divider = Color(0x22FFFFFF),
            keyStroke = Color(0x15FFFFFF),
        )

        val Light = MemeImeColorSet(
            keyboardBg = Color(0xFFF0F0F5),
            keyBg = Color(0xFFFFFFFF),
            keyBgPressed = Color(0xFFE0E0E8),
            keyBgSpecial = Color(0xFFE8E8EF),
            cardBg = Color(0xFFFFFFFF),
            candidateBarBg = Color(0xFFE8E8EF),
            keyText = Color(0xFF1A1A2E),
            keyTextSecondary = Color(0xFF888899),
            candidateText = Color(0xFF1A1A2E),
            candidateHighlight = Color(0xFF6C63FF),       // 保持不变
            accent = Color(0xFF6C63FF),                   // 保持不变
            accentSecondary = Color(0xFFE8435E),          // 略深以适应浅色背景
            success = Color(0xFF38B76B),
            divider = Color(0x22000000),
            keyStroke = Color(0x15000000),
        )
    }
}

// 主题 CompositionLocal
val LocalMemeImeColors = staticCompositionLocalOf { MemeImeColorSet.Dark }
val LocalMemeImeThemeMode = staticCompositionLocalOf { MemeImeThemeMode.Dark }
```

#### MemeImeTheme Composable（包装器）

```kotlin
@Composable
fun MemeImeTheme(
    themeMode: MemeImeThemeMode = MemeImeThemeMode.Dark,
    content: @Composable () -> Unit,
) {
    val colorSet = when (themeMode) {
        MemeImeThemeMode.Dark -> MemeImeColorSet.Dark
        MemeImeThemeMode.Light -> MemeImeColorSet.Light
    }

    // 颜色过渡动画
    val animatedColors = animateColorSet(
        target = colorSet,
        animationSpec = tween(300)
    )

    CompositionLocalProvider(
        LocalMemeImeColors provides animatedColors,
        LocalMemeImeThemeMode provides themeMode,
    ) {
        content()
    }
}
```

#### 现有组件迁移

将原来直接引用 `MemeImeColors` 的地方改为从 CompositionLocal 获取：

```kotlin
// 改前：
color = MemeImeColors.keyText

// 改后：
val colors = LocalMemeImeColors.current
color = colors.keyText
```

这一步是机械性替换，可以用 IDE 的全局替换 + 手动验证。

#### 主题持久化

```kotlin
// UserPrefs.kt 新增
companion object {
    val THEME_MODE_KEY = stringPreferencesKey("theme_mode")
}

val themeMode: Flow<MemeImeThemeMode> = dataStore.data.map { prefs ->
    val mode = prefs[THEME_MODE_KEY] ?: "dark"
    when (mode) {
        "light" -> MemeImeThemeMode.Light
        else -> MemeImeThemeMode.Dark
    }
}

suspend fun setThemeMode(mode: MemeImeThemeMode) {
    dataStore.edit { prefs ->
        prefs[THEME_MODE_KEY] = mode.name.lowercase()
    }
}
```

---

### 任务 4.2：表情栏交互优化

#### 优化项

| 问题 | 优化方案 |
|------|----------|
| 短输入也触发搜索 | 增加最小输入长度检查（<3 个拼音字母不搜索） |
| 表情栏一直不消失 | 表情栏展示后启动 5 秒自动收起定时器 |
| 搜索后马上有新输入 | KeyboardViewModel 中 debounce 已有处理，确认逻辑正确 |
| 无匹配结果空展示 | 结果为空时立即收起表情栏（不是展示空行） |
| 网络慢 Loading 太久 | Loading 10 秒后超时自动收起（静默） |

#### KeyboardViewModel 修改

```kotlin
companion object {
    private const val DEBOUNCE_MS = 1000L
    private const val MIN_PINYIN_LENGTH = 3  // 新增：最少 3 个拼音字母
    private const val MEME_BAR_AUTO_DISMISS_MS = 5000L
}

private var autoDismissJob: Job? = null

private suspend fun triggerMemeSearch(text: String) {
    // 最少拼音长度检查
    if (text.length < MIN_PINYIN_LENGTH) return

    _isMemeLoading.value = true
    _showMemeBar.value = true
    autoDismissJob?.cancel()

    try {
        // 带超时的搜索
        val results = withTimeout(10_000L) {
            memeRepository.search(text)
        }

        if (results.isEmpty()) {
            _showMemeBar.value = false
        } else {
            _memeResults.value = results
            // 5 秒后自动收起
            autoDismissJob = viewModelScope.launch {
                delay(MEME_BAR_AUTO_DISMISS_MS)
                _showMemeBar.value = false
                _memeResults.value = emptyList()
            }
        }
    } catch (e: TimeoutCancellationException) {
        _showMemeBar.value = false  // 超时静默
    } catch (e: Exception) {
        _showMemeBar.value = false
    } finally {
        _isMemeLoading.value = false
    }
}
```

---

### 任务 4.3：长按表情操作菜单

#### 目标

长按 MemeCard 弹出操作菜单：复制到剪贴板 / 从表情库删除 / 查看原图。

#### 实现

```kotlin
// MemeBar.kt 中新增
@Composable
fun MemeCardContextMenu(
    meme: MemeResult,
    onDismiss: () -> Unit,
    onCopy: (MemeResult) -> Unit,
    onDelete: (MemeResult) -> Unit,
    onViewOriginal: (MemeResult) -> Unit,
) {
    // 使用 DropdownMenu 或自定义底部弹出菜单
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .align(Alignment.BottomCenter),
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
        colors = CardDefaults.cardColors(containerColor = MemeImeColors.cardBg)
    ) {
        Column {
            // 菜单项：复制
            MenuItemRow("📋 复制到剪贴板") {
                onCopy(meme)
                onDismiss()
            }
            Divider(color = MemeImeColors.divider)

            // 菜单项：查看原图
            MenuItemRow("🔍 查看原图") {
                onViewOriginal(meme)
                onDismiss()
            }
            Divider(color = MemeImeColors.divider)

            // 菜单项：删除
            MenuItemRow(
                text = "🗑 从表情库删除",
                textColor = MemeImeColors.accentSecondary
            ) {
                onDelete(meme)
                onDismiss()
            }
        }
    }
}
```

#### 删除实现

```kotlin
// 调用后端删除接口
suspend fun deleteMeme(memeId: String): Boolean {
    return try {
        val request = Request.Builder()
            .url("$baseUrl/ingest/$memeId")
            .header("Authorization", "Bearer $token")
            .delete()
            .build()
        client.newCall(request).execute().isSuccessful
    } catch (e: Exception) {
        false
    }
}
```

---

### 任务 4.4：键盘音效

#### 实现

```kotlin
// 在 MemeInputMethodService 的 onKeyPress 中
private fun playKeySound() {
    val am = getSystemService(AUDIO_SERVICE) as AudioManager
    // 播放系统默认键盘音效
    am.playSoundEffect(AudioManager.FX_KEY_CLICK)
    // 注意：系统键盘音效音量跟随"触摸反馈"设置
}
```

调用位置在 AlphaKey 的 `onPress` 回调中：

```kotlin
// 每个按键按下时
onPress: (String) -> Unit = { char ->
    playKeySound()
    // ... handle key press
}
```

注意：
- 不需要自定义音效文件
- `FX_KEY_CLICK` 由系统合成，跟随系统键盘音效设置
- 用户在系统设置中关闭键盘音效时，不要再播放

---

### 任务 4.5：词库扩展

#### 策略

1. 从开源词库扩展 assets 中的拼音词库
2. 支持热更新（从后端下载最新热门词）
3. 用户自造词记录（用户选过不止一次的组合自动加入词库）

#### 扩展词库来源

```
assets/pinyin_dict.txt  ← 基础 5000 词（Phase 1 用的）
assets/pinyin_dict_ext.txt  ← 扩展词库 20000 词（本次添加）
```

建议从以下来源获取：
- [THUOCL](https://github.com/thunlp/THUOCL)：清华大学开放中文词库
- 搜狗/百度输入法的公开词频数据

#### PinyinEngine 修改

```kotlin
class PinyinEngine(context: Context) {

    private val pinyinDict: MutableMap<String, MutableList<WordEntry>> = mutableMapOf()
    private val userDict: MutableMap<String, MutableList<WordEntry>> = mutableMapOf()

    init {
        // 加载基础词库
        loadDictFile(context, "pinyin_dict.txt")
        // 加载扩展词库
        loadDictFile(context, "pinyin_dict_ext.txt")
    }

    fun getCandidates(pinyinInput: String, limit: Int = 20): List<String> {
        // 合并用户词典和系统词典，用户词典优先级更高
        val sysResults = searchDict(pinyinDict, pinyinInput, limit)
        val userResults = searchDict(userDict, pinyinInput, limit)
        return (userResults + sysResults).distinct().take(limit)
    }

    fun addUserWord(pinyin: String, word: String) {
        val entry = WordEntry(word, pinyin, frequency = 100)
        userDict.getOrPut(pinyin) { mutableListOf() }.add(entry)
    }
}
```

---

### 任务 4.6：剪贴板快捷访问

#### 实现方案

```kotlin
class ClipboardHelper(private val context: Context) {

    private val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    private val recentItems = mutableListOf<ClipboardItem>()
    private val maxItems = 10

    data class ClipboardItem(
        val text: String,
        val timestamp: Long,
        val type: String, // "text" | "image"
    )

    fun getRecentItems(): List<ClipboardItem> = recentItems.toList()

    fun copyText(text: String) {
        val clip = ClipData.newPlainText("MemeIME", text)
        clipboard.setPrimaryClip(clip)
        addToRecent(ClipboardItem(text, System.currentTimeMillis(), "text"))
    }

    fun getPrimaryClipText(): String? {
        return clipboard.primaryClip
            ?.getItemAt(0)
            ?.text
            ?.toString()
    }

    private fun addToRecent(item: ClipboardItem) {
        recentItems.removeAll { it.text == item.text }  // 去重并移到最前
        recentItems.add(0, item)
        if (recentItems.size > maxItems) {
            recentItems.removeAt(recentItems.lastIndex)
        }
    }
}
```

#### UI 组件

```kotlin
@Composable
fun ClipboardPopup(
    items: List<ClipboardHelper.ClipboardItem>,
    onItemClick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    // 类似 SlangCard 的底部弹出样式
    // LazyColumn 展示最近 10 条
    // 点击即粘贴到输入框
}
```

---

### 任务 4.7：性能优化 + 内存排查

#### 检查清单

| 检查项 | 方法 | 预期 |
|--------|------|------|
| Compose recomposition 次数 | Layout Inspector → Show Recomposition Counts | 打字时只有键盘区域重组，候选栏不应整栏重组 |
| OOM / 内存泄漏 | Profiler → Memory → 使用 30 分钟后 Dump | 无 Activity/Fragment 泄漏 |
| 网络请求释放 | Network Profiler | 已取消的请求连接被释放 |
| GIF 内存占用 | 多 GIF 同时播放时的内存 | <50MB（LazyRow 自动回收不可见项） |
| Room 主线程操作 | Database Inspector + StrictMode | 所有 Room 操作在 suspend 中 |

#### 已知优化点

```kotlin
// 1. LazyRow key 设置（避免不必要的重组）
items(
    count = memes.size,
    key = { index -> memes[index].id }  // 用 meme id 作为 key
) { index -> ... }

// 2. 大列表使用 derivedStateOf
val filteredCandidates by remember {
    derivedStateOf {
        allCandidates.filter { it.length > 1 }
    }
}

// 3. GIF 暂停不可见项（LazyRow 配合 Coil 可处理）
// Coil 默认在 View detach 时暂停 GIF

// 4. MemeCache evictOldest 定期调用
// 在 onDestroy 或每次下载后调用
```

#### StrictMode 开启（Debug）

```kotlin
// 开发阶段在 MemeInputMethodService.onCreate() 中开启
if (BuildConfig.DEBUG) {
    StrictMode.setThreadPolicy(
        StrictMode.ThreadPolicy.Builder()
            .detectDiskReads()
            .detectDiskWrites()
            .detectNetwork()
            .penaltyLog()
            .build()
    )
}
```

---

### 任务 4.8：屏幕适配

#### 键盘高度自适应

```kotlin
@Composable
fun KeyboardView(...) {
    // 根据屏幕高度动态计算键高
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val keyHeight = (screenHeight * 0.055f).coerceIn(38.dp, 52.dp)

    // 或用 BoxWithConstraints
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val adaptedKeyHeight = (maxHeight * 0.055f).coerceIn(38.dp, 52.dp)
        // ...
    }
}
```

#### 横屏适配

```kotlin
val configuration = LocalConfiguration.current
val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

// 横屏时减小键盘占比
val keyboardHeightFraction = if (isLandscape) 0.55f else 0.42f
```

#### 平板适配

- 平板一般屏幕宽度 > 600dp，可调整键宽比例
- `weight` 方式自动适应，但可增大间距提升手感

---

### 任务 4.9：手势输入（可选）

#### 如果实现

- 使用 Compose `PointerInputScope.detectDragGestures` 追踪滑动轨迹
- 滑动经过的键依次触发（滑行输入）
- 与 AlphaKey 的 `detectTapGestures` 共用同一个 `pointerInput`

```kotlin
Modifier
    .pointerInput(Unit) {
        detectDragGestures(
            onDragStart = { offset -> /* 记录起始键 */ },
            onDrag = { change, dragAmount ->
                change.consume()
                // 根据当前触摸位置判断对应的键
            },
            onDragEnd = { /* 完成输入 */ },
        )
    }
```

> 手势输入为 P2 优先级，主流程完成后再考虑。

---

### 任务 4.10：键盘底部工具栏

#### 设计

```
┌──────────────────────────────────────┐
│  [主题]  [表情库]  [设置]  [剪贴板]  │  ← 24dp 高
└──────────────────────────────────────┘
```

#### BottomToolbar.kt

```kotlin
@Composable
fun BottomToolbar(
    onThemeToggle: () -> Unit,
    onOpenManager: () -> Unit,
    onOpenClipboard: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(24.dp)
            .background(MemeImeColors.keyboardBg),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onThemeToggle,
            modifier = Modifier.size(20.dp)
        ) {
            Icon(
                Icons.Outlined.Palette,
                contentDescription = "切换主题",
                tint = MemeImeColors.keyTextSecondary,
                modifier = Modifier.size(16.dp)
            )
        }
        // ... 其他按钮
    }
}
```

#### KeyboardRoot 布局更新

```kotlin
Column {
    AnimatedVisibility(showMemeBar) { MemeBar(...) }
    CandidateBar(...)
    KeyboardView(...)
    BottomToolbar(...)  // 新增
}
```

---

## 5. 测试验证方法

### 5.1 主题切换

```
1. 默认深色主题 → 开启输入法 → 确认深色
2. 点击工具栏主题按钮 → 300ms 内过渡为浅色
3. 关闭输入法再打开 → 保持浅色（持久化生效）
4. 热梗卡片/表情栏在浅色模式下颜色正确
```

### 5.2 表情栏交互

```
1. 输入 "w" → 停顿 1s → 不出现表情栏（<3 拼音字母）
2. 输入 "xiaos" → 停顿 1s → 出现表情栏
3. 无操作 5s → 表情栏自动收起
4. 表情栏展示时继续打字 → 立即收起
```

### 5.3 性能

```
1. 开启 GPU 呈现模式分析（开发者选项）
2. 快速打字 2 分钟 → 确认无掉帧红线
3. Android Profiler 录制 10 分钟 → 内存无持续增长
4. 强制 GC 后 → 内存回收正常
```

### 5.4 屏幕适配

```
1. 不同屏幕尺寸设备测试（5 寸/6 寸/平板）
2. 横屏模式下键盘比例合理
3. 分屏模式下键盘正常
```

---

## 6. 本阶段结束 Checklist

### 体验优化

- [ ] 深色/浅色主题切换平滑
- [ ] 主题设置持久化（重启保留）
- [ ] 表情栏 5 秒无交互自动收起
- [ ] 短输入 (<3 拼音字母) 不触发表情搜索
- [ ] 搜索超时 10 秒静默处理
- [ ] 长按表情弹出操作菜单
- [ ] 表情删除功能正常

### 键盘增强

- [ ] 键盘音效跟随系统设置
- [ ] 底部工具栏展示并可用
- [ ] 剪贴板快捷访问可用
- [ ] 词库扩展词正常加载
- [ ] 用户自造词可持久化

### 性能

- [ ] 30 分钟使用无内存泄漏
- [ ] 快速打字帧率 ≥55fps
- [ ] GIF 不可见时暂停播放
- [ ] LazyRow key 设置正确

### 适配

- [ ] 不同屏幕尺寸键盘比例合理
- [ ] 横屏模式正常
- [ ] 平板设备键距合适

### 代码质量

- [ ] 所有颜色通过 CompositionLocal 传递
- [ ] 无硬编码 dp/sp
- [ ] StrictMode 无违规
- [ ] `./gradlew assembleRelease` 编译通过

---

> Phase 4 完成标志：以上所有 P0、P1 项全部通过。P2 项按需实现。
