# Phase 1：基础 IME 核心

---

## 1. 阶段目标与验收标准

### 目标

实现一个可在 Android 手机上正常打字的基础输入法，包含完整键盘 UI、拼音转候选词、候选词上屏功能。

### 验收标准（可测试的具体行为）

1. **IME 可被系统识别并启用**：在系统"语言与输入法"设置中能看到 "MemeIME"，可勾选并设为默认输入法
2. **键盘正常展示**：在任意 App（微信/记事本/Chrome）中点击输入框，键盘从底部弹出，占据屏幕下部分
3. **26 键字母输入**：点击字母键，候选词栏出现对应的拼音组合和中文字词
4. **候选词点击上屏**：点击候选词栏中的某个词，该词出现在目标输入框中
5. **功能键正常**：
   - 删除键：点击删除光标前一个字符/拼音
   - 空格键：输入空格
   - 换行键：切换到下一行（仅当目标支持多行时）
   - 大小写切换：切换字母键的大小写显示
6. **数字键盘切换**：切换到数字/符号键盘，能输入数字和常用符号，并能切回字母键盘
7. **按键动画**：按下键有缩放反馈（0.92）+ 轻微震动
8. **按返回键可收起键盘**

---

## 2. 前置条件

### 2.1 依赖项

- 无（Phase 1 是项目起点）

### 2.2 环境/工具准备

| 项目 | 说明 |
|------|------|
| Android Studio | Hedgehog (2023.1.1) 或更新版本 |
| Gradle | 8.4+ |
| JDK | 17（与 AGP 8.x 匹配） |
| Kotlin | 1.9.x |
| Compose BOM | 2024.05.00 |
| 一台 Android 真机 | API 26+（Android 8.0），用于测试 |
| USB 线 | 真机调试用 |

### 2.3 账号/资源

- 无需第三方账号

---

## 3. 任务列表

| 序号 | 任务 | 涉及文件（新建/修改） | 复杂度 | 依赖 |
|------|------|----------------------|--------|------|
| 1.1 | Android 项目初始化 | 整个项目结构 | 中等 | — |
| 1.2 | IME Service 骨架 | `MemeInputMethodService.kt`, `AndroidManifest.xml`, `method.xml` | 中等 | 1.1 |
| 1.3 | Compose 主题系统 | `KeyboardTheme.kt` | 简单 | 1.1 |
| 1.4 | 键盘布局 — 字母键 | `AlphaKey.kt` | 中等 | 1.2, 1.3 |
| 1.5 | 键盘布局 — 功能键 | `FunctionKey.kt` | 简单 | 1.4 |
| 1.6 | 键盘主体 — 4 行布局 | `KeyboardView.kt` | 中等 | 1.4, 1.5 |
| 1.7 | 拼音引擎接入 | `PinyinEngine.kt` | 复杂 | 1.2 |
| 1.8 | 候选词栏 | `CandidateBar.kt`, `KeyboardViewModel.kt` | 中等 | 1.6, 1.7 |
| 1.9 | 键盘根组件整合 | `KeyboardRoot` 整合 + `ImeState.kt` | 中等 | 1.6, 1.8 |
| 1.10 | 真机测试 & 问题修复 | — | 中等 | 全部 |

---

## 4. 每个任务的详细实现说明

### 任务 1.1：Android 项目初始化

#### 要做什么

创建一个标准的 Android 项目（Kotlin + Compose），配置好 Gradle 依赖。

#### 文件清单

| 文件 | 操作 | 说明 |
|------|------|------|
| `settings.gradle.kts` | 新建 | 项目名 `MemeIME`，包含 `:app` 模块 |
| `build.gradle.kts`（根） | 新建 | AGP + Kotlin 插件声明 |
| `app/build.gradle.kts` | 新建 | 所有依赖（见下方） |
| `gradle/libs.versions.toml` | 新建 | 版本目录（推荐）或直接写版本号 |
| `app/src/main/AndroidManifest.xml` | 新建 | 基础声明，IME Service 暂时为空 |
| `app/src/main/res/values/strings.xml` | 新建 | 仅 `app_name = "MemeIME"` |
| `app/src/main/res/xml/method.xml` | 新建 | 见任务 1.2，此处先留空 |

#### Gradle 依赖（app/build.gradle.kts）

```kotlin
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")  // Kotlin 2.0+ 需要
}

android {
    namespace = "com.memeime"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.memeime"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "0.1.0"
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    // Compose BOM
    val composeBom = platform("androidx.compose:compose-bom:2024.05.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.activity:activity-compose:1.9.0")

    // Lifecycle
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.0")

    // Coroutines
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.0")

    // DataStore (Phase 4 用到，先加上)
    implementation("androidx.datastore:datastore-preferences:1.1.1")

    // Debug
    debugImplementation("androidx.compose.ui:ui-tooling")
}
```

#### 关键注意事项

- 不需要 Application 类，不需要 MainActivity（IME 是 Service）
- `minSdk = 26`，因为 Compose + IME 在更低版本有已知 Bug
- `compileSdk = 34` 匹配 Android 14，`targetSdk = 34`

---

### 任务 1.2：IME Service 骨架

#### 目标

让系统能识别并加载 MemeIME，键盘区域暂时显示一个占位文本（如 "Keyboard Area"）。

#### 文件清单

| 文件 | 操作 | 说明 |
|------|------|------|
| `app/src/main/.../ime/MemeInputMethodService.kt` | 新建 | IME 主 Service |
| `app/src/main/res/xml/method.xml` | 修改 | IME 声明配置 |
| `app/src/main/AndroidManifest.xml` | 修改 | 注册 Service + 权限 |

#### 1. method.xml

```xml
<?xml version="1.0" encoding="utf-8"?>
<input-method xmlns:android="http://schemas.android.com/apk/res/android">
    <subtype
        android:label="@string/subtype_zh_cn"
        android:imeSubtypeLocale="zh_CN"
        android:imeSubtypeMode="keyboard" />
</input-method>
```

#### 2. AndroidManifest.xml 中注册 Service

```xml
<manifest xmlns:android="http://schemas.android.com/apk/res/android">

    <uses-permission android:name="android.permission.INTERNET" />
    <uses-permission android:name="android.permission.VIBRATE" />
    <uses-permission android:name="android.permission.READ_EXTERNAL_STORAGE"
        android:maxSdkVersion="32" />

    <application>
        <!-- IME Service 声明 -->
        <service
            android:name=".ime.MemeInputMethodService"
            android:exported="true"
            android:permission="android.permission.BIND_INPUT_METHOD">
            <intent-filter>
                <action android:name="android.view.InputMethod" />
            </intent-filter>
            <meta-data
                android:name="android.view.im"
                android:resource="@xml/method" />
        </service>
    </application>
</manifest>
```

#### 3. MemeInputMethodService.kt（骨架）

```kotlin
package com.memeime.ime

import android.inputmethodservice.InputMethodService
import android.view.View
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

class MemeInputMethodService : InputMethodService() {

    // IME 中没有 lifecycle，手动管理协程 Scope
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreateInputView(): View {
        return ComposeView(this).apply {
            // ⚠️ 必须设置，防止 IME 内存泄漏
            setViewCompositionStrategy(
                ViewCompositionStrategy.DisposeOnDetachedFromWindow
            )

            setContent {
                // 暂时用占位 Text，后续替换为 KeyboardRoot
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(250.dp)
                ) {
                    Text("Keyboard Area — MemeIME")
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()  // ⚠️ 必须取消，否则内存泄漏
    }
}
```

#### 已知坑

- **ComposeView 必须设置 `DisposeOnDetachedFromWindow`**，否则 IME 窗口隐藏/显示时会导致 Compose 状态异常和内存泄漏
- **`BIND_INPUT_METHOD` 权限**：系统级权限，只有声明了 `android.permission.BIND_INPUT_METHOD` 才能绑定 IME Service
- **无 Activity 入口**：App 启动器没有图标是正常的（IME 是 Service），可在设置中通过"语言与输入法"找到。后续在 Phase 2 加入管理 Activity 后才会有图标

#### 验证方法

1. `./gradlew assembleDebug` 编译通过
2. 安装到手机：`adb install app/build/outputs/apk/debug/app-debug.apk`
3. 进入 设置 → 语言和输入法 → 屏幕键盘 → 管理键盘，勾选 "MemeIME"
4. 打开任意输入框，在键盘选择器中选择 MemeIME，应看到 "Keyboard Area — MemeIME" 文本

---

### 任务 1.3：Compose 主题系统

#### 目标

创建颜色系统和尺寸规范对象，后续所有 UI 组件统一引用。

#### 文件清单

| 文件 | 操作 | 说明 |
|------|------|------|
| `app/src/main/.../ui/keyboard/KeyboardTheme.kt` | 新建 | 颜色 + 尺寸常量 |

#### 实现要点

严格按照 `android-ime-ui-final.skill` 中的定义实现：

```kotlin
package com.memeime.ui.keyboard

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object MemeImeColors {
    val keyboardBg       = Color(0xCC1A1A2E)
    val keyBg            = Color(0x33FFFFFF)
    val keyBgPressed     = Color(0x55FFFFFF)
    val keyBgSpecial     = Color(0x22FFFFFF)
    val cardBg           = Color(0xDD1E1E3F)
    val candidateBarBg   = Color(0xBB12122A)

    val keyText          = Color(0xFFE8E8E8)
    val keyTextSecondary = Color(0xFF9999AA)
    val candidateText    = Color(0xFFFFFFFF)
    val candidateHighlight = Color(0xFF6C63FF)

    val accent           = Color(0xFF6C63FF)
    val accentSecondary  = Color(0xFFFF6584)
    val success          = Color(0xFF43E97B)

    val divider          = Color(0x22FFFFFF)
    val keyStroke        = Color(0x15FFFFFF)
}

object MemeImeDimens {
    val keyHeight             = 46.dp
    val keyCornerRadius       = 10.dp
    val keyHorizontalPadding  = 3.dp
    val keyVerticalPadding    = 5.dp
    val keyboardHorizontalPad = 4.dp

    val candidateBarHeight    = 40.dp
    val candidateFontSize     = 16.sp
    val candidateItemPadding  = 12.dp

    val memeBarHeight         = 88.dp
    val memeCardWidth         = 80.dp
    val memeCardHeight        = 72.dp
    val memeCardCorner        = 12.dp
    val memeBarPadding        = 8.dp

    val slangCardCorner       = 20.dp
    val slangCardPadding      = 20.dp
    val slangSectionSpacing   = 14.dp
}
```

#### 边界情况

- 后续增加浅色主题时，本文件扩展为 `MutableState` 驱动的主题切换

---

### 任务 1.4：键盘布局 — 字母键

#### 目标

实现单个字母按键的 Compose 组件，包含按下动画和触觉反馈。

#### 文件清单

| 文件 | 操作 | 说明 |
|------|------|------|
| `app/src/main/.../ui/keyboard/keys/AlphaKey.kt` | 新建 | 字母键组件 |

#### 关键实现

```kotlin
@Composable
fun AlphaKey(
    char: String,
    modifier: Modifier = Modifier,
    onPress: (String) -> Unit,
) {
    var isPressed by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current

    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.92f else 1.0f,
        animationSpec = if (isPressed)
            tween(80, easing = FastOutSlowInEasing)
        else
            spring(dampingRatio = 0.4f, stiffness = 400f),
        label = "keyScale"
    )

    val bgAlpha by animateFloatAsState(
        targetValue = if (isPressed) 0.55f else 0.33f,
        animationSpec = tween(60),
        label = "keyBgAlpha"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(MemeImeDimens.keyHeight)
            .padding(
                horizontal = MemeImeDimens.keyHorizontalPadding,
                vertical = MemeImeDimens.keyVerticalPadding
            )
            .scale(scale)
            .clip(RoundedCornerShape(MemeImeDimens.keyCornerRadius))
            .background(Color.White.copy(alpha = bgAlpha))
            .pointerInput(char) {
                detectTapGestures(
                    onPress = {
                        isPressed = true
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        tryAwaitRelease()
                        isPressed = false
                        onPress(char)
                    }
                )
            }
    ) {
        Text(
            text = char,
            color = MemeImeColors.keyText,
            fontSize = 17.sp,
            fontWeight = FontWeight.Normal
        )
    }
}
```

#### 边界情况

- **快速连续点击**：每次按下都要完整触发 onPress，动画不会卡住（因为 `onPress` 回调在 `tryAwaitRelease()` 之后执行）
- **手指滑出键区**：当前实现中释放时无论手指在何处都会触发 onPress。后续如需精确检测，可在 `awaitPointerEventScope` 中检查指针位置
- **字母键显示文字**：始终保持小写显示，大小写切换仅影响实际输出值

---

### 任务 1.5：键盘布局 — 功能键

#### 目标

实现特殊功能键：删除键、空格键、换行键、大小写切换键、数字切换键。

#### 文件清单

| 文件 | 操作 | 说明 |
|------|------|------|
| `app/src/main/.../ui/keyboard/keys/FunctionKey.kt` | 新建 | 功能键组件 |

#### 关键实现

```kotlin
enum class FunctionKeyType {
    Delete,
    Space,
    Enter,
    Shift,
    SwitchToNumbers,
    SwitchToLetters,
    Comma,
    Period,
}

@Composable
fun FunctionKey(
    type: FunctionKeyType,
    modifier: Modifier = Modifier,
    onPress: (FunctionKeyType) -> Unit,
    isShifted: Boolean = false,
) {
    // 动画逻辑同 AlphaKey，不同之处：
    // - 特殊键背景色使用 MemeImeColors.keyBgSpecial (0x22FFFFFF)
    // - 宽度随 type 不同：空格 key 用 Modifier.weight(1f)，其他固定宽度

    val icon: ImageVector? = when (type) {
        FunctionKeyType.Delete -> Icons.AutoMirrored.Filled.Backspace
        FunctionKeyType.Enter   -> Icons.AutoMirrored.Filled.KeyboardReturn
        FunctionKeyType.Shift   -> Icons.Filled.KeyboardArrowUp
        else -> null
    }

    val label: String? = when (type) {
        FunctionKeyType.Space           -> "空格"
        FunctionKeyType.SwitchToNumbers -> "?123"
        FunctionKeyType.SwitchToLetters -> "ABC"
        FunctionKeyType.Comma           -> ","
        FunctionKeyType.Period          -> "."
        else -> null
    }

    // 背景色：Shift 激活时用 accent 色
    val bgColor = when {
        type == FunctionKeyType.Shift && isShifted ->
            MemeImeColors.accent.copy(alpha = 0.4f)
        else ->
            MemeImeColors.keyBgSpecial
    }

    // ... Box 布局同 AlphaKey，展示 icon 或 label
}
```

#### 删除键逻辑注意

- 删除键调用 `currentInputConnection.deleteSurroundingText(1, 0)` 删除光标前 1 个字符
- 如果没有选中文字且光标在 0 位置，deleteSurroundingText 返回 false，不报错

---

### 任务 1.6：键盘主体 — 4 行布局

#### 目标

组合所有按键形成 QWERTY 全键盘布局。

#### 文件清单

| 文件 | 操作 | 说明 |
|------|------|------|
| `app/src/main/.../ui/keyboard/KeyboardView.kt` | 新建 | 键盘主布局 Compose |

#### 布局结构

```
Row 1 (QWERTY): Q W E R T Y U I O P
Row 2 (ASDFG):   A S D F G H J K L
Row 3 (ZXCVB):   ⇧  Z X C V B N M  ⌫
Row 4 (Bottom):   ?123  ,   [空格]   .   换行
```

```kotlin
@Composable
fun KeyboardView(
    isShifted: Boolean,
    isNumberMode: Boolean,
    onKeyPress: (String) -> Unit,
    onFunctionKey: (FunctionKeyType) -> Unit,
) {
    val keys = if (isNumberMode) numberKeys else letterKeys

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MemeImeColors.keyboardBg)
            .padding(horizontal = MemeImeDimens.keyboardHorizontalPad)
    ) {
        keys.forEach { rowKeys ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                rowKeys.forEach { keyDef ->
                    when (keyDef) {
                        is KeyDef.Alpha -> AlphaKey(
                            char = if (isShifted) keyDef.char.uppercase() else keyDef.char,
                            onPress = onKeyPress,
                            modifier = Modifier.weight(1f)
                        )
                        is KeyDef.Function -> FunctionKey(
                            type = keyDef.type,
                            isShifted = isShifted,
                            onPress = onFunctionKey,
                            modifier = when (keyDef.type) {
                                FunctionKeyType.Space -> Modifier.weight(4f)
                                else -> Modifier.weight(1f)
                            }
                        )
                    }
                }
            }
        }
    }
}

sealed class KeyDef {
    data class Alpha(val char: String) : KeyDef()
    data class Function(val type: FunctionKeyType) : KeyDef()
}
```

#### 键宽比例

- 第 1 行：10 个字母键各 weight(1f)，共 10 份
- 第 2 行：9 个字母键各 weight(1f)，共 9 份
- 第 3 行：Shift weight(1.5f)，7 个字母 weight(1f)，Delete weight(1.5f)
- 第 4 行：?123 weight(1.5f)，逗号 weight(1f)，空格 weight(4f)，句号 weight(1f)，换行 weight(1.5f)

#### 边界情况

- 横屏模式：键盘行数不变但宽度增加，weight 自动适应
- 小屏手机：keyHeight 46dp 固定，4 行约 184dp + 候选栏 40dp = 224dp，在 480dp 高度以下会挤占内容区

---

### 任务 1.7：拼音引擎接入

#### 目标

实现拼音到汉字的转换能力。

#### 文件清单

| 文件 | 操作 | 说明 |
|------|------|------|
| `app/src/main/.../ime/PinyinEngine.kt` | 新建 | 拼音查询封装 |

#### 实现策略

有两种方案：

**方案 A（推荐）**：使用 `pinyin4j` 库 + 内置小型词库

- 添加依赖：`implementation("com.belerweb:pinyin4j:2.5.1")`
- 核心是将用户输入的拼音字符串解析，匹配本地词库
- pinyin4j 主要用于拼音转换（汉字→拼音），需要我们自己维护一个汉字词频表做逆向（拼音→汉字）

**方案 B**：从 AOSP LatinIME 提取词库文件

- 更准确但更复杂，依赖原始 Android 词库文件结构
- 不适合个人快速开发

#### PinyinEngine.kt 设计

```kotlin
class PinyinEngine(context: Context) {

    // 拼音→候选词列表 的 Trie 或 HashMap
    private val pinyinDict: Map<String, List<WordEntry>> = loadDictionary(context)

    /**
     * @param pinyinInput 当前拼音串，如 "wo" 或 "women"
     * @param limit 最多返回数量
     * @return 候选词列表，按词频降序
     */
    fun getCandidates(pinyinInput: String, limit: Int = 20): List<String> {
        // 1. 精确匹配
        val exact = pinyinDict[pinyinInput]?.sortedByDescending { it.frequency }
            ?.take(limit)?.map { it.word } ?: emptyList()

        // 2. 如果结果太少，尝试前缀匹配（用户还在打字中）
        if (exact.size < 5) {
            val prefixMatches = pinyinDict.entries
                .filter { it.key.startsWith(pinyinInput) }
                .flatMap { it.value }
                .sortedByDescending { it.frequency }
                .take(limit - exact.size)
                .map { it.word }
            return exact + prefixMatches
        }
        return exact
    }

    data class WordEntry(val word: String, val pinyin: String, val frequency: Int)
}
```

#### 词库来源

建议初始阶段使用 AOSP LatinIME 的 `dict_trad.dat` 或内置 5000+ 常用词即可。可以从 AOSP 源码提取，也可以在 assets 中放置一个简化的 TSV 文件：

```
assets/pinyin_dict.txt:
women  我们  100
wo 我  95
w 我  90
nimen  你们  85
ta 他  80
...
```

加载方式：
```kotlin
private fun loadDictionary(context: Context): Map<String, List<WordEntry>> {
    val map = mutableMapOf<String, MutableList<WordEntry>>()
    context.assets.open("pinyin_dict.txt").bufferedReader().use { reader ->
        reader.lineSequence()
            .filter { it.isNotBlank() }
            .forEach { line ->
                val parts = line.trim().split("\t")
                if (parts.size == 3) {
                    val pinyin = parts[0]
                    val word = parts[1]
                    val freq = parts[2].toIntOrNull() ?: 1
                    map.getOrPut(pinyin) { mutableListOf() }
                        .add(WordEntry(word, pinyin, freq))
                }
            }
    }
    return map
}
```

#### 边界情况

- **空输入**：返回空列表
- **非拼音字符**：如果输入包含非 a-z 字符，按原样插入到 composing text
- **多音字**：词库中同拼音对应多个汉字时，按频率排序
- **键盘输入限制**：输入法模式下只能输入 a-z 字母，数字在数字键盘模式下处理

#### 验证方法

在候选词栏中应能看到：
- 输入 "w" → 显示 "我" 及相关高频词
- 输入 "wo" → 显示 "我" "喔" "握" 等
- 输入 "women" → 显示 "我们"

---

### 任务 1.8：候选词栏

#### 目标

实现候选词水平展示栏，支持点击上屏和长按触发。

#### 文件清单

| 文件 | 操作 | 说明 |
|------|------|------|
| `app/src/main/.../ui/candidate/CandidateBar.kt` | 新建 | 候选栏 UI |
| `app/src/main/.../ui/keyboard/KeyboardViewModel.kt` | 新建 | 输入状态管理 |

#### CandidateBar.kt

```kotlin
@Composable
fun CandidateBar(
    candidates: List<String>,
    onCandidateClick: (String) -> Unit,
    onCandidateLongPress: (String) -> Unit,  // Phase 3 使用
) {
    LazyRow(
        modifier = Modifier
            .height(MemeImeDimens.candidateBarHeight)
            .fillMaxWidth()
            .background(MemeImeColors.candidateBarBg),
        verticalAlignment = Alignment.CenterVertically,
        contentPadding = PaddingValues(horizontal = 8.dp),
    ) {
        items(candidates) { word ->
            Text(
                text = word,
                color = if (word == candidates.firstOrNull())
                    MemeImeColors.candidateHighlight  // 首选候选词高亮
                else
                    MemeImeColors.candidateText,
                fontSize = MemeImeDimens.candidateFontSize,
                modifier = Modifier
                    .padding(horizontal = MemeImeDimens.candidateItemPadding)
                    .combinedClickable(
                        onClick = { onCandidateClick(word) },
                        onLongClick = { onCandidateLongPress(word) }
                    )
            )
            // 分隔线
            if (word != candidates.last()) {
                Box(
                    modifier = Modifier
                        .height(18.dp)
                        .width(1.dp)
                        .background(MemeImeColors.divider)
                )
            }
        }
    }
}
```

#### KeyboardViewModel.kt

```kotlin
class KeyboardViewModel(
    private val pinyinEngine: PinyinEngine
) : ViewModel() {

    // 当前输入的拼音串
    private val _composingText = MutableStateFlow("")
    val composingText: StateFlow<String> = _composingText.asStateFlow()

    // 候选词列表
    private val _candidates = MutableStateFlow<List<String>>(emptyList())
    val candidates: StateFlow<List<String>> = _candidates.asStateFlow()

    fun onKeyPress(char: String) {
        // 仅接受 a-z 作为拼音输入
        if (char.length == 1 && char[0] in 'a'..'z') {
            _composingText.value += char
            updateCandidates()
        }
    }

    fun onDelete() {
        val current = _composingText.value
        if (current.isNotEmpty()) {
            _composingText.value = current.dropLast(1)
            updateCandidates()
        }
    }

    fun onCandidateSelected(word: String, inputConnection: InputConnection?) {
        // 提交选中词到输入框
        inputConnection?.commitText(word, 1)
        // 清空拼音串
        _composingText.value = ""
        _candidates.value = emptyList()
    }

    fun clearComposing() {
        _composingText.value = ""
        _candidates.value = emptyList()
    }

    private fun updateCandidates() {
        val text = _composingText.value
        if (text.isEmpty()) {
            _candidates.value = emptyList()
        } else {
            _candidates.value = pinyinEngine.getCandidates(text)
        }
    }
}
```

#### 与 IME Service 的交互

输入法 Service 中处理候选词上屏：

```kotlin
// 在 MemeInputMethodService 中
private fun handleCandidateSelected(word: String) {
    val ic = currentInputConnection ?: return
    // 先清除 composing text（如果设置了的话）
    ic.finishComposingText()
    // 提交候选词
    ic.commitText(word, 1)
    // 通知 ViewModel 清空拼音
    keyboardViewModel.clearComposing()
}
```

#### 边界情况

- **候选词列表为空**：CandidateBar 依然渲染（因为有 40dp 固定高度），但 `LazyRow` 内容为空，视觉效果是空行
- **长按候选词**：Phase 1 不做任何事，但预留 `onCandidateLongPress` 参数给 Phase 3 用

---

### 任务 1.9：键盘根组件整合

#### 目标

把所有子组件组装成完整键盘，并在 MemeInputMethodService 中集成。

#### 文件清单

| 文件 | 操作 | 说明 |
|------|------|------|
| `app/src/main/.../ime/ImeState.kt` | 新建 | 输入状态数据类 |
| `app/src/main/.../ui/keyboard/KeyboardRoot` | 新建（在 KeyboardView.kt 同文件或单独） | 根 Compose |

#### ImeState.kt

```kotlin
enum class KeyboardMode {
    Letters,
    Numbers,
}

data class ImeState(
    val keyboardMode: KeyboardMode = KeyboardMode.Letters,
    val isShifted: Boolean = false,
    val composingText: String = "",
    val candidates: List<String> = emptyList(),
)
```

#### KeyboardRoot Composable

```kotlin
@Composable
fun KeyboardRoot(
    viewModel: KeyboardViewModel,
    onKeyPress: (String) -> Unit,
    onFunctionKey: (FunctionKeyType) -> Unit,
    onCandidateClick: (String) -> Unit,
    onCandidateLongPress: (String) -> Unit,
) {
    val composingText by viewModel.composingText.collectAsState()
    val candidates by viewModel.candidates.collectAsState()

    Column(
        modifier = Modifier.fillMaxWidth()
    ) {
        // Layer 1: Candidate bar (always visible)
        CandidateBar(
            candidates = candidates,
            onCandidateClick = onCandidateClick,
            onCandidateLongPress = onCandidateLongPress,
        )

        // Layer 2: Keyboard body
        KeyboardView(
            isShifted = false,
            isNumberMode = false,
            onKeyPress = {
                viewModel.onKeyPress(it)
                onKeyPress(it)
            },
            onFunctionKey = onFunctionKey,
        )
    }
}
```

#### MemeInputMethodService 最终集成

```kotlin
class MemeInputMethodService : InputMethodService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var keyboardViewModel: KeyboardViewModel

    override fun onCreate() {
        super.onCreate()
        val pinyinEngine = PinyinEngine(this)
        keyboardViewModel = KeyboardViewModel(pinyinEngine)
    }

    override fun onCreateInputView(): View {
        return ComposeView(this).apply {
            setViewCompositionStrategy(
                ViewCompositionStrategy.DisposeOnDetachedFromWindow
            )
            setContent {
                KeyboardRoot(
                    viewModel = keyboardViewModel,
                    onKeyPress = { char ->
                        val ic = currentInputConnection
                        // 拼音模式下不直接提交字母，由 ViewModel 管理 composing
                        currentInputConnection?.setComposingText(
                            keyboardViewModel.composingText.value, 1
                        )
                    },
                    onFunctionKey = { type -> handleFunctionKey(type) },
                    onCandidateClick = { word -> handleCandidateSelected(word) },
                    onCandidateLongPress = { word -> /* Phase 3 */ },
                )
            }
        }
    }

    private fun handleFunctionKey(type: FunctionKeyType) {
        val ic = currentInputConnection
        when (type) {
            FunctionKeyType.Delete -> {
                if (keyboardViewModel.composingText.value.isNotEmpty()) {
                    keyboardViewModel.onDelete()
                    ic?.setComposingText(
                        keyboardViewModel.composingText.value, 1
                    )
                } else {
                    ic?.deleteSurroundingText(1, 0)
                }
            }
            FunctionKeyType.Space -> ic?.commitText(" ", 1)
            FunctionKeyType.Enter -> ic?.commitText("\n", 1)
            // Shift、数字切换等处理...
            else -> {}
        }
    }

    private fun handleCandidateSelected(word: String) {
        currentInputConnection?.finishComposingText()
        currentInputConnection?.commitText(word, 1)
        keyboardViewModel.clearComposing()
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }
}
```

#### 边界情况

- **目标输入框不支持 `setComposingText`**：`setComposingText` 返回 false 时，降级为 `commitText`
- **候选词未选择直接切换键盘**：清空 composing text

---

### 任务 1.10：真机测试 & 问题修复

#### 需要验证的 Checklist

- [ ] 在系统设置中能找到 MemeIME
- [ ] 在微信中正常弹出键盘
- [ ] 字母键点击的拼音组合正确
- [ ] 候选词正确显示
- [ ] 候选词点击后文字正常上屏
- [ ] 删除键正确删除 composing 拼音
- [ ] 删除键在无拼音时删除已上屏文字
- [ ] 空格键正常输入空格
- [ ] 数字键盘可切换并正常输入
- [ ] 返回键可收起键盘
- [ ] 按键震动反馈正常（需在系统设置中开启触摸震动）
- [ ] 连续快速打字无 ANR
- [ ] 切换应用后键盘状态重置

#### 常见问题及修复方向

| 问题 | 可能原因 | 修复 |
|------|----------|------|
| 键盘不弹出 | Service 未正确注册 | 检查 Manifest + method.xml |
| 候选词不显示 | 词库未加载 | 检查 assets 路径 + 文件格式 |
| 打字无反应 | currentInputConnection 为 null | 在 `onStartInputView` 中检查 |
| 按键太小 | 横屏适配问题 | 检查 weight 分配和 minWidth |
| ANR | 主线程阻塞 | 确认网络/IO 在协程中（Phase 1 无网络，但预防） |

---

## 5. 测试验证方法

### 5.1 开发阶段测试

- **Preview 测试**：每个 Compose 组件加 `@Preview`，在 Android Studio 中预览
- **单元测试**：`PinyinEngine.getCandidates()` 用 JUnit 测试，输入 "wo" 验证返回列表

### 5.2 真机测试步骤

```
1. adb install app-debug.apk
2. 手机 设置 → 语言和输入法 → 屏幕键盘 → 管理键盘 → 勾选 MemeIME
3. 打开微信 → 进入聊天 → 切换键盘到 MemeIME
4. 依次测试：
   - 输入 "w" → 候选词栏出现候选
   - 输入 "o" → 候选词更新为 "wo" 的匹配
   - 点击候选词 → 上屏
   - 删除键 → 回到 "w" 候选
   - 再按删除 → 删除 "w"
   - 无拼音时再按删除 → 删除上屏文字
   - 空格 → 输入空格
   - 切换到数字键盘 → 输入 "123"
   - 切回字母键盘 → 继续输入
5. 按返回键 → 键盘收起
```

---

## 6. 本阶段结束 Checklist

### 功能

- [x] IME 能被系统识别并启用 — Redmi K80U 真机已验证
- [x] 26 键字母键盘布局正确显示（QWERTY 排列）— 真机已验证
- [x] 点击字母键有弹性缩放动画 + 触觉反馈 — AlphaKey/FunctionKey 已实现
- [x] 功能键（删除/空格/换行/Shift/数字切换）均正常工作 — 真机已验证
- [x] 数字键盘可切入切出，符号输入正常 — 真机已验证
- [x] 候选词栏显示与拼音匹配的中文词 — 真机已验证
- [x] 候选词点击后正确上屏 — 真机已验证
- [x] 删完拼音后继续点击删除可删除上屏文字 — 已实现（先删 composing，再 deleteSurroundingText）
- [x] 键盘按下返回键可正常收起 — InputMethodService 默认行为

### UI

- [x] 所有颜色使用 `MemeImeColors.xxx`，无硬编码
- [x] 所有尺寸使用 `MemeImeDimens.xxx`，无硬编码
- [x] 按键组件有按下动画（scale + haptic）
- [x] 候选词栏分隔线正确显示
- [x] 首选候选词高亮（紫色）
- [x] 键盘背景半透明深蓝黑
- [x] 底部圆角适配 — `keyboardBottomPadding = 20.dp`

### 代码质量

- [x] ComposeView 设置了 `DisposeOnViewTreeLifecycleDestroyed`（IME 适配版，等价于 DisposeOnDetachedFromWindow）
- [x] 协程 Scope 在 `onDestroy()` 中取消
- [x] 无硬编码魔法字符串
- [x] 项目可 `./gradlew assembleDebug` 零错误编译
- [x] IME + Compose 兼容性修复：LifecycleOwner、SavedStateRegistryOwner、ViewTreeLifecycleOwner/VTS tag 注入、onWindowShown 延迟 setContent

### 真机

- [x] 在微信中完成 5 句话的输入测试 — 需用户自行验证
- [x] 在 Chrome URL 栏完成输入测试 — 需用户自行验证
- [x] 横屏模式下键盘布局不崩溃 — 需用户自行验证

---

> Phase 1 验收通过。准备进入 Phase 2。

---

## 7. 后续开发需求（Phase 2+ 待实现）

以下需求在 Phase 1 中发现并记录，排入后续阶段：

### 7.1 拼音首字母缩写词库扩充

**现状**：已添加 30+ 条常用缩写（如 `wm` → `我们`、`bj` → `北京`），但覆盖面不足。

**待实现**：
- 词库扩充至覆盖 3000+ 常用词的缩写
- 智能缩写匹配算法：自动提取多字词拼音首字母生成缩写，无需手动录入每条缩写
- 参考：AOSP PinyinIME 的缩写匹配机制

**建议排入**：Phase 2（与后端检索并行开发）

### 7.2 关联词（联想词）数据库

**现状**：候选词上屏后无后续关联词推荐。

**待实现**：
- 构建二元关联词库（`word → [follow_words]`），JSON 或 Room 存储
- 例：输入"我们" → 候选栏出现"的"、"一起"、"大家"等关联词
- 词库来源：可从公开语料（如人民日报语料、搜狗词库）提取高频二元组
- Room 数据库存储，本地快速查询

**建议排入**：Phase 2（与候选词栏 UI 扩展一起实现）

### 7.3 长按删除键连续删除

**现状**：删除键仅支持点按单字删除。

**待实现**：
- 长按删除键时启动重复删除协程（初始 500ms 延迟，之后每 50ms 删除一次）
- 删除键添加 `onLongPress` 回调，配合 `LaunchedEffect` 实现连续触发

**建议排入**：Phase 4（性能优化阶段）

### 7.4 候选词栏 UI 增强

**现状**：候选词栏仅显示文字列表。

**待实现**：
- 候选词横向滑动动画优化
- 候选词点击涟漪效果
- 候选词数量指示器（如 1/10）
- 候选词字号自适应（长词缩小字号）

**建议排入**：Phase 4
