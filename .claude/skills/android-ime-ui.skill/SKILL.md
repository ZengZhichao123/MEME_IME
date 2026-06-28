---
name: android-ime-ui
description: >
  MemeIME 专属 UI 开发 Skill。当开发 MemeIME 输入法项目中任何 Compose UI 组件时使用，
  包括键盘主体、按键、候选词栏、表情候选栏、热梗卡片、管理界面等。
  每次写 Compose 代码、UI 布局、动画效果、主题颜色时必须触发此 Skill。
  只要任务涉及 MemeIME 的界面开发，无论是新建还是修改，都应查阅本 Skill。
---

# MemeIME Android UI Skill

## 设计风格核心原则

**风格关键词**：暗色调极简主义 + 磨砂玻璃质感（Glassmorphism）  
**禁止**：默认 Material3 外观堆砌、浅色主题、无动画的静态 UI

---

## 颜色系统（必须使用，禁止硬编码颜色）

```kotlin
object MemeImeColors {
    // 背景层
    val keyboardBg       = Color(0xCC1A1A2E)   // 键盘背景，深蓝黑 70%不透明
    val keyBg            = Color(0x33FFFFFF)    // 普通键，白色20%透明
    val keyBgPressed     = Color(0x55FFFFFF)    // 按下态
    val keyBgSpecial     = Color(0x22FFFFFF)    // 空格/删除等特殊键
    val cardBg           = Color(0xDD1E1E3F)    // 弹出卡片背景
    val candidateBarBg   = Color(0xBB12122A)    // 候选词栏背景

    // 文字层
    val keyText          = Color(0xFFE8E8E8)    // 主键文字
    val keyTextSecondary = Color(0xFF9999AA)    // 次要标注
    val candidateText    = Color(0xFFFFFFFF)    // 候选词文字
    val candidateHighlight = Color(0xFF6C63FF)  // 选中候选词

    // 强调色
    val accent           = Color(0xFF6C63FF)    // 主强调：紫罗兰
    val accentSecondary  = Color(0xFFFF6584)    // 次强调：珊瑚粉
    val success          = Color(0xFF43E97B)    // 成功状态

    // 分隔/描边
    val divider          = Color(0x22FFFFFF)
    val keyStroke        = Color(0x15FFFFFF)    // 键盘按键描边（可选）
}
```

---

## 尺寸规范（必须使用，禁止硬编码 dp）

```kotlin
object MemeImeDimens {
    // 键盘键
    val keyHeight             = 46.dp
    val keyCornerRadius       = 10.dp
    val keyHorizontalPadding  = 3.dp
    val keyVerticalPadding    = 5.dp
    val keyboardHorizontalPad = 4.dp

    // 候选词栏
    val candidateBarHeight    = 40.dp
    val candidateFontSize     = 16.sp
    val candidateItemPadding  = 12.dp

    // 表情候选栏
    val memeBarHeight         = 88.dp
    val memeCardWidth         = 80.dp
    val memeCardHeight        = 72.dp
    val memeCardCorner        = 12.dp
    val memeBarPadding        = 8.dp

    // 热梗卡片
    val slangCardCorner       = 20.dp
    val slangCardPadding      = 20.dp
    val slangSectionSpacing   = 14.dp
}
```

---

## 动画规范（每个组件必须实现对应动画）

### 按键动画（每个按键必须有）
```kotlin
// 按下：快速缩小 + 亮度提升
// 松开：弹性回弹
val keyPressedScale by animateFloatAsState(
    targetValue = if (isPressed) 0.92f else 1.0f,
    animationSpec = if (isPressed)
        tween(80, easing = FastOutSlowInEasing)
    else
        spring(dampingRatio = 0.4f, stiffness = 400f),
    label = "keyScale"
)
// Haptic feedback 必须加
LocalHapticFeedback.current.performHapticFeedback(HapticFeedbackType.TextHandleMove)
```

### 表情栏进场动画
```kotlin
AnimatedVisibility(
    visible = showMemeBar,
    enter = slideInVertically(
        initialOffsetY = { it },
        animationSpec = tween(280, easing = FastOutSlowInEasing)
    ) + fadeIn(tween(200)),
    exit = slideOutVertically(
        targetOffsetY = { it },
        animationSpec = tween(180)
    ) + fadeOut(tween(150))
)
```

### 表情卡片交错进场（stagger）
```kotlin
items(memes.indices.toList()) { index ->
    val visible = remember { MutableTransitionState(false) }
    LaunchedEffect(Unit) {
        delay(index * 30L)   // 每张卡片延迟 30ms
        visible.targetState = true
    }
    AnimatedVisibility(
        visibleState = visible,
        enter = scaleIn(initialScale = 0.85f, animationSpec = tween(180)) +
                fadeIn(tween(150))
    )
}
```

### Shimmer Loading 效果
```kotlin
@Composable
fun ShimmerMemeCard() {
    val shimmerColors = listOf(
        Color(0x20FFFFFF), Color(0x45FFFFFF), Color(0x20FFFFFF)
    )
    val transition = rememberInfiniteTransition(label = "shimmer")
    val translateX by transition.animateFloat(
        initialValue = -200f, targetValue = 200f,
        animationSpec = infiniteRepeatable(tween(1000)),
        label = "shimmerX"
    )
    Box(
        modifier = Modifier
            .size(MemeImeDimens.memeCardWidth, MemeImeDimens.memeCardHeight)
            .clip(RoundedCornerShape(MemeImeDimens.memeCardCorner))
            .background(
                brush = Brush.horizontalGradient(
                    colors = shimmerColors,
                    startX = translateX,
                    endX = translateX + 400f
                )
            )
    )
}
```

### 热梗卡片进场（底部弹出）
```kotlin
AnimatedVisibility(
    visible = showSlangCard,
    enter = slideInVertically(
        initialOffsetY = { it },
        animationSpec = spring(dampingRatio = 0.75f, stiffness = 300f)
    ),
    exit = slideOutVertically(
        targetOffsetY = { it },
        animationSpec = tween(200)
    )
)
```

---

## 各组件实现要点

### KeyboardView（键盘主体）

布局结构（从上到下）：
```
Column {
    AnimatedVisibility { MemeBar() }   // 条件显示
    CandidateBar()                     // 常驻
    // 4行按键区
    Row { ... }  // 第1行：QWERTYUIOP
    Row { ... }  // 第2行：ASDFGHJKL
    Row { ... }  // 第3行：⇧ ZXCVBNM ⌫
    Row { ... }  // 第4行：?123  空格  换行
}
```

背景：
```kotlin
Modifier.background(MemeImeColors.keyboardBg)
```

### 单个按键（AlphaKey）

```kotlin
@Composable
fun AlphaKey(
    char: String,
    modifier: Modifier = Modifier,
    onPress: (String) -> Unit,
) {
    var isPressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(...)  // 见动画规范
    val bgAlpha by animateFloatAsState(
        if (isPressed) 0.55f else 0.33f,
        tween(60)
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
                    onPress = { offset ->
                        isPressed = true
                        // haptic feedback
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

### CandidateBar（候选词栏）

```kotlin
@Composable
fun CandidateBar(
    candidates: List<String>,
    onCandidateClick: (String) -> Unit,
    onCandidateLongPress: (String) -> Unit,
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
                color = if (word == candidates.first())
                    MemeImeColors.candidateHighlight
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
            // 候选词之间的分隔线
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

### MemeBar（表情候选栏）

```kotlin
@Composable
fun MemeBar(
    memes: List<MemeResult>,
    isLoading: Boolean,
    onMemeClick: (MemeResult) -> Unit,
    onMemeLongPress: (MemeResult) -> Unit,
) {
    Row(
        modifier = Modifier
            .height(MemeImeDimens.memeBarHeight)
            .fillMaxWidth()
            .background(MemeImeColors.keyboardBg),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 左侧 AI 指示图标
        Icon(
            painter = painterResource(R.drawable.ic_sparkle),
            contentDescription = null,
            tint = MemeImeColors.accentSecondary,
            modifier = Modifier.padding(start = 10.dp, end = 4.dp).size(18.dp)
        )
        // 表情横向列表
        LazyRow(
            contentPadding = PaddingValues(horizontal = MemeImeDimens.memeBarPadding),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isLoading) {
                items(4) { ShimmerMemeCard() }
            } else {
                items(memes.size) { index ->
                    // stagger 进场动画
                    MemeCard(
                        meme = memes[index],
                        index = index,
                        onClick = { onMemeClick(memes[index]) },
                        onLongPress = { onMemeLongPress(memes[index]) }
                    )
                }
            }
        }
    }
}
```

### MemeCard（单个表情卡片）

```kotlin
@Composable
fun MemeCard(
    meme: MemeResult,
    index: Int,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
) {
    // stagger 进场
    val visible = remember { MutableTransitionState(false) }
    LaunchedEffect(Unit) {
        delay(index * 30L)
        visible.targetState = true
    }

    AnimatedVisibility(
        visibleState = visible,
        enter = scaleIn(initialScale = 0.85f, animationSpec = tween(180)) + fadeIn()
    ) {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current)
                .data(meme.url)
                .decoderFactory(GifDecoder.Factory())  // Coil GIF 自动播放
                .crossfade(true)
                .build(),
            contentDescription = meme.labels.joinToString(),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(MemeImeDimens.memeCardWidth, MemeImeDimens.memeCardHeight)
                .clip(RoundedCornerShape(MemeImeDimens.memeCardCorner))
                .background(MemeImeColors.keyBg)
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongPress
                )
        )
    }
}
```

### SlangCard（热梗解释卡片）

```kotlin
@Composable
fun SlangCard(
    word: String,
    explanation: SlangExplanation?,
    isLoading: Boolean,
    onDismiss: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        // 半透明背景遮罩
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.5f))
                .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {
                    onDismiss()
                }
        )
        // 卡片主体（底部弹出）
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter),
            shape = RoundedCornerShape(
                topStart = MemeImeDimens.slangCardCorner,
                topEnd = MemeImeDimens.slangCardCorner
            ),
            colors = CardDefaults.cardColors(containerColor = MemeImeColors.cardBg),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(
                modifier = Modifier.padding(MemeImeDimens.slangCardPadding)
            ) {
                // 顶部：词语标题 + 关闭按钮
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "「$word」",
                        color = MemeImeColors.candidateText,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "关闭",
                            tint = MemeImeColors.keyTextSecondary)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Divider(color = MemeImeColors.divider, thickness = 1.dp)
                Spacer(Modifier.height(MemeImeDimens.slangSectionSpacing))

                if (isLoading) {
                    // Loading 状态：shimmer 占位
                    repeat(4) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(if (it % 2 == 0) 1f else 0.7f)
                                .height(16.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(MemeImeColors.keyBg)
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                } else if (explanation != null) {
                    SlangSection("📖", "含义", explanation.meaning)
                    SlangSection("🎯", "来源", explanation.origin)
                    SlangSection("💬", "用法示例", explanation.example)
                    SlangSection("🕐", "流行时间", explanation.period)
                }
            }
        }
    }
}

@Composable
fun SlangSection(icon: String, title: String, content: String) {
    Column(modifier = Modifier.padding(bottom = MemeImeDimens.slangSectionSpacing)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(icon, fontSize = 14.sp)
            Spacer(Modifier.width(6.dp))
            Text(
                text = title,
                color = MemeImeColors.accent,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = content,
            color = MemeImeColors.keyText,
            fontSize = 14.sp,
            lineHeight = 22.sp
        )
    }
}
```

---

## IME 中使用 Compose 的必知注意事项

```kotlin
// 1. onCreateInputView 中包装 ComposeView
override fun onCreateInputView(): View {
    return ComposeView(this).apply {
        // 必须设置，防止 IME 内存泄漏
        setViewCompositionStrategy(
            ViewCompositionStrategy.DisposeOnDetachedFromWindow
        )
        setContent {
            MemeImeTheme { KeyboardRoot(...) }
        }
    }
}

// 2. IME 中无 lifecycle，协程 Scope 需手动管理
class MemeInputMethodService : InputMethodService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()  // 必须取消，防止泄漏
    }
}

// 3. 启动 Activity（如管理 App）必须加 FLAG
val intent = Intent(this, ManagerActivity::class.java).apply {
    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
startActivity(intent)
```

---

## 图片提交到目标 App

```kotlin
// 支持 commitContent 的 App（微信/QQ等）
fun commitMemeImage(uri: Uri, mimeType: String) {
    val inputContentInfo = InputContentInfoCompat(
        uri,
        ClipDescription("meme", arrayOf(mimeType)),
        null
    )
    InputConnectionCompat.commitContent(
        currentInputConnection,
        currentInputEditorInfo,
        inputContentInfo,
        InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION,
        null
    )
}

// 降级方案：写入剪贴板
fun copyMemeToClipboard(uri: Uri) {
    val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newUri(contentResolver, "meme", uri)
    clipboard.setPrimaryClip(clip)
    // Toast 提示用户手动粘贴
}
```

---

## 代码生成检查清单

Claude Code 在生成 MemeIME UI 代码时，必须验证：

- [ ] 所有颜色使用 `MemeImeColors.xxx`，无硬编码十六进制
- [ ] 所有尺寸使用 `MemeImeDimens.xxx`，无硬编码 dp/sp
- [ ] 按键组件有按下动画（scale + haptic）
- [ ] 动态出现的组件有进场动画
- [ ] Loading 状态有 shimmer 占位效果
- [ ] GIF 使用 `GifDecoder.Factory()` 支持
- [ ] IME 的 ComposeView 设置了 `DisposeOnDetachedFromWindow`
- [ ] 协程 Scope 在 `onDestroy` 中取消
- [ ] 图片提交有 commitContent + 剪贴板双方案
