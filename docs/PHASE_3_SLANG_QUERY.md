# Phase 3：热梗查询功能

---

## 1. 阶段目标与验收标准

### 目标

实现长按候选词一键查询网络热梗含义的功能。查询结果以精致的底部弹出卡片展示，支持 Room 本地缓存（同词 24h 内不重复请求）。

### 验收标准（可测试的具体行为）

1. **长按触发**：长按候选词栏中的任意候选词，触发热梗查询
2. **底部卡片弹出**：查询开始后，底部弹出 SlangCard（带 spring 动画），显示 Loading 状态
3. **结果展示**：Kimi API 返回后，卡片显示四大板块：含义 / 来源 / 用法示例 / 流行时间
4. **卡片关闭**：点击遮罩层、点击 × 按钮、按返回键，卡片以 slideOut 动画关闭
5. **缓存命中**：同一词语 24 小时内第二次查询，直接从 Room 读取，不发起网络请求（可通过 Network Inspector 验证）
6. **离线不 Crash**：无网络时查询失败，显示友好提示 "网络不可用，请稍后再试"，不崩溃
7. **查询不影响打字**：查询过程在后台进行，不阻塞键盘输入
8. **文字自适应**：词语标题字号根据字长自动缩放，避免超长词溢出（最长 6 个字）

---

## 2. 前置条件

### 2.1 依赖 Phase 2 的产出

- CandidateBar 已实现 `onCandidateLongPress` 回调（Phase 1 预留）
- KeyboardViewModel 输入管线完整
- 网络层（OkHttp）可用
- DataStore UserPrefs 可用（存 API Key）

### 2.2 环境/工具准备

| 项目 | 说明 |
|------|------|
| Kimi API Key | platform.moonshot.cn → 申请 API Key（有免费额度） |
| Kimi API Key 配置 | 加入 `local.properties`：`KIMI_API_KEY=sk-xxx` |

### 2.3 前置知识

- Kimi API 兼容 OpenAI 格式，请求结构：
  ```json
  {
    "model": "moonshot-v1-8k",
    "messages": [...],
    "temperature": 0.3
  }
  ```
- `web_search` 通过 `tools` 参数开启
- Room 数据库基本用法（Entity + DAO + Database）

---

## 3. 任务列表

| 序号 | 任务 | 涉及文件 | 复杂度 | 依赖 |
|------|------|----------|--------|------|
| 3.1 | Room 数据库搭建 | `SlangCacheEntity.kt`, `SlangCacheDao.kt`, `AppDatabase.kt` | 简单 | — |
| 3.2 | Kimi API Service | `KimiApiService.kt`, `SlangExplanation.kt` | 中等 | — |
| 3.3 | SlangRepository（缓存+查询） | `SlangRepository.kt` | 中等 | 3.1, 3.2 |
| 3.4 | SlangCard UI 组件 | `SlangCard.kt` | 中等 | — |
| 3.5 | 长按触发链路 | 修改 `KeyboardViewModel.kt`, `MemeInputMethodService.kt` | 简单 | 3.3, 3.4 |
| 3.6 | KeyboardRoot 整合 | 修改 `KeyboardRoot` | 简单 | 3.5 |
| 3.7 | 真机测试 + Prompt 调优 | — | 中等 | 全部 |

---

## 4. 每个任务的详细实现说明

### 任务 3.1：Room 数据库搭建

#### 文件清单

| 文件 | 操作 |
|------|------|
| `app/src/main/.../data/db/SlangCacheEntity.kt` | 新建 |
| `app/src/main/.../data/db/SlangCacheDao.kt` | 新建 |
| `app/src/main/.../data/db/AppDatabase.kt` | 新建 |
| `app/build.gradle.kts` | 修改（添加 Room 依赖 + kapt 插件） |

#### build.gradle.kts 新增依赖

```kotlin
// 确保有 kapt 插件
plugins {
    id("org.jetbrains.kotlin.kapt")
}

dependencies {
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    kapt("androidx.room:room-compiler:2.6.1")
}
```

#### SlangCacheEntity.kt

```kotlin
package com.memeime.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "slang_cache")
data class SlangCacheEntity(
    @PrimaryKey
    val word: String,
    val meaning: String,
    val origin: String,
    val example: String,
    val period: String,
    val createdAt: Long = System.currentTimeMillis(),
    val expireAfterMs: Long = 24 * 60 * 60 * 1000L,  // 24 小时
) {
    fun isExpired(): Boolean {
        return System.currentTimeMillis() > createdAt + expireAfterMs
    }
}
```

#### SlangCacheDao.kt

```kotlin
package com.memeime.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface SlangCacheDao {

    @Query("SELECT * FROM slang_cache WHERE word = :word LIMIT 1")
    suspend fun getByWord(word: String): SlangCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: SlangCacheEntity)

    @Query("DELETE FROM slang_cache WHERE word = :word")
    suspend fun delete(word: String)

    @Query("DELETE FROM slang_cache WHERE createdAt + expireAfterMs < :now")
    suspend fun deleteExpired(now: Long = System.currentTimeMillis())

    @Query("SELECT COUNT(*) FROM slang_cache")
    suspend fun count(): Int
}
```

#### AppDatabase.kt

```kotlin
package com.memeime.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [SlangCacheEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun slangCacheDao(): SlangCacheDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "memeime.db"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
```

#### IME 中数据库初始化

```kotlin
// 在 MemeInputMethodService.onCreate() 中初始化
override fun onCreate() {
    super.onCreate()
    val db = AppDatabase.getInstance(this)
    val pinyinEngine = PinyinEngine(this)
    // ...
}
```

#### 边界情况

- **过期条目**：每次查询前调用 `deleteExpired()` 清理
- **数据库在 IME 中使用**：IME 是 Service，没有 Application 类，Room 需要通过 `applicationContext` 初始化（Service 的 `this` 本身也是 Context，直接传即可）
- **多线程访问**：DAO 方法已声明 `suspend`，自动在 Room 的后台线程执行

---

### 任务 3.2：Kimi API Service

#### 文件清单

| 文件 | 操作 |
|------|------|
| `app/src/main/.../slang/model/SlangExplanation.kt` | 新建 |
| `app/src/main/.../slang/KimiApiService.kt` | 新建 |

#### SlangExplanation.kt

```kotlin
package com.memeime.slang.model

data class SlangExplanation(
    val word: String,
    val meaning: String,
    val origin: String,
    val example: String,
    val period: String,
)
```

#### KimiApiService.kt

```kotlin
package com.memeime.slang

import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import com.memeime.slang.model.SlangExplanation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

class KimiApiService(
    private val apiKey: String,
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)  // 联网搜索可能较慢
        .build()

    private val gson = Gson()

    suspend fun querySlang(word: String): SlangExplanation = withContext(Dispatchers.IO) {
        val messages = listOf(
            ChatMessage("system", SYSTEM_PROMPT),
            ChatMessage("user", "请解释「$word」")
        )

        val body = gson.toJson(
            mapOf(
                "model" to "moonshot-v1-8k",
                "messages" to messages,
                "temperature" to 0.3,
                "tools" to listOf(
                    mapOf(
                        "type" to "web_search",
                        "web_search" to mapOf(
                            "enable" to true
                        )
                    )
                )
            )
        )

        val requestBody = body.toRequestBody("application/json".toMediaType())
        val request = Request.Builder()
            .url("https://api.moonshot.cn/v1/chat/completions")
            .header("Authorization", "Bearer $apiKey")
            .header("Content-Type", "application/json")
            .post(requestBody)
            .build()

        val response = client.newCall(request).execute()

        if (!response.isSuccessful) {
            throw IOException("Kimi API error: ${response.code} ${response.message}")
        }

        val responseBody = response.body?.string()
            ?: throw IOException("Empty response body")

        val chatResponse = gson.fromJson(responseBody, ChatResponse::class.java)
        val content = chatResponse.choices
            .firstOrNull()
            ?.message
            ?.content
            ?: throw IOException("No content in response")

        // 解析 Kimi 返回的 JSON
        parseKimiResponse(word, content)
    }

    private fun parseKimiResponse(word: String, rawContent: String): SlangExplanation {
        // Kimi 可能返回带 markdown 代码块的 JSON，需清洗
        val jsonStr = rawContent
            .replace("```json", "")
            .replace("```", "")
            .trim()

        return try {
            val parsed = gson.fromJson(jsonStr, KimiResponseJson::class.java)
            SlangExplanation(
                word = word,
                meaning = parsed.meaning ?: "暂无解释",
                origin = parsed.origin ?: "暂无来源信息",
                example = parsed.example ?: "暂无用例",
                period = parsed.period ?: "流行时间未知",
            )
        } catch (e: Exception) {
            // 如果 Kimi 返回了非 JSON 格式，直接当作文本
            SlangExplanation(
                word = word,
                meaning = rawContent,
                origin = "暂无来源信息",
                example = "暂无用例",
                period = "流行时间未知",
            )
        }
    }

    companion object {
        private const val SYSTEM_PROMPT = """你是一个专门解释中文网络用语的助手。
用简洁口语化的方式回答，总字数不超过 150 字。
回复格式必须是 JSON，字段如下：
{
  "meaning": "一句话含义",
  "origin": "来源出处",
  "example": "对话示例（格式：A: xxx / B: xxx）",
  "period": "大概流行时间"
}
不要输出 JSON 以外的任何内容。"""
    }

    // 内部数据类
    private data class ChatMessage(val role: String, val content: String)
    private data class ChatResponse(val choices: List<Choice>)
    private data class Choice(val message: ChatMessage)
    private data class KimiResponseJson(
        val meaning: String?,
        val origin: String?,
        val example: String?,
        val period: String?,
    )
}
```

#### System Prompt 调优要点

- **"只输出 JSON"是最关键的约束**，Kimi 有时会添加解释性文字，`parseKimiResponse` 必须处理 markdown 代码块清洗
- **字数限制 150 字**：防止 Kimi 输出过长，影响卡片排版
- **Temperature = 0.3**：降低随机性，保证输出格式稳定
- **web_search 工具**：让 Kimi 自行决定是否联网（它会自动判断该词是否需要联网查询）

#### 边界情况

- **Kimi 返回非 JSON**：`parseKimiResponse` 捕获解析异常，将原始内容填入 meaning 字段
- **API 超时**：`readTimeout = 30s`，超时后抛出 `SocketTimeoutException`，上层 Repository 处理
- **网络不可用**：OkHttp 自动抛出 `UnknownHostException` 或 `ConnectException`
- **API Key 耗尽**：Kimi 返回 429（限流）或 401（无效 Key），抛出 IOException

---

### 任务 3.3：SlangRepository（缓存 + 查询）

#### 文件清单

| 文件 | 操作 |
|------|------|
| `app/src/main/.../slang/SlangRepository.kt` | 新建 |

#### SlangRepository.kt

```kotlin
package com.memeime.slang

import com.memeime.data.db.SlangCacheDao
import com.memeime.data.db.SlangCacheEntity
import com.memeime.slang.model.SlangExplanation

class SlangRepository(
    private val kimiApiService: KimiApiService,
    private val cacheDao: SlangCacheDao,
) {

    suspend fun query(word: String): Result<SlangExplanation> {
        // 0. 清理过期缓存
        cacheDao.deleteExpired()

        // 1. 查本地缓存
        val cached = cacheDao.getByWord(word)
        if (cached != null && !cached.isExpired()) {
            return Result.success(cached.toExplanation())
        }

        // 2. 调用 Kimi API
        return try {
            val explanation = kimiApiService.querySlang(word)

            // 3. 写入缓存
            cacheDao.insert(
                SlangCacheEntity(
                    word = word,
                    meaning = explanation.meaning,
                    origin = explanation.origin,
                    example = explanation.example,
                    period = explanation.period,
                )
            )

            Result.success(explanation)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun clearAllCache() {
        cacheDao.deleteExpired(System.currentTimeMillis() + Long.MAX_VALUE)
    }

    private fun SlangCacheEntity.toExplanation() = SlangExplanation(
        word = word,
        meaning = meaning,
        origin = origin,
        example = example,
        period = period,
    )
}
```

#### 缓存策略总结

```
查询流程:
  1. 清理过期条目（超过 24h）
  2. 查 Room 缓存 → 缓存命中且未过期 → 直接返回
  3. 缓存未命中/已过期 → 调用 Kimi API
  4. API 返回成功 → 写入缓存（REPLACE 策略，同词更新）
  5. API 失败 → 返回 Result.failure
```

#### 边缘场景处理

- **缓存中无此词**：`getByWord` 返回 null，走 API 调用
- **缓存过期**：视为未命中，重新 API 查询并更新
- **API 失败**：不写入缓存，由 UI 层展示错误信息
- **并发查询同一词**：未做锁处理（同一个词的并发查询场景极少），Room 的 REPLACE 策略保证最终一致性

---

### 任务 3.4：SlangCard UI 组件

#### 文件清单

| 文件 | 操作 |
|------|------|
| `app/src/main/.../ui/slang/SlangCard.kt` | 新建 |

#### SlangCard.kt

严格按照 `android-ime-ui-final.skill` 中的 SlangCard 规范实现：

```kotlin
package com.memeime.ui.slang

import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.memeime.slang.model.SlangExplanation
import com.memeime.ui.keyboard.MemeImeColors
import com.memeime.ui.keyboard.MemeImeDimens

@Composable
fun SlangCard(
    word: String,
    explanation: SlangExplanation?,
    isLoading: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onRetry: (() -> Unit)? = null,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        // 半透明背景遮罩
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.5f))
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() }
                ) { onDismiss() }
        )

        // 卡片主体
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter),
            shape = RoundedCornerShape(
                topStart = MemeImeDimens.slangCardCorner,
                topEnd = MemeImeDimens.slangCardCorner,
            ),
            colors = CardDefaults.cardColors(
                containerColor = MemeImeColors.cardBg
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(
                modifier = Modifier.padding(MemeImeDimens.slangCardPadding)
            ) {
                // 顶部行：词语标题 + 关闭按钮
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "「$word」",
                        color = MemeImeColors.candidateText,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "关闭",
                            tint = MemeImeColors.keyTextSecondary
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                Divider(color = MemeImeColors.divider, thickness = 1.dp)
                Spacer(Modifier.height(MemeImeDimens.slangSectionSpacing))

                when {
                    isLoading -> {
                        // Shimmer loading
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
                    }

                    errorMessage != null -> {
                        // 错误状态
                        Text(
                            text = errorMessage,
                            color = MemeImeColors.accentSecondary,
                            fontSize = 14.sp,
                        )
                        if (onRetry != null) {
                            Spacer(Modifier.height(12.dp))
                            TextButton(onClick = onRetry) {
                                Text(
                                    text = "重新查询",
                                    color = MemeImeColors.accent,
                                )
                            }
                        }
                    }

                    explanation != null -> {
                        SlangSection("📖", "含义", explanation.meaning)
                        SlangSection("🎯", "来源", explanation.origin)
                        SlangSection("💬", "用法示例", explanation.example)
                        SlangSection("🕐", "流行时间", explanation.period)
                    }
                }
            }
        }
    }
}

@Composable
private fun SlangSection(icon: String, title: String, content: String) {
    Column(
        modifier = Modifier.padding(bottom = MemeImeDimens.slangSectionSpacing)
    ) {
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

#### 状态管理（在 KeyboardViewModel 或专门的 State 中）

```kotlin
// 热梗查询状态
data class SlangQueryState(
    val isVisible: Boolean = false,
    val isLoading: Boolean = false,
    val word: String = "",
    val explanation: SlangExplanation? = null,
    val errorMessage: String? = null,
)
```

#### 注意事项

- **IME 中不能用 Dialog**：SlangCard 是一个 Compose 组件，包裹在 `KeyboardRoot` 的 `Box` 中，通过 z 轴覆盖显示
- **遮罩层**：`clickable` 设置 `indication = null` 避免波纹效果
- **滑动关闭**：Phase 3 暂不实现（Phase 4 迭代），点遮罩/×关闭即可

---

### 任务 3.5：长按触发链路

#### 修改文件

| 文件 | 操作 |
|------|------|
| `app/src/main/.../ui/keyboard/KeyboardViewModel.kt` | 修改（添加 SlangQueryState） |
| `app/src/main/.../ime/MemeInputMethodService.kt` | 修改（初始化 SlangRepository + 处理触发） |

#### KeyboardViewModel 新增

```kotlin
class KeyboardViewModel(
    private val pinyinEngine: PinyinEngine,
    private val memeRepository: MemeRepository,
    private val slangRepository: SlangRepository,  // 新增
) : ViewModel() {

    // ... 原有代码 ...

    // 热梗查询状态
    private val _slangQueryState = MutableStateFlow(SlangQueryState())
    val slangQueryState: StateFlow<SlangQueryState> = _slangQueryState.asStateFlow()

    fun onCandidateLongPress(word: String) {
        if (word.length < 2) return  // 单字不查询
        if (_slangQueryState.value.isLoading) return  // 防止重复触发

        _slangQueryState.value = SlangQueryState(
            isVisible = true,
            isLoading = true,
            word = word,
        )

        viewModelScope.launch {
            val result = slangRepository.query(word)
            result.onSuccess { explanation ->
                _slangQueryState.value = _slangQueryState.value.copy(
                    isLoading = false,
                    explanation = explanation,
                    errorMessage = null,
                )
            }.onFailure { e ->
                val msg = when {
                    e is java.net.UnknownHostException || e is java.net.ConnectException ->
                        "网络不可用，请检查网络连接"
                    e is java.net.SocketTimeoutException ->
                        "查询超时，请稍后重试"
                    else ->
                        "查询失败：${e.message?.take(30) ?: "未知错误"}"
                }
                _slangQueryState.value = _slangQueryState.value.copy(
                    isLoading = false,
                    errorMessage = msg,
                )
            }
        }
    }

    fun dismissSlangCard() {
        _slangQueryState.value = SlangQueryState()
    }
}
```

#### MemeInputMethodService 初始化链

```kotlin
class MemeInputMethodService : InputMethodService() {

    private lateinit var slangRepository: SlangRepository

    override fun onCreate() {
        super.onCreate()

        // 数据库
        val db = AppDatabase.getInstance(this)

        // 拼音引擎
        val pinyinEngine = PinyinEngine(this)

        // 表情搜索
        val memeSearchService = MemeSearchService(
            baseUrl = BuildConfig.SEARCH_API_URL,
            token = BuildConfig.SEARCH_API_TOKEN,
        )
        val memeRepository = MemeRepository(memeSearchService)

        // 热梗查询
        val kimiApiService = KimiApiService(
            apiKey = BuildConfig.KIMI_API_KEY
        )
        slangRepository = SlangRepository(
            kimiApiService = kimiApiService,
            cacheDao = db.slangCacheDao(),
        )

        keyboardViewModel = KeyboardViewModel(
            pinyinEngine = pinyinEngine,
            memeRepository = memeRepository,
            slangRepository = slangRepository,
        )
    }

    override fun onCreateInputView(): View {
        return ComposeView(this).apply {
            setViewCompositionStrategy(
                ViewCompositionStrategy.DisposeOnDetachedFromWindow
            )
            setContent {
                val slangState by keyboardViewModel.slangQueryState.collectAsState()

                Box(modifier = Modifier.fillMaxWidth()) {
                    KeyboardRoot(
                        viewModel = keyboardViewModel,
                        onCandidateLongPress = { word ->
                            keyboardViewModel.onCandidateLongPress(word)
                        },
                        // ... 其他参数
                    )

                    // SlangCard 覆盖层
                    AnimatedVisibility(
                        visible = slangState.isVisible,
                        enter = slideInVertically(
                            initialOffsetY = { it },
                            animationSpec = spring(
                                dampingRatio = 0.75f,
                                stiffness = 300f
                            )
                        ),
                        exit = slideOutVertically(
                            targetOffsetY = { it },
                            animationSpec = tween(200)
                        )
                    ) {
                        SlangCard(
                            word = slangState.word,
                            explanation = slangState.explanation,
                            isLoading = slangState.isLoading,
                            errorMessage = slangState.errorMessage,
                            onDismiss = { keyboardViewModel.dismissSlangCard() },
                            onRetry = {
                                keyboardViewModel.onCandidateLongPress(slangState.word)
                            },
                        )
                    }
                }
            }
        }
    }
}
```

#### 边界情况

- **长按空字符串或单字**：`onCandidateLongPress` 中 `word.length < 2` 检查，直接 return
- **查询过程中再次长按**：`isLoading` 检查，防止重复调用
- **快速打开关闭**：`dismissSlangCard()` 重置状态，新的打开请求会覆盖旧状态
- **Kimi 返回内容包含代码块标记**：`parseKimiResponse` 已处理 markdown 代码块清洗

---

### 任务 3.6：KeyboardRoot 整合

#### 修改文件

| 文件 | 操作 |
|------|------|
| `app/src/main/.../ui/keyboard/KeyboardView.kt` 中的 `KeyboardRoot` | 修改（SlangCard 已在 Service 层处理，这里不需要改） |

实际上，SlangCard 的 `AnimatedVisibility` 已经放在 `MemeInputMethodService` 的 Compose 层级了（在 KeyboardRoot 的外层 Box 中），这样 SlangCard 与键盘内容解耦，不影响 KeyboardRoot 的布局结构。

---

### 任务 3.7：真机测试 + Prompt 调优

#### 测试词库

建议准备以下测试词验证 Kimi 结果质量：

| 词语 | 类型 | 验证要点 |
|------|------|----------|
| 蚌埠住了 | 谐音梗 | 含义 + 来源正确 |
| i人/e人 | 新造词 | 联网搜索获取最新信息 |
| 绝绝子 | 网络流行语 | 含义准确 |
| 内卷 | 社会热词 | 来源解释完整 |
| 耗子尾汁 | 方言梗 | 出处识别 |
| sry | 英文缩写 | 中文语境解释 |
| 典 | 单字 | 应被 length < 2 拦截 |

#### Prompt 调优

如果 Kimi 输出格式有问题（如含义字段太长、缺少某些字段），调整 `SYSTEM_PROMPT`：

```
问题：含义输出太长      → 改为 "一句话含义（≤20字）"
问题：不输出 JSON      → 加强 "不要输出 JSON 以外的任何内容。不要加解释。"
问题：示例格式不统一    → 改为 "对话示例（严格格式：A: xxx / B: xxx）"
问题：Kimi 不联网       → 检查 tools.web_search.enable 参数是否正确传递
```

---

## 5. 测试验证方法

### 5.1 Room 缓存测试

```kotlin
// 在 Android Studio 中通过 Database Inspector 验证：
// 1. View → Tool Windows → App Inspection
// 2. 选择运行中的进程 → 查看 memeime.db → slang_cache 表
// 3. 查询一个词 → 确认表中新增一行
// 4. 再次查询 → 确认没有新增（缓存命中）
// 5. 修改 createdAt 为 25 小时前 → 确认缓存被更新
```

### 5.2 Kimi API 测试

```bash
curl https://api.moonshot.cn/v1/chat/completions \
  -H "Authorization: Bearer sk-your-key" \
  -H "Content-Type: application/json" \
  -d '{
    "model": "moonshot-v1-8k",
    "messages": [
      {"role": "system", "content": "你是中文网络用语解释助手。回复必须是JSON：{\"meaning\":\"\",\"origin\":\"\",\"example\":\"\",\"period\":\"\"}。不要输出JSON以外的内容。"},
      {"role": "user", "content": "请解释「蚌埠住了」"}
    ],
    "temperature": 0.3
  }'
```

### 5.3 真机端到端测试

```
1. 安装 APK + 启用 MemeIME
2. 在微信中输入：
   - 输入 "wo" → 候选词栏显示 "我/喔/握..."
   - 长按 "我" → 不应触发（单字被拦截）
3. 输入 "bangbuzhule" → 候选词显示 "蚌埠住了"
   - 长按 "蚌埠住了" → 底部弹出卡片
   - 卡片显示 Loading 占位
   - 2-5 秒后显示解释内容
   - 点遮罩层 → 卡片关闭
4. 再次长按 "蚌埠住了" → 秒出结果（缓存命中）
5. 切到飞行模式 → 长按查词 → 显示"网络不可用"
   - 不崩溃
6. 连续快速长按 3 次 → 不重复查询
7. 输入正常打字 → 不受查询影响
```

---

## 6. 本阶段结束 Checklist

### 数据层

- [ ] Room 数据库正确创建，slang_cache 表可见
- [ ] 缓存读写在 Database Inspector 中可验证
- [ ] 24h 过期逻辑正确（可通过修改系统时间 / 手动改 DB 测试）
- [ ] 过期条目清理正常

### Kimi API

- [ ] API 调用成功，返回格式正确的解释
- [ ] System Prompt 输出基本稳定（>80% 符合 JSON 格式）
- [ ] 联网搜索开启（新梗能查到最新信息）
- [ ] parseKimiResponse 能处理 Kimi 返回的 markdown 包装
- [ ] API 超时 / 网络错误有正确异常处理

### UI

- [ ] 长按候选词正确触发热梗查询
- [ ] 单字（<2 字符）不触发查询
- [ ] 查询中显示 Loading shimmer
- [ ] 查询结果按四段式显示（含义/来源/示例/流行时间）
- [ ] 遮罩层点击 + × 按钮可关闭卡片
- [ ] 卡片进出动画流畅（Spring 进场 + tween 退场）
- [ ] 网络错误状态有友好提示 + 重试按钮

### 代码质量

- [ ] 所有颜色/尺寸使用 MemeImeColors/MemeImeDimens
- [ ] 网络请求在协程中执行
- [ ] Room 操作使用 suspend 函数
- [ ] API Key 在 local.properties 中，未硬编码
- [ ] 无内存泄漏（协程 Scope 正确管理）

---

> 进入 Phase 4 的条件：以上所有 Checklist 项全部通过。
