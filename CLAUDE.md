# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Status

**Phase 1 complete** — basic IME with QWERTY keyboard, pinyin input, candidate bar working on real device (Redmi K80U). Phase 2-4 not yet started (backend, meme matching, slang query, polish).

## What This Project Is

MemeIME — a personal Android smart emoji input method (IME) with two core features:
- **Smart emoji recommendation**: After the user pauses typing (1s debounce), the keyboard shows semantically matching GIFs/stickers from a personal library via vector similarity search
- **AI slang lookup**: Long-press a candidate word to query its meaning/origin/usage via Kimi API with web search

## Key Documents

| Document | Purpose |
|----------|---------|
| `MEME_IME_PLAN.md` | Master technical spec — architecture, UI design, module design, dependencies, all API configs, known IME pitfalls |
| `docs/PHASE_1_IME_CORE.md` | Phase 1: Basic IME with QWERTY keyboard, pinyin input, candidate bar |
| `docs/PHASE_2_MEME_MATCH.md` | Phase 2: Backend (Qdrant + FastAPI), management app, MemeBar UI |
| `docs/PHASE_3_SLANG_QUERY.md` | Phase 3: Kimi API integration, Room caching, SlangCard UI |
| `docs/PHASE_4_POLISH.md` | Phase 4: Theme switching, performance, screen adaptation, clipboard |

**Always consult the relevant phase document before implementing any task.** The phase documents contain detailed task breakdowns, complete code snippets, boundary cases, and verification checklists. The master plan (`MEME_IME_PLAN.md`) defines the design system (colors, dimensions, animations) that all UI work must follow.

## UI Development Rules (MANDATORY)

The skill file `.claude/skills/android-ime-ui-final.skill` is loaded and defines all UI standards. These rules are **non-negotiable** for every Compose component:

- **Colors**: Always use `MemeImeColors.xxx` — never hardcode hex values like `Color(0xFF...)` directly in component code
- **Dimensions**: Always use `MemeImeDimens.xxx` — never hardcode `dp` or `sp` values in component code
- **Animations**: Every interactive component must implement the animations defined in the skill:
  - Keys: scale press animation (0.92) + haptic feedback
  - Appearing panels (MemeBar, SlangCard): slide-in with spring/easing
  - List items: staggered fade+scale entrance (30ms delay per item)
  - Loading states: shimmer placeholder, never a bare spinner
- **GIF playback**: Always use `GifDecoder.Factory()` with Coil — never load GIFs as static images
- **Every Compose component must have a `@Preview`**

Before writing any UI code, re-read the relevant section of the skill file to confirm color names, dimension names, and animation specs. Do not rely on memory.

## Tech Stack

**Android (app module):**
- Kotlin + Jetpack Compose (BOM 2024.05.00)
- `InputMethodService` base class (not trime/fcitx5 — custom from scratch)
- Room (slang cache), DataStore (preferences), OkHttp/Retrofit (networking), Coil (image/GIF loading)
- Target: Android 8.0+ (API 26)

**Backend (Python, `backend/`):**
- FastAPI + uvicorn (two services: ingest + search)
- Qdrant (vector DB, Docker), DashScope (Qwen-VL + text-embedding-v3), PaddleOCR, FFmpeg (GIF frame extraction)
- Docker Compose for orchestration

**External APIs:**
- 阿里云 DashScope (`qwen-vl-max`, `text-embedding-v3`) — image description + text embedding
- 月之暗面 Kimi (`moonshot-v1-8k` with `web_search` tool) — slang explanation

## Planned Directory Structure

```
MemeIME/
├── app/src/main/java/com/memeime/
│   ├── ime/          # IME service entry, state, pinyin engine
│   ├── ui/
│   │   ├── keyboard/ # KeyboardView, KeyboardViewModel, KeyboardTheme, keys/
│   │   ├── candidate/ # CandidateBar, MemeBar
│   │   └── slang/    # SlangCard
│   ├── meme/         # MemeRepository, MemeSearchService, MemeCache, model/
│   ├── slang/        # SlangRepository, KimiApiService, model/
│   ├── data/
│   │   ├── db/       # Room database, DAO, entities
│   │   └── prefs/    # DataStore preferences
│   └── manager/      # Companion management app Activities
├── backend/
│   ├── ingest/       # Ingestion service (OCR, VL description, embedding)
│   └── search/       # Search service (vector search via Qdrant)
├── gradle/
├── build.gradle.kts
└── settings.gradle.kts
```

## Implementation Order

Phases are sequential with dependencies:
1. **Phase 1** — Scaffold Android project, implement basic IME that can type
2. **Phase 2** — Backend services + emoji matching pipeline + MemeBar UI
3. **Phase 3** — Slang lookup via Kimi API + SlangCard UI
4. **Phase 4** — Polish (themes, performance, adaptation)

**When starting a new phase**: only load the master plan + the current phase document into context. Do not load all four phase documents at once — it wastes context and causes confusion.

## API Keys & Secrets

- **Never hardcode API keys in source files**
- Keys go in `local.properties` (Android) or `.env` (backend) — both are gitignored
- If a task requires an API key to proceed, stop and prompt the user to supply it via the appropriate config file

## Critical IME Gotchas

From `MEME_IME_PLAN.md` Section 10:

- **IME is a Service, not an Activity** — no `startActivity()` directly (use `FLAG_ACTIVITY_NEW_TASK`), no direct Dialogs (use WindowManager or Compose Popup)
- **Compose in IME** — `onCreateInputView` returns a `ComposeView` with `ViewCompositionStrategy.DisposeOnDetachedFromWindow`; be careful with ViewModel ownership (IME has no `ViewModelStoreOwner` by default)
- **Image commit** — must use `FileProvider` to expose image URIs; `commitContent` is supported by WeChat/QQ but not all apps (fall back to clipboard paste)
- **Lifecycle scopes** — IME has no `lifecycleScope`; create your own `CoroutineScope` and cancel it in `onDestroy()`
- **Network calls** — always in coroutines; debounce typing with `debounceJob?.cancel()` on each text change to avoid stale requests
- **Compose previews** — expected for keyboard components (`@Preview`)

## After Each Task

After completing any implementation task, confirm:
- [ ] No hardcoded colors or dimensions in UI code
- [ ] No API keys in source files
- [ ] New Compose components have `@Preview`
- [ ] Any IME-related change flagged as "requires real device verification"
