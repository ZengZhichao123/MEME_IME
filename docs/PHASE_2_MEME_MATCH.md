# Phase 2：表情匹配功能

---

## 1. 阶段目标与验收标准

### 目标

实现完整的表情包入库 → 检索 → 推荐 → 上屏链路。用户可以在打字停顿后看到从个人表情库匹配的表情包，点击即可发送。

### 验收标准（可测试的具体行为）

1. **后端服务可访问**：Docker 部署 Qdrant + 入库服务 + 检索服务后，curl 请求 `/search` 接口能返回正常 JSON
2. **图片入库成功**：通过管理 App 上传一张 GIF/图片，添加标签，确认入库后在 Qdrant 中存在对应向量
3. **表情推荐触发**：在任意 App 中打字并停顿 1 秒，键盘上方出现表情栏（MemeBar），展示匹配的表情缩略图
4. **GIF 自动播放**：表情栏中的 GIF 自动播放（Coil GIF 支持）
5. **表情点击发送**：点击表情卡片，图片提交到目标输入框（微信支持 commitContent）
6. **表情栏收起**：继续打字时表情栏自动收起（新输入取消 debounce）
7. **Loading 状态**：停顿后表情尚未返回时，MemeBar 显示 shimmer 占位动画
8. **无匹配时不打扰**：相似度低于阈值或无匹配时，表情栏不出现
9. **表情库管理**：管理 App 可查看已入库表情列表，支持删除

---

## 2. 前置条件

### 2.1 依赖 Phase 1 的产出

- 完整的基础键盘 UI（KeyboardView + CandidateBar）
- Compose 主题系统（MemeImeColors / MemeImeDimens）
- KeyboardViewModel + PinyinEngine 输入管线
- IME Service 可正常接收输入事件

### 2.2 环境/工具准备

| 项目 | 说明 |
|------|------|
| 云服务器 | 国内 ECS（阿里云/腾讯云），2核4G 起步，安装 Docker |
| 域名（可选） | 绑定到 ECS，用于 Android 端 API 调用 |
| Docker + Docker Compose | 服务器上已安装 |
| 阿里云 DashScope 账号 | 用于通义千问 VL + Embedding API |
| 通义千问 API Key | dashscope.console.aliyun.com → 获取 sk-xxx |
| Python 3.11+ | 服务器端 |
| 测试图片 | 20 张表情包图片（含 GIF），准备上传测试 |

### 2.3 账号注册

| 平台 | 地址 | 用途 |
|------|------|------|
| 阿里云 DashScope | dashscope.aliyun.com | VL 描述 + Embedding |
| 可选：阿里云 OSS | oss.console.aliyun.com | 图片存储（也可用服务器本地磁盘） |

---

## 3. 任务列表

| 序号 | 任务 | 涉及文件 | 复杂度 | 依赖 |
|------|------|----------|--------|------|
| 2.1 | 服务器环境准备 + Docker 部署 | 服务器操作（docker-compose.yml, .env） | 中等 | — |
| 2.2 | 检索服务实现 | `backend/search/*` | 中等 | 2.1 |
| 2.3 | 入库服务 — VL 描述 + OCR + 抽帧 | `backend/ingest/*` | 复杂 | 2.1 |
| 2.4 | 入库服务 — Embedding + Qdrant 写入 | `backend/ingest/embed.py`, `main.py` | 中等 | 2.3 |
| 2.5 | 后端联调测试 | — | 简单 | 2.2, 2.4 |
| 2.6 | 管理 App — 图片选择 + 标签 + 上传 | `manager/ManagerActivity.kt`, `UploadActivity.kt` 等 | 复杂 | 2.5 |
| 2.7 | IME — MemeSearchService（网络调用） | `meme/MemeSearchService.kt` | 中等 | 2.5 |
| 2.8 | IME — 停顿检测机制 | 修改 `KeyboardViewModel.kt` | 中等 | 2.7 |
| 2.9 | IME — MemeBar UI + MemeCard | `ui/candidate/MemeBar.kt` | 中等 | 2.8 |
| 2.10 | IME — 表情提交 + 本地缓存 | 修改 `MemeInputMethodService.kt`, `meme/MemeCache.kt` | 中等 | 2.9 |
| 2.11 | 真机全链路测试 | — | 中等 | 全部 |

---

## 4. 每个任务的详细实现说明

### 任务 2.1：服务器环境准备 + Docker 部署

#### 文件清单

| 文件 | 操作 |
|------|------|
| `backend/docker-compose.yml` | 新建 |
| `backend/.env` | 新建（不提交 git） |
| `backend/.env.example` | 新建（提交到 git，无真实 Key） |
| `backend/requirements.txt` | 新建 |

#### docker-compose.yml

```yaml
version: '3.8'
services:
  qdrant:
    image: qdrant/qdrant:latest
    ports:
      - "6333:6333"
      - "6334:6334"
    volumes:
      - ./qdrant_data:/qdrant/storage
    restart: unless-stopped

  ingest-service:
    build: ./ingest
    ports:
      - "8001:8001"
    env_file:
      - .env
    environment:
      - QDRANT_HOST=qdrant
      - QDRANT_PORT=6333
    volumes:
      - ./meme_images:/data/meme_images
    depends_on:
      - qdrant
    restart: unless-stopped

  search-service:
    build: ./search
    ports:
      - "8002:8002"
    env_file:
      - .env
    environment:
      - QDRANT_HOST=qdrant
      - QDRANT_PORT=6333
    depends_on:
      - qdrant
    restart: unless-stopped
```

#### requirements.txt

```
fastapi==0.111.0
uvicorn==0.30.0
qdrant-client==1.9.0
dashscope==1.19.0
paddleocr==2.7.3
paddlepaddle==2.6.1
Pillow==10.3.0
python-multipart==0.0.9
httpx==0.27.0
python-dotenv==1.0.1
```

#### .env.example

```env
DASHSCOPE_API_KEY=sk-your-key-here
INGEST_TOKEN=your-ingest-token
SEARCH_TOKEN=your-search-token
STORAGE_PATH=/data/meme_images
```

#### 服务器上操作

```bash
# 1. SSH 到服务器
# 2. 安装 Docker（如果未安装）
curl -fsSL https://get.docker.com | sh

# 3. 上传 backend/ 目录到服务器
scp -r backend/ user@server:/opt/memeime/

# 4. 配置 .env
cd /opt/memeime/backend
cp .env.example .env
vim .env  # 填入真实 API Key

# 5. 启动
docker compose up -d

# 6. 验证
curl http://localhost:6333/health  # Qdrant
curl http://localhost:8002/health  # 检索服务
```

#### Qdrant Collection 初始化

部署完成后需要创建 collection：

```bash
# 通过 Qdrant API 创建
curl -X PUT http://localhost:6333/collections/memes \
  -H "Content-Type: application/json" \
  -d '{
    "vectors": {
      "size": 1536,
      "distance": "Cosine"
    }
  }'
```

---

### 任务 2.2：检索服务实现

#### 文件清单

| 文件 | 操作 |
|------|------|
| `backend/search/main.py` | 新建 |
| `backend/search/vector_search.py` | 新建 |
| `backend/search/Dockerfile` | 新建 |
| `backend/search/requirements.txt` | 新建 |

#### backend/search/main.py

```python
from fastapi import FastAPI, HTTPException, Header
from pydantic import BaseModel, Field
from typing import List, Optional
import os
from vector_search import VectorSearcher

app = FastAPI(title="MemeIME Search Service")
searcher: Optional[VectorSearcher] = None

EXPECTED_SEARCH_TOKEN = os.environ.get("SEARCH_TOKEN", "test-token")

class SearchRequest(BaseModel):
    text: str = Field(..., min_length=1, max_length=200)
    top_k: int = Field(default=8, ge=1, le=20)
    threshold: float = Field(default=0.65, ge=0.0, le=1.0)

class MemeResult(BaseModel):
    id: str
    url: str
    score: float
    thumbnail_url: str = ""
    labels: List[str] = []

class SearchResponse(BaseModel):
    results: List[MemeResult]
    query_time_ms: float

@app.on_event("startup")
async def startup():
    global searcher
    searcher = VectorSearcher(
        qdrant_host=os.environ.get("QDRANT_HOST", "localhost"),
        qdrant_port=int(os.environ.get("QDRANT_PORT", "6333")),
        dashscope_api_key=os.environ.get("DASHSCOPE_API_KEY", ""),
        collection_name="memes",
    )

@app.get("/health")
async def health():
    return {"status": "ok"}

@app.post("/search", response_model=SearchResponse)
async def search_memes(
    request: SearchRequest,
    authorization: str = Header(default=""),
):
    # 鉴权
    token = authorization.replace("Bearer ", "")
    if token != EXPECTED_SEARCH_TOKEN:
        raise HTTPException(status_code=401, detail="Invalid token")

    results, query_time_ms = await searcher.search(
        text=request.text,
        top_k=request.top_k,
        threshold=request.threshold,
    )
    return SearchResponse(
        results=[
            MemeResult(
                id=r["id"],
                url=r["url"],
                score=r["score"],
                labels=r.get("labels", []),
            )
            for r in results
        ],
        query_time_ms=query_time_ms,
    )
```

#### backend/search/vector_search.py

```python
import time
import httpx
from qdrant_client import QdrantClient
from qdrant_client.models import SearchParams

class VectorSearcher:
    def __init__(self, qdrant_host: str, qdrant_port: int,
                 dashscope_api_key: str, collection_name: str):
        self.qdrant = QdrantClient(host=qdrant_host, port=qdrant_port)
        self.dashscope_api_key = dashscope_api_key
        self.collection_name = collection_name
        self.embed_url = "https://dashscope.aliyuncs.com/api/v1/services/embeddings/text-embedding/text-embedding"

    async def get_embedding(self, text: str) -> list[float]:
        """调用通义 text-embedding-v3 获取文本向量"""
        async with httpx.AsyncClient(timeout=30) as client:
            response = await client.post(
                self.embed_url,
                headers={
                    "Authorization": f"Bearer {self.dashscope_api_key}",
                    "Content-Type": "application/json",
                },
                json={
                    "model": "text-embedding-v3",
                    "input": {"texts": [text]},
                },
            )
            data = response.json()
            return data["output"]["embeddings"][0]["embedding"]

    async def search(self, text: str, top_k: int, threshold: float):
        start = time.time()

        # Step 1: 文本 → 向量
        query_vector = await self.get_embedding(text)

        # Step 2: Qdrant 检索
        results = self.qdrant.search(
            collection_name=self.collection_name,
            query_vector=query_vector,
            limit=top_k,
            score_threshold=threshold,
        )

        elapsed = (time.time() - start) * 1000

        return [
            {
                "id": str(r.id),
                "url": r.payload.get("url", ""),
                "score": r.score,
                "labels": r.payload.get("labels", []),
            }
            for r in results
        ], elapsed
```

#### backend/search/Dockerfile

```dockerfile
FROM python:3.11-slim
WORKDIR /app
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt
COPY . .
CMD ["uvicorn", "main:app", "--host", "0.0.0.0", "--port", "8002"]
```

#### 安全注意

- Token 鉴权：虽然简单，但对个人使用足够。Android 端 Token 存于 `local.properties`（不提交 git），服务器端 Token 存于 `.env`
- 输入验证：`text` 最多 200 字符，防止恶意超长请求
- SSRF 防护：图片 URL 在 Android 端加载时也要验证域名

---

### 任务 2.3：入库服务 — VL 描述 + OCR + GIF 抽帧

#### 文件清单

| 文件 | 操作 |
|------|------|
| `backend/ingest/main.py` | 新建 |
| `backend/ingest/vl_describe.py` | 新建 |
| `backend/ingest/ocr.py` | 新建 |
| `backend/ingest/gif_extract.py` | 新建 |
| `backend/ingest/Dockerfile` | 新建 |
| `backend/ingest/requirements.txt` | 新建 |

#### backend/ingest/vl_describe.py

```python
import dashscope
from dashscope import MultiModalConversation

async def qwen_vl_describe(image_path: str, api_key: str) -> str:
    """使用通义千问VL描述图片内容和情绪语境"""
    dashscope.api_key = api_key
    messages = [{
        "role": "user",
        "content": [
            {"image": f"file://{image_path}"},
            {"text": (
                "请用20-40字描述这张图片的：\n"
                "1. 画面内容（人物/动作/表情）\n"
                "2. 传达的情绪或态度\n"
                "3. 适合在什么对话场景使用\n"
                "只输出描述文字，不要编号。"
            )}
        ]
    }]
    response = MultiModalConversation.call(
        model='qwen-vl-max',
        messages=messages,
    )
    return response.output.choices[0].message.content[0]['text']
```

#### backend/ingest/ocr.py

```python
from paddleocr import PaddleOCR

# 全局单例，避免每次调用重新加载模型
ocr = PaddleOCR(use_angle_cls=True, lang='ch', use_gpu=False)

def extract_text(image_path: str) -> str:
    """提取图片中的文字"""
    result = ocr.ocr(image_path, cls=True)
    if not result or not result[0]:
        return ""
    lines = [line[1][0] for line in result[0] if line[1][1] > 0.5]
    return " ".join(lines)
```

#### backend/ingest/gif_extract.py

```python
import subprocess
import os
import uuid

def extract_gif_frames(gif_path: str, output_dir: str, count: int = 3) -> list[str]:
    """
    抽取 GIF 的首帧、中间帧、末帧
    返回帧文件路径列表
    """
    # 1. 获取 GIF 总帧数
    result = subprocess.run(
        ["ffprobe", "-v", "error", "-select_streams", "v:0",
         "-count_packets", "-show_entries", "stream=nb_read_packets",
         "-of", "csv=p=0", gif_path],
        capture_output=True, text=True
    )
    total_frames = int(result.stdout.strip() or "1")

    if total_frames <= 3:
        indices = list(range(total_frames))
    else:
        indices = [0, total_frames // 2, total_frames - 1]

    frame_paths = []
    for idx in indices:
        output_path = os.path.join(
            output_dir, f"{uuid.uuid4().hex}_frame_{idx}.png"
        )
        subprocess.run(
            ["ffmpeg", "-i", gif_path, "-vf", f"select=eq(n\\,{idx})",
             "-vframes", "1", output_path, "-y"],
            capture_output=True
        )
        frame_paths.append(output_path)

    return frame_paths
```

#### 服务器依赖

FFmpeg 需要预装在服务器上：

```bash
apt-get update && apt-get install -y ffmpeg
```

Docker 构建时在 Dockerfile 中加入：

```dockerfile
RUN apt-get update && apt-get install -y ffmpeg libgl1-mesa-glx libgomp1 && rm -rf /var/lib/apt/lists/*
```

---

### 任务 2.4：入库服务 — Embedding + Qdrant 写入

#### backend/ingest/embed.py

```python
import httpx
import time

async def get_embedding(text: str, api_key: str) -> list[float]:
    """调用通义 text-embedding-v3"""
    async with httpx.AsyncClient(timeout=30) as client:
        response = await client.post(
            "https://dashscope.aliyuncs.com/api/v1/services/embeddings/text-embedding/text-embedding",
            headers={
                "Authorization": f"Bearer {api_key}",
                "Content-Type": "application/json",
            },
            json={
                "model": "text-embedding-v3",
                "input": {"texts": [text]},
            },
        )
        data = response.json()
        return data["output"]["embeddings"][0]["embedding"]
```

#### backend/ingest/main.py（核心入库接口）

```python
import os
import uuid
import time
from fastapi import FastAPI, UploadFile, HTTPException, Header, Form
from typing import List
import aiofiles
from vl_describe import qwen_vl_describe
from ocr import extract_text
from gif_extract import extract_gif_frames
from embed import get_embedding
from qdrant_client import QdrantClient
from qdrant_client.models import PointStruct

app = FastAPI(title="MemeIME Ingest Service")

DASHSCOPE_API_KEY = os.environ.get("DASHSCOPE_API_KEY", "")
EXPECTED_TOKEN = os.environ.get("INGEST_TOKEN", "test-token")
STORAGE_PATH = os.environ.get("STORAGE_PATH", "/data/meme_images")
QDRANT_HOST = os.environ.get("QDRANT_HOST", "localhost")
QDRANT_PORT = int(os.environ.get("QDRANT_PORT", "6333"))

os.makedirs(STORAGE_PATH, exist_ok=True)

@app.get("/health")
async def health():
    return {"status": "ok"}

@app.post("/ingest")
async def ingest_image(
    file: UploadFile,
    labels: List[str] = Form(default=[]),
    authorization: str = Header(default=""),
):
    # 鉴权
    token = authorization.replace("Bearer ", "")
    if token != EXPECTED_TOKEN:
        raise HTTPException(status_code=401, detail="Invalid token")

    # Step 1: 保存文件到本地存储
    file_ext = file.filename.split(".")[-1] if file.filename else "png"
    file_id = uuid.uuid4().hex
    saved_path = os.path.join(STORAGE_PATH, f"{file_id}.{file_ext}")
    async with aiofiles.open(saved_path, "wb") as f:
        content = await file.read()
        await f.write(content)

    is_gif = file.content_type == "image/gif" or file_ext.lower() == "gif"

    # Step 2: GIF 处理（抽取关键帧）
    if is_gif:
        frame_dir = os.path.join(STORAGE_PATH, "frames")
        os.makedirs(frame_dir, exist_ok=True)
        frames = extract_gif_frames(saved_path, frame_dir, count=3)
    else:
        frames = [saved_path]

    # Step 3: 通义VL 描述每帧
    vl_descriptions = []
    for frame_path in frames:
        try:
            desc = await qwen_vl_describe(frame_path, DASHSCOPE_API_KEY)
            vl_descriptions.append(desc)
        except Exception as e:
            vl_descriptions.append(f"[描述失败: {str(e)[:50]}]")
    combined_desc = " | ".join(vl_descriptions)

    # Step 4: OCR 提取文字
    try:
        ocr_text = extract_text(frames[0])
    except Exception:
        ocr_text = ""

    # Step 5: 合并文本
    full_text = f"{combined_desc} {ocr_text} {' '.join(labels)}"

    # Step 6: 向量化
    embedding = await get_embedding(full_text, DASHSCOPE_API_KEY)

    # Step 7: 存入 Qdrant
    url = f"file://{saved_path}"  # 或 CDN/OSS URL
    client = QdrantClient(host=QDRANT_HOST, port=QDRANT_PORT)
    client.upsert(
        collection_name="memes",
        points=[PointStruct(
            id=file_id,
            vector=embedding,
            payload={
                "url": url,
                "labels": labels,
                "description": combined_desc,
                "ocr_text": ocr_text,
                "file_type": "gif" if is_gif else "image",
                "created_at": time.strftime("%Y-%m-%dT%H:%M:%S"),
            }
        )]
    )

    # 清理抽取的帧文件
    if is_gif:
        for fp in frames:
            if fp != saved_path and os.path.exists(fp):
                os.remove(fp)

    return {
        "status": "ok",
        "id": file_id,
        "description": combined_desc,
        "labels": labels,
    }
```

#### 边界情况

- **VL API 调用失败**：捕获异常，描述字段标注失败原因，不影响入库
- **OCR 失败**：捕获异常，ocr_text 置空，不阻断入库
- **GIF 帧数为 1**：extract_gif_frames 返回唯一帧
- **文件过大**：建议在 Android 端限制上传 10MB 以下
- **Embedding API 超时**：设置 30s 超时，失败时返回 500

---

### 任务 2.5：后端联调测试

```bash
# 测试检索服务
curl -X POST http://your-server:8002/search \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer your_search_token" \
  -d '{"text": "笑死我了", "top_k": 3, "threshold": 0.5}'

# 测试入库服务
curl -X POST http://your-server:8001/ingest \
  -H "Authorization: Bearer your_ingest_token" \
  -F "file=@/path/to/test.gif" \
  -F "labels=搞笑" \
  -F "labels=经典表情"

# 验证 Qdrant
curl http://your-server:6333/collections/memes/points/scroll \
  -H "Content-Type: application/json" \
  -d '{"limit": 10}'
```

---

### 任务 2.6：管理 App — 图片选择 + 标签 + 上传

#### 文件清单

| 文件 | 操作 |
|------|------|
| `app/src/main/.../manager/ManagerActivity.kt` | 新建 |
| `app/src/main/.../manager/UploadActivity.kt` | 新建 |
| `app/src/main/.../manager/LabelActivity.kt` | 新建 |
| `app/src/main/.../manager/ManagerViewModel.kt` | 新建 |
| `app/src/main/AndroidManifest.xml` | 修改（注册 Activity） |

#### UploadActivity.kt 设计

```
流程：
1. 点击"选择图片"按钮 → 打开系统相册（多选）
2. 每张图缩略图展示 + 标签输入框
3. 支持预置标签点击添加：[笑死][破防][无语][尴尬][赞]...
4. 点击"开始入库" → 逐张上传到云端 → 显示进度条
5. 完成 → 展示入库成功数量
```

#### ManagerActivity.kt 设计

```
功能：
1. 网格展示已入库表情包
2. 长按删除（确认弹窗）
3. 点击查看原图
4. 右上角"+"进入 UploadActivity
```

#### 关键实现

```kotlin
// UploadActivity 中图片选择
private val pickMediaLauncher = registerForActivityResult(
    ActivityResultContracts.PickVisualMedia()
) { uri ->
    // 处理选中的图片
}

// 上传逻辑（在 ViewModel 中）
fun uploadImages(images: List<ImageWithLabels>) {
    viewModelScope.launch {
        images.forEachIndexed { index, image ->
            _uploadProgress.value = index.toFloat() / images.size
            try {
                val result = apiService.ingestImage(
                    file = image.file.toMultipartBody(),
                    labels = image.labels,
                    token = userPrefs.ingestToken,
                )
                _completedCount.value += 1
            } catch (e: Exception) {
                _errors.value = _errors.value + listOf(image to e.message)
            }
        }
    }
}
```

#### AndroidManifest 新增

```xml
<activity
    android:name=".manager.ManagerActivity"
    android:exported="true"
    android:label="MemeIME 表情库">
    <intent-filter>
        <action android:name="android.intent.action.MAIN" />
        <category android:name="android.intent.category.LAUNCHER" />
    </intent-filter>
</activity>

<activity android:name=".manager.UploadActivity"
    android:label="上传表情包" />

<activity android:name=".manager.LabelActivity"
    android:label="标注" />
```

#### 已知坑

- **IME 中启动 Activity 需要 FLAG_ACTIVITY_NEW_TASK**：
  ```kotlin
  val intent = Intent(this@Service, ManagerActivity::class.java).apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
  }
  startActivity(intent)
  ```
- **大文件上传 OOM**：用 Stream 上传，不要一次性读入内存
- **相册多选**：`PickVisualMedia` 只能单选，多选需用 `GetMultipleContents` 或第三方库

---

### 任务 2.7：IME — MemeSearchService 网络调用层

#### 文件清单

| 文件 | 操作 |
|------|------|
| `app/src/main/.../meme/MemeSearchService.kt` | 新建 |
| `app/src/main/.../meme/model/MemeResult.kt` | 新建 |
| `app/src/main/.../meme/MemeRepository.kt` | 新建 |
| `app/src/main/.../data/prefs/UserPrefs.kt` | 新建 |

#### MemeResult.kt

```kotlin
data class MemeResult(
    val id: String,
    val url: String,
    val score: Float,
    val thumbnailUrl: String = "",
    val labels: List<String> = emptyList(),
)
```

#### MemeSearchService.kt

```kotlin
class MemeSearchService(
    private val baseUrl: String,
    private val token: String,
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val gson = Gson()

    suspend fun searchMemes(
        text: String,
        topK: Int = 8,
        threshold: Float = 0.65f,
    ): List<MemeResult> = withContext(Dispatchers.IO) {
        val requestBody = RequestBody.create(
            MediaType.parse("application/json")!!,
            gson.toJson(mapOf(
                "text" to text,
                "top_k" to topK,
                "threshold" to threshold,
            ))
        )

        val request = Request.Builder()
            .url("$baseUrl/search")
            .header("Authorization", "Bearer $token")
            .post(requestBody)
            .build()

        val response = client.newCall(request).execute()

        if (!response.isSuccessful) {
            throw IOException("Search failed: ${response.code}")
        }

        val json = response.body?.string() ?: throw IOException("Empty body")
        val result = gson.fromJson(json, SearchResponse::class.java)

        result.results.map { it.toMemeResult() }
    }
}

// Retrofit 风格也可，但直接 OkHttp + Gson 更轻量
data class SearchResponse(
    val results: List<SearchResultItem>,
    val query_time_ms: Float,
)

data class SearchResultItem(
    val id: String,
    val url: String,
    val score: Float,
    val thumbnail_url: String = "",
    val labels: List<String> = emptyList(),
) {
    fun toMemeResult() = MemeResult(
        id = id,
        url = url,
        score = score,
        thumbnailUrl = thumbnail_url,
        labels = labels,
    )
}
```

#### UserPrefs.kt（DataStore）

```kotlin
class UserPrefs(private val context: Context) {
    private val dataStore = context.dataStore

    companion object {
        private val Context.dataStore by preferencesDataStore("memeime_settings")
        val SEARCH_URL_KEY = stringPreferencesKey("search_url")
        val SEARCH_TOKEN_KEY = stringPreferencesKey("search_token")
        val INGEST_TOKEN_KEY = stringPreferencesKey("ingest_token")
    }

    val searchUrl: Flow<String> = dataStore.data.map { prefs ->
        prefs[SEARCH_URL_KEY] ?: BuildConfig.SEARCH_API_URL
    }

    val searchToken: Flow<String> = dataStore.data.map { prefs ->
        prefs[SEARCH_TOKEN_KEY] ?: BuildConfig.SEARCH_API_TOKEN
    }
}
```

#### MemeRepository.kt

```kotlin
class MemeRepository(
    private val searchService: MemeSearchService,
) {
    suspend fun search(text: String): List<MemeResult> {
        if (text.isBlank() || text.length < 2) return emptyList()
        return searchService.searchMemes(text)
    }
}
```

---

### 任务 2.8：IME — 停顿检测机制

#### 修改文件

| 文件 | 操作 |
|------|------|
| `app/src/main/.../ui/keyboard/KeyboardViewModel.kt` | 修改（添加 debounce + meme search） |

#### 新增代码

```kotlin
class KeyboardViewModel(
    private val pinyinEngine: PinyinEngine,
    private val memeRepository: MemeRepository,  // 新增
) : ViewModel() {

    // ... 原有代码 ...

    // 停顿检测
    private var debounceJob: Job? = null
    private val DEBOUNCE_MS = 1000L

    // 表情搜索结果
    private val _memeResults = MutableStateFlow<List<MemeResult>>(emptyList())
    val memeResults: StateFlow<List<MemeResult>> = _memeResults.asStateFlow()

    private val _isMemeLoading = MutableStateFlow(false)
    val isMemeLoading: StateFlow<Boolean> = _isMemeLoading.asStateFlow()

    private val _showMemeBar = MutableStateFlow(false)
    val showMemeBar: StateFlow<Boolean> = _showMemeBar.asStateFlow()

    fun onTextChanged(text: String) {
        // 每次文字变化时：
        // 1. 取消之前的 debounce
        debounceJob?.cancel()

        // 2. 隐藏表情栏（新输入开始）
        _showMemeBar.value = false

        // 3. 启动新的 debounce
        debounceJob = viewModelScope.launch {
            delay(DEBOUNCE_MS)
            triggerMemeSearch(text)
        }
    }

    private suspend fun triggerMemeSearch(text: String) {
        if (text.isBlank() || text.length < 2) return

        _isMemeLoading.value = true
        _showMemeBar.value = true

        try {
            val results = memeRepository.search(text)
            if (results.isEmpty()) {
                _showMemeBar.value = false
            } else {
                _memeResults.value = results
            }
        } catch (e: Exception) {
            // 网络异常静默处理，不打扰用户
            _showMemeBar.value = false
        } finally {
            _isMemeLoading.value = false
        }
    }

    fun onCandidateSelected(word: String, inputConnection: InputConnection?) {
        inputConnection?.finishComposingText()
        inputConnection?.commitText(word, 1)
        clearComposing()
        // 上屏后也触发一次停顿检测
        debounceJob?.cancel()
        debounceJob = viewModelScope.launch {
            delay(DEBOUNCE_MS)
            // 获取上屏后的上下文
            val beforeText = inputConnection?.getTextBeforeCursor(50, 0)?.toString() ?: ""
            triggerMemeSearch(beforeText)
        }
    }
}
```

#### 关键时序

```
用户操作       │ composing text  │ 表情栏状态
──────────────────────────────────────────────
输入 "我"      │ "wo"            │ 隐藏
输入 "觉"      │ "woj"           │ 隐藏
停顿...               │ "woj"           │
输入 "得"      │ "wojd"          │ 隐藏（debouce 被取消）
停顿 1s               │ "wojd"          │ shimmer loading
结果返回               │ "wojd"          │ 显示匹配表情
点击候选"我觉得"       │ → 上屏 → 清空   │ 隐藏 → 1s 后重新搜"
```

---

### 任务 2.9：IME — MemeBar UI + MemeCard

#### 文件清单

| 文件 | 操作 |
|------|------|
| `app/src/main/.../ui/candidate/MemeBar.kt` | 新建 |

#### MemeBar.kt 实现（严格遵循 Skill 规范）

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
            imageVector = Icons.Outlined.AutoAwesome,
            contentDescription = "AI推荐",
            tint = MemeImeColors.accentSecondary,
            modifier = Modifier
                .padding(start = 10.dp, end = 4.dp)
                .size(18.dp)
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
                    MemeCard(
                        meme = memes[index],
                        index = index,
                        onClick = { onMemeClick(memes[index]) },
                        onLongPress = { onMemeLongPress(memes[index]) }
                    )
                }
                // "更多"按钮
                if (memes.isNotEmpty()) {
                    item("more") {
                        MoreMemeButton()
                    }
                }
            }
        }
    }
}

@Composable
fun MemeCard(
    meme: MemeResult,
    index: Int,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
) {
    // Stagger 进场动画
    val visible = remember { MutableTransitionState(false) }
    LaunchedEffect(Unit) {
        delay(index * 30L)
        visible.targetState = true
    }

    AnimatedVisibility(
        visibleState = visible,
        enter = scaleIn(initialScale = 0.85f, animationSpec = tween(180)) +
                fadeIn(tween(150))
    ) {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current)
                .data(meme.url)
                .decoderFactory(GifDecoder.Factory())  // ⚠️ Coil GIF 支持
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

@Composable
fun ShimmerMemeCard() {
    val shimmerColors = listOf(
        Color(0x20FFFFFF), Color(0x45FFFFFF), Color(0x20FFFFFF)
    )
    val transition = rememberInfiniteTransition(label = "shimmer")
    val translateX by transition.animateFloat(
        initialValue = -200f,
        targetValue = 200f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000),
            repeatMode = RepeatMode.Restart
        ),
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

---

### 任务 2.10：IME — 表情提交 + 本地缓存

#### 修改文件

| 文件 | 操作 |
|------|------|
| `app/src/main/.../ime/MemeInputMethodService.kt` | 修改（commitMeme） |
| `app/src/main/.../meme/MemeCache.kt` | 新建 |
| `app/src/main/AndroidManifest.xml` | 修改（FileProvider） |

#### commitMeme 实现

```kotlin
// 在 MemeInputMethodService 中
private fun commitMeme(meme: MemeResult) {
    val ic = currentInputConnection ?: return

    // 优先使用 commitContent（支持富媒体）
    val clipDesc = ClipDescription("MemeIME Meme", arrayOf("image/gif", "image/*"))
    val inputContentInfo = InputContentInfoCompat(
        Uri.parse(meme.url),  // 需先下载到本地并用 FileProvider 暴露
        clipDesc,
        null
    )

    val success = InputConnectionCompat.commitContent(
        ic,
        currentInputEditorInfo,
        inputContentInfo,
        InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION,
        null
    )

    if (!success) {
        // 降级：复制到剪贴板
        copyMemeToClipboard(Uri.parse(meme.url))
        Toast.makeText(this, "已复制到剪贴板，请手动粘贴", Toast.LENGTH_SHORT).show()
    }
}
```

#### MemeCache.kt

```kotlin
class MemeCache(private val context: Context) {

    private val cacheDir = File(context.cacheDir, "memes").apply {
        mkdirs()
    }

    fun getCached(memeId: String): File? {
        val file = File(cacheDir, memeId)
        return if (file.exists()) file else null
    }

    suspend fun downloadAndCache(meme: MemeResult): File {
        val file = File(cacheDir, meme.id)
        if (file.exists()) return file

        return withContext(Dispatchers.IO) {
            val client = OkHttpClient()
            val request = Request.Builder().url(meme.url).build()
            val response = client.newCall(request).execute()
            response.body?.byteStream()?.use { input ->
                file.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            file
        }
    }

    fun evictOldest() {
        // 保留最近 200 个文件
        val files = cacheDir.listFiles()?.sortedBy { it.lastModified() } ?: return
        files.drop(200).forEach { it.delete() }
    }
}
```

#### FileProvider 配置

```xml
<!-- res/xml/file_paths.xml -->
<paths>
    <cache-path name="memes" path="memes/" />
</paths>
```

```xml
<!-- AndroidManifest.xml -->
<provider
    android:name="androidx.core.content.FileProvider"
    android:authorities="${applicationId}.fileprovider"
    android:exported="false"
    android:grantUriPermissions="true">
    <meta-data
        android:name="android.support.FILE_PROVIDER_PATHS"
        android:resource="@xml/file_paths" />
</provider>
```

#### KeyboardRoot 更新

```kotlin
// 新增参数
@Composable
fun KeyboardRoot(
    viewModel: KeyboardViewModel,
    // ... 原有参数 ...
    onMemeClick: (MemeResult) -> Unit,
    onMemeLongPress: (MemeResult) -> Unit,
) {
    val showMemeBar by viewModel.showMemeBar.collectAsState()
    val memeResults by viewModel.memeResults.collectAsState()
    val isMemeLoading by viewModel.isMemeLoading.collectAsState()

    Column {
        // MemeBar（条件显示 + 动画）
        AnimatedVisibility(
            visible = showMemeBar,
            enter = slideInVertically(
                initialOffsetY = { -it },
                animationSpec = tween(280, easing = FastOutSlowInEasing)
            ) + fadeIn(tween(200)),
            exit = slideOutVertically(
                targetOffsetY = { -it },
                animationSpec = tween(180)
            ) + fadeOut(tween(150))
        ) {
            MemeBar(
                memes = memeResults,
                isLoading = isMemeLoading,
                onMemeClick = onMemeClick,
                onMemeLongPress = onMemeLongPress,
            )
        }

        CandidateBar(/* ... */)
        KeyboardView(/* ... */)
    }
}
```

---

### 任务 2.11：真机全链路测试

#### 测试步骤

```
1. 上传 20 张测试表情到后端
2. 安装新版 APK 到手机
3. 在微信中输入测试语句：
   - "笑死我了" → 停顿 1s → 看到搞笑类表情
   - "无语了"   → 停顿 1s → 看到无语类表情
   - "你好"     → 停顿 1s → 可能展示打招呼类表情或空
4. 验证 GIF 自动播放
5. 点击表情 → 确认发送到聊天框
6. 继续打字 → 确认表情栏收起
7. 无网络时 → 确认不 crash，表情栏不出现
8. 管理 App 中查看/删除表情
```

#### 相似度阈值调试

- 初始值：0.60
- 结果太多/不准：提高到 0.70-0.75
- 结果太少：降低到 0.55
- 个人表情库小（<50 张）：可降到 0.50

---

## 5. 测试验证方法

### 5.1 后端测试

```bash
# 健康检查
curl http://server:8002/health

# 检索空集合（应返回空）
curl -X POST http://server:8002/search \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer test-token" \
  -d '{"text": "测试", "top_k": 5}'

# 入库一张测试图
curl -X POST http://server:8001/ingest \
  -H "Authorization: Bearer test-token" \
  -F "file=@test.png" \
  -F "labels=测试" \
  -F "labels=开心"

# 再次检索（应有结果）
```

### 5.2 管理 App 测试

- 选择图片后标签框正常出现
- 上传进度条正常更新
- 入库成功后表情库列表展示新表情
- 删除表情后列表更新

### 5.3 IME 测试

- 停顿 1s 后 MemeBar 从顶部滑入
- Loading 时显示 shimmer
- 结果返回后交错进场
- GIF 自动循环播放
- 点击发送成功（微信测试）
- 网络异常时不 crash

---

## 6. 本阶段结束 Checklist

### 后端

- [ ] Docker 三服务正常启动（qdrant + ingest + search）
- [ ] Collection "memes" 创建成功
- [ ] 入库接口可通过 curl 调用成功
- [ ] 检索接口返回格式正确的 JSON
- [ ] Token 鉴权生效
- [ ] VL 描述返回合理中文描述
- [ ] OCR 正确提取图中文字
- [ ] GIF 抽帧正常（首/中/末帧）

### 管理 App

- [ ] 能从启动器打开管理 App
- [ ] 图片多选功能正常
- [ ] 标签输入 + 预置标签正常
- [ ] 上传进度条正确显示
- [ ] 入库后表情库列表刷新
- [ ] 长按删除表情正常

### IME

- [ ] 停顿 1s 触发表情搜索
- [ ] 继续打字取消 debounce
- [ ] MemeBar 滑入/滑出动画流畅
- [ ] Shimmer Loading 效果正常
- [ ] 表情卡片 stagger 交错进场
- [ ] GIF 在 MemeCard 中自动播放
- [ ] 点击表情 commitContent 成功（微信测试通过）
- [ ] 不支持 commitContent 时降级到剪贴板
- [ ] 网络异常时安静失败，不影响打字
- [ ] 本地图片缓存生效，重复展示不重新下载

### 代码质量

- [ ] 网络请求全在协程/子线程
- [ ] 没有在主线程做文件 IO
- [ ] CoroutineScope 正确管理生命周期
- [ ] API Token 未硬编码在源码中

---

> 进入 Phase 3 的条件：以上所有 Checklist 项全部通过。
