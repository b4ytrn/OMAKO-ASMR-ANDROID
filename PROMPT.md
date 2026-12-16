# Master Prompt: OMAKO ASMR Android Remake (Kotlin + Jetpack Compose)

> **Purpose:** Complete engineering specification & implementation prompt for rebuilding **OMAKO ASMR** from scratch as a native Android application in **Kotlin + Jetpack Compose**, with automated **GitHub Actions** CI/CD publishing APKs to a rolling `nightly` GitHub Release tag.

---

## 1. Role & Objective

You are a Senior Android Engineer and Audio/Media Systems Architect. Build a production-grade native Android application **OMAKO ASMR** from scratch in a clean Gradle multi-package (or multi-module) Kotlin project.

The application must replicate and mobile-optimize all features of **OMAKO ASMR Desktop**, specifically solving Android's lifecycle, scoped storage, and background audio requirements:
- Zero Python/Qt runtime overhead; instant startup and smooth 60/120fps scrolling.
- Rock-solid background audio playback when the screen is off via AndroidX **Media3 (`MediaSessionService`)** with lockscreen/notification/headset/Bluetooth media controls.
- Full real-time **ASMR Audio FX** parity using **`libmpv` (`mpv-android` JNI / FFmpeg `lavfi`)** wrapped inside the foreground media service (or modularized behind a clean `AudioEngine` interface).
- User-accessible offline downloads compatible with the Desktop folder structure (`[RJxxxxxx] Title/`, `cover.jpg`, `metadata.json`, `.lrc`/`.id.lrc`/`.en.lrc`).
- Automated GitHub Actions workflow that builds, tests, and publishes APKs directly to the `nightly` release tag on every push/schedule.

---

## 2. Tech Stack & Dependencies

Use **Gradle Kotlin DSL (`build.gradle.kts`)** and a **Version Catalog (`gradle/libs.versions.toml`)**:

- **Language & SDK:**
  - Kotlin `2.x`, Coroutines + `StateFlow` / `SharedFlow`
  - `compileSdk = 35`, `targetSdk = 35`, `minSdk = 26` (Android 8.0+)
  - Java 17 toolchain (`jvmTarget = "17"`)
- **UI & Design System:**
  - **Jetpack Compose** (Compose BOM + Material 3)
  - **Navigation Compose** (type-safe routes)
  - **Coil 3** (async image loading, disk/memory caching, Blur transformation for Blur Covers, custom `Referer`/`Authorization` headers)
  - Custom gesture **Zoomable Image Viewer** (`detectTransformGestures` for pinch-to-zoom `0.5x..5.0x`, double-tap `1x/2x`, drag pan)
- **Dependency Injection:** **Hilt** (`hilt-android`, `hilt-navigation-compose`, `hilt-work`)
- **Networking & Serialization:**
  - **OkHttp 4** + **Retrofit 2** (or Ktor Client) + **Kotlinx Serialization**
  - Persistent cookie/bearer auth interceptor + light retry with exponential backoff
- **Persistence & Caching:**
  - **Room** (Playback History with exact resume ms, Download Tasks & batch state, Custom Audio FX Presets, Cached Work Metadata)
  - **Jetpack DataStore (Preferences)** for all AppConfig settings
- **Background Tasks:**
  - **WorkManager** (`CoroutineWorker`) for parallel queued downloads, `.part` HTTP `Range` resume, cover/metadata saving, and parallel subtitle translation
- **Audio Playback & ASMR FX:**
  - **AndroidX Media3 (`media3-session`, `media3-common`)** `MediaSessionService` + `NotificationManager`
  - **Recommended Engine:** **`libmpv` for Android** (`mpv-android` prebuilt native `.so` libraries for `arm64-v8a`, `armeabi-v7a`, `x86_64`, plus `MPVLib` JNI wrapper) implementing a custom Media3 `Player` / `SimpleBasePlayer` bridge so Media3 handles Android audio focus, becoming-noisy (headphone unplug pause), lockscreen metadata, and media button routing while `libmpv` handles streaming, caching/seeking, and the full FFmpeg `lavfi` ASMR DSP chain.
  - *(Note: If building a thin initial MVP before wiring `libmpv` `.so`, isolate playback behind an `AudioEngine` interface so `ExoPlayer` can bootstrap UI/CI first and `MpvAudioEngine` drops in cleanly without rewriting ViewModels.)*

---

## 3. Clean Project Architecture

```text
app/
├── build.gradle.kts
└── src/
    ├── main/
    │   ├── AndroidManifest.xml
    │   ├── jniLibs/                          # arm64-v8a / armeabi-v7a / x86_64 libmpv.so (+ dependencies)
    │   └── java/com/omako/asmr/
    │       ├── OmakoApp.kt                   # @HiltAndroidApp, Coil ImageLoader, WorkManager config
    │       ├── MainActivity.kt               # Single-activity Compose host + PIN lock gate + SAF launcher
    │       ├── core/
    │       │   ├── config/                   # AppConfig DataStore + ConfigRepository
    │       │   ├── security/                 # PIN SHA-256 salted hash + AppLockManager
    │       │   ├── storage/                  # StoragePathResolver (SAF DocumentFile + Public Music/Download), filenames sanitizer
    │       │   └── theme/                    # 11 dark ThemePalettes + Compose CompositionLocal
    │       ├── data/
    │       │   ├── remote/                   # KikoeruApi, AuthInterceptor, Dto models, GoogleTranslatorClient
    │       │   ├── local/                    # Room DB, Entities, DAOs (History, Downloads, FxPresets)
    │       │   └── repository/               # CatalogRepository, WorkDetailRepository, PlaylistRepository, OfflineScannerRepository
    │       ├── domain/
    │       │   ├── model/                    # WorkItem, WorkTrackNode, PlaylistItem, LrcDocument, AudioFxState, DownloadTask
    │       │   └── parser/                   # LrcVttSrtParser (binary search lookup + offset), LocalAudioDurationReader
    │       ├── player/
    │       │   ├── AudioEngine.kt            # Engine abstraction + AudioFxChainBuilder (exact lavfi filters)
    │       │   ├── MpvAudioEngine.kt         # libmpv JNI engine + seek/buffering/cache tracking
    │       │   ├── PlaybackService.kt        # Media3 MediaSessionService + SleepTimer + History auto-save
    │       │   └── PlaybackController.kt     # ViewModel-facing facade bound to MediaController
    │       ├── download/
    │       │   ├── DownloadWorker.kt         # WorkManager worker (.part resume, audio+image only, paired subtitle + 2x parallel translate)
    │       │   └── DownloadQueueCoordinator.kt # Batch total progress tracker (_batchCompletedBytes)
    │       └── ui/
    │           ├── navigation/               # Bottom bar + Modal/Sheet routes
    │           ├── components/               # WorkCard, TrackTreeRow, MiniPlayerBar, AudioFxSheet, DownloadSelectSheet, ToastHost, PinOverlay
    │           └── screens/
    │               ├── catalog/              # CatalogScreen (Grid/List, multi-tag filter, sort, SAVED/SUB badges, title tooltip)
    │               ├── detail/               # WorkDetailScreen (Cover lightbox, Track/File tree, Zoomable bonus image viewer, Text viewer)
    │               ├── downloads/            # OfflineLibraryTab + DownloadQueueTab
    │               ├── playlists/            # Playlists list + Selected playlist works
    │               ├── history/              # Playback History with resume progress bar
    │               ├── player/               # Expanded Full Now Playing + Synced Lyrics view
    │               └── settings/             # Account, Server URL, Storage Folder (SAF), Audio FX presets, Theme picker, PIN, Cache
    └── test/                                 # JUnit5/JUnit4 unit tests (LRC parser, Lavfi builder, Batch progress, API DTOs, Sanitizer)
```

---

## 4. Exact API Specification (Kikoeru / ASMR.one)

### 4.1 Host & Request Headers
- Default host: `https://api.asmr-200.com`
- Host normalization: strip trailing `/`; prepend `https://` if scheme missing; rewrite `api.asmr.one` (http/https) -> `https://api.asmr-200.com`.
- Custom self-hosted Kikoeru URLs supported.
- `isOfficial`: host contains `asmr.one` or `asmr-200.com` or `asmr-100.com` or `asmr-300.com`.
- Headers on every request:
  - Standard desktop-like `User-Agent`
  - If `token` present: `Authorization: Bearer <token>`
  - If `serverCookie` present (for self-hosted sessions): `Cookie: <serverCookie>`
  - If `isOfficial`: `Referer: https://www.asmr.one/` and `Origin: https://www.asmr.one`

### 4.2 Endpoints
1. **Authentication:**
   - Primary (official Kikoeru): `GET /api/auth/me` with Basic Auth or `Authorization: Bearer <token>` (also check JSON body recursively for `token`, `jwt`, `access_token`, or `Set-Cookie`).
   - Fallback (self-hosted): `POST /api/auth/login` with JSON `{"name": username, "password": password}`.
   - Token verification: `GET /api/auth/me`.
2. **Catalog & Filtering:**
   - Default browse: `GET /api/works`
   - Keyword / Multi-tag search: `GET /api/search/{urlEncodedQuery}` (fallback `GET /api/search` with query if empty)
     - Supports multi-tag syntax like `$tag:TagName$` / `$va:Name$` / `$circle:Name$` or free text.
   - By Tag ID: `GET /api/tags/{tagId}/works`
   - By VA Name: `GET /api/vas/{urlEncodedVaName}/works`
   - Query params:
     - Official host: `order` (`create_date`, `dl_count`, `rating`, `review_count`, `price`), `sort` (`desc` / `asc`), `page`, `pageSize=40`, `subtitle` (`0` = all, `1` = subtitled only), `seed=21`, `includeTranslationWorks=true`.
     - Self-hosted host: map `order in ("create_date", "nsfw")` -> `"release"`, `pageSize=24`, pass `lyric=local` when `subtitle == 1` (omit `subtitle`).
   - Response shape: `{ "works": [...], "pagination": { "currentPage": 1, "pageSize": 40, "totalCount": ... } }`.
3. **Work Metadata, Cover & Tracks:**
   - `GET /api/work/{workId}`
   - `GET /api/tracks/{workId}` -> recursive tree of nodes (`type`: `"folder"`, `"audio"`, `"text"`, `"image"`, `"other"`, `hash`, `title`, `size`, `duration`, `mediaStreamUrl`, `mediaDownloadUrl`, `children`).
   - Media URL fallback:
     - `streamUrl`: `item.mediaStreamUrl` or `/api/media/stream/{hash}`
     - `downloadUrl`: `item.mediaDownloadUrl` or `/api/media/download/{hash}` (resolve relative paths against active `host`)
   - Covers:
     - Main: `{host}/api/cover/{workId}?type=main`
     - Thumbnail: `{host}/api/cover/{workId}?type=sam`
4. **Smart Subtitle Pairing (`_pairSubtitles`):**
   - Collect all audio nodes (`type == "audio"`) and subtitle nodes (extension `.lrc`, `.vtt`, `.srt`).
   - Normalize stems by stripping audio/subtitle extensions, lowercase, removing common noise suffixes/whitespace.
   - Priority match for each audio track:
     1. Exact normalized stem match in the **same folder** (`relPath`).
     2. Exact normalized stem match anywhere in the work.
     3. Fuzzy prefix/contains match if unambiguous.
5. **Playlists:**
   - `GET /api/playlist/get-playlists?page={p}&pageSize=50`
   - System playlist display name formatting:
     - `__sys_playlist_liked__` -> `♥ Liked Works` (`isSystem = true`)
     - `__sys_playlist_marked__` -> `★ Marked Works` (`isSystem = true`)
     - `__sys_playlist_<name>__` -> `★ <Title Case>`
   - `GET /api/playlist/get-playlist-works?id={playlistId}&page={p}&pageSize=40`
   - `POST /api/playlist/create-playlist` (`{ name, privacy, locale: "zh-CN", description, works: [] }`) — `privacy`: `0 = Private`, `1 = Unlisted`, `2 = Public`
   - `POST /api/playlist/delete-playlist` (`{ id }`)
   - `POST /api/playlist/add-works-to-playlist` (`{ id, works: ["RJ012345", ...] }`) — **Important:** send formatted `"RJ..."` code strings (`RJ{id}`), supporting both 6-digit and 8-digit RJ codes, not raw integers!
   - `POST /api/playlist/remove-works-from-playlist` (`{ id, works: ["RJ012345", ...] }`)

---

## 5. Audio Player & Real-Time ASMR Audio FX Specification

### 5.1 Core Playback & Media3 Service
- `PlaybackService : MediaSessionService`:
  - Foreground notification with Play/Pause, Previous, Next, SeekBar, Track Title, Work Title, and Cover Artwork.
  - Handles `AudioManager.ACTION_AUDIO_BECOMING_NOISY` (pause on headphone unplug) & `AudioAttributes(USAGE_MEDIA, CONTENT_TYPE_SPEECH/MUSIC)`.
  - Seek `-10s` / `+10s` (or configurable) + Previous / Next Track.
  - Loop modes: `off`, `all`, `one` + `shuffle`.
  - **Sleep Timer:** countdown in minutes (`15`, `30`, `45`, `60`, `90`, or custom) with action `"pause"` (pause playback) or `"stop"` (pause & stop service/notification) when timer expires.
  - **Mobile Lyrics Replacement for Desktop Floating Overlay:** Use Media3 notification metadata + in-app Full Player synced lyrics by default, plus an optional `SYSTEM_ALERT_WINDOW` mini floating lyric overlay toggle.
  - **Auto-Resume Playback History:** debounce save every ~5 seconds and immediately on track switch / pause / service stop, recording `{ workId, rjCode, title, circleName, vas, coverUrls, hasSubtitle, rating, lastTrackTitle, lastTrackRelPath, positionMs, durationMs, playedAt }`.
  - **Offline-first resolution:** Before streaming over HTTP, check if local audio exists in the user's Downloads storage; if present, play local file URI and pair local `.lrc` / `.<lang>.lrc`.

### 5.2 ASMR Audio FX Chain (`libmpv` FFmpeg `lavfi` Parity)
Build the filter chain in this **exact signal order** (each stage omitted when at neutral/default value):
1. **Layered ASMR (`fx_layered_enabled`):**
   - `delay_ms` (`5..350`, default `45`), `dry` (`0.50..1.00`, default `1.0`), `gain` (`0.10..1.00`, default `0.55`)
   - `lavfi=[asplit[a][b];[a]volume={dry}[a2];[b]adelay={delay_ms}|{delay_ms},volume={gain}[b2];[a2][b2]amix=inputs=2:normalize=0]`
2. **3-Band ASMR EQ:**
   - Bass (`140 Hz`, `-6.0..+8.0 dB`, step `0.5`): `lowshelf=f=140:g={bass}:t=q:w=0.7`
   - Whisper/Mid (`2400 Hz`, `-6.0..+8.0 dB`): `equalizer=f=2400:t=q:w=1.2:g={mid}`
   - Treble/De-Ess (`7500 Hz`, `-8.0..+6.0 dB`): `treble=f=7500:g={treble}:t=q:w=0.7`
3. **Whisper Compressor (`fx_comp_amount`, `0.00..1.00`):**
   - Active when `>= 0.05`: `ratio = 1.5 + comp * 2.5`, `makeup = 1.0 + comp * 3.0`
   - `acompressor=threshold=-24dB:ratio={ratio}:attack=15:release=180:makeup={makeup}`
4. **Volume Boost (`fx_boost_db`, `0.0..25.0 dB`, active when `>= 0.5`):**
   - `volume={boost_db}dB` (placed **before** Night Limiter for ear safety!)
5. **Night Limiter / Anti-Kaget (`fx_limiter_enabled`):**
   - `alimiter=limit=0.85:attack=5:release=80`
6. **3D Binaural Width (`fx_spatial_width`, `0.50..2.00`, active when `|width - 1.0| >= 0.02`):**
   - `extrastereo=m={width}`
7. **Independent Pitch + Formant Shift (`fx_pitch_semitones`, `-4.0..+4.0`, active when `|st| >= 0.1`):**
   - Using active stream sample rate `sr` (fallback `44100`), `scale = 2^(st/12)`, `new_sr = round(sr * scale)`, `inv_scale = clamp(1/scale, 0.5, 2.0)`:
   - `asetrate={new_sr},aresample={sr}:resampler=soxr,atempo={inv_scale}`
8. **Echo / Reverb (`fx_echo_mode`):**
   - `off`: none
   - `room`: `aecho=0.85:0.88:35|70:0.25|0.12`
   - `hall`: `aecho=0.80:0.88:75|155|240:0.38|0.25|0.14`
   - `dreamy`: `aecho=0.80:0.92:95|190|295:0.45|0.32|0.18`
   - `custom`: `in_gain (0.50..1.00)`, `out_gain (0.50..1.00)`, `delay_ms (20..400)`, `decay (0.05..0.80)`, `tap2_ratio (0.00..1.00)`:
     - If `tap2 >= 0.05`: `aecho={in}:{out}:{d}|{d*2}:{dec}|{dec*tap2}`
     - Else: `aecho={in}:{out}:{d}:{dec}`
9. **Speed (`fx_speed`, `0.75..1.35`):** applied independently with pitch preservation (`mpv` `speed` property).
10. **Built-in ASMR FX Presets (Exact Values) + Custom Presets:**
   - **`ear_whisper`:** `eqBass=2.0`, `eqMid=2.5`, `eqTreble=-3.0`, `comp=0.45`, `limiter=true`, `spatialWidth=1.25`, `speed=1.0`, `pitch=0.0`, `layered=false`, `echo=off`
   - **`succubus`:** `layered=true (delay=28ms, gain=0.35, dry=0.95)`, `echo=custom (delay=55ms, decay=0.22, in=0.88, out=0.90, tap2=0.45)`, `eqBass=3.0`, `eqMid=1.0`, `eqTreble=-2.5`, `comp=0.35`, `limiter=true`, `spatialWidth=1.35`, `speed=0.95`, `pitch=0.0`
   - **`soft_bed`:** `eqBass=3.5`, `eqMid=0.5`, `eqTreble=-4.0`, `comp=0.55`, `limiter=true`, `spatialWidth=1.10`, `speed=0.96`, `pitch=0.0`, `layered=false`, `echo=off`
   - **`wet_wide`:** `eqBass=1.5`, `eqMid=2.0`, `eqTreble=-1.0`, `comp=0.30`, `limiter=true`, `spatialWidth=1.45`, `speed=1.0`, `pitch=0.0`, `layered=false`, `echo=off`
   - **`off` (Reset All):** `layered=false (delay=45, gain=0.55, dry=1.0)`, `echo=off (delay=85, decay=0.35, in=0.85, out=0.88, tap2=0.50)`, `eqBass=0.0`, `eqMid=0.0`, `eqTreble=0.0`, `comp=0.0`, `boost=0.0`, `limiter=false`, `spatialWidth=1.0`, `speed=1.0`, `pitch=0.0`
   - User Custom Presets: Save, load, rename, delete user FX presets stored in DataStore/Room.

---

## 6. Subtitles & Parallel Translation Specification

### 6.1 Subtitle Parser (`LrcDocument`)
- Supports `.lrc` (`[mm:ss.xx]`, `[mm:ss.xxx]`, `[offset:+/-ms]` metadata tag), `.vtt` (`HH:MM:SS.mmm --> HH:MM:SS.mmm`, strip HTML tags), and `.srt` (`HH:MM:SS,mmm --> ...`).
- Binary search `findActiveIndex(positionMs, subtitleOffsetMs)` for O(log N) synced highlighting.
- Modes: `Original + Translated (Both)` vs `Translation Only` vs `Original Only`, adjustable `lyricsFontSize` (`10..28 sp`) and `subtitleOffsetMs` (`-5000..+5000 ms`, +/-250ms step buttons).
- Tap any lyric line to seek player to that line's `timeMs`.

### 6.2 Google Translate Batch Client & Disk Cache
- Target languages: `"off"`, `"id"` (Indonesian), `"en"` (English).
- Batching: max **25 lines** or **1400 characters** per request, `250ms` delay between batches, joining lines with `\n`.
- Primary endpoint: `GET https://clients5.google.com/translate_a/t?client=dict-chrome-ex&sl={sl}&tl={tl}&q={text}`
- Fallback endpoint: `GET https://translate.googleapis.com/translate_a/single?client=gtx&sl={sl}&tl={tl}&dt=t&q={encoded}`
- Alignment safety: if translated split by `\n` line count != input line count, perform **binary recursive split** (`lines[:mid]`, `lines[mid:]`) down to single line so lines never drift out of sync!
- Pivot optimization: if target is `"id"` and cached `"en"` translation exists, translate `en -> id` (`sl="en"`).
- Disk cache in `appCacheDir/lrc_cache/<sha256>.json` for both subtitles (`LrcDocument`) and titles (`translate_texts`).
- Offline subtitle file outputs alongside audio: `<stem>.<lang>.lrc` (written atomically via `.tmp` rename).
- **Concurrency:** Run background subtitle translation for downloaded tracks using a dedicated dispatcher/semaphore of **`2` concurrent jobs** so downloads stay fast without triggering Google Translate HTTP 429.

---

## 7. Downloads, Scoped Storage & Batch Progress Specification

### 7.1 Android Storage Strategy (User-Accessible!)
- Default storage: Public directory **`Downloads/OMAKO-ASMR/`** (or `Music/OMAKO-ASMR/` via MediaStore / `Environment.getExternalStoragePublicDirectory` on < API 29, or user-picked SAF tree URI on Android 10+).
- **Configurable Separate Folders in Settings:**
  1. **Downloads Folder** (offline audio, paired subtitles, bonus images, `cover.jpg`, `metadata.json`) — selectable via Android SAF `ActivityResultContracts.OpenDocumentTree()` with persisted URI permissions (`takePersistableUriPermission`) + Reset to Default + Open in File Manager intent.
  2. **Data / Cache Folder** (cover cache, subtitle translation cache, diagnostic logs) — viewable size, separate Clear Cover Cache / Clear Subtitle Cache buttons.
- Folder & file naming (compatible with Desktop):
  - Work folder: `[{rjCode}] {sanitizedTitle}` (sanitize illegal filesystem chars `< > : " / \ | ? *`, max length 140).
  - Subfolders preserved from track `relPath`.
  - `metadata.json` saved per work (`id`, `source_id`, `title`, `circle_id`, `circle_name`, `release`, `rate_average_2dp`, `has_subtitle`, `description`, `vas`, `tags`).
  - `cover.jpg` saved at work root.

### 7.2 Download Rules & Batch Progress
- **Downloadable file scope:** Download **audio files + bonus images only** (`isAudio || isImage`), plus paired subtitles (`.lrc`/`.vtt`/`.srt`) automatically attached to audio tracks, `cover.jpg`, and `metadata.json`. Ignore `.txt`/`.pdf`/`.zip` unless user opens/previews text online.
- **Parallel Queue:** Concurrency `1..6` (default `3`). Atomic `.part` files with HTTP `Range: bytes={resumePos}-` (`206 Partial Content`) resume support. Controls: Pause, Retry, Cancel, Clear Finished, Pause All, Cancel All, Delete All.
- **Batch Total Progress Bug Prevention (CRITICAL):**
  - Maintain `batchCompletedBytes: Long` across an active download batch.
  - Whenever a track completes, add `max(bytesTotal, bytesDone)` to `batchCompletedBytes`.
  - `getTotalProgress()` returns `(activeCount, done, total)` where:
    - `activeCount` = count of `queued` + `downloading` tasks.
    - If `activeCount == 0`, return `(0, 0L, 0L)`.
    - Otherwise, sum across all pending (`queued`, `downloading`, `paused`) tasks:
      - `done = batchCompletedBytes + sum(pending.bytesDone)`
      - `total = batchCompletedBytes + sum(max(pending.bytesTotal, pending.bytesDone))`
  - Reset `batchCompletedBytes = 0L` when no `queued`/`downloading`/`paused` tasks remain (all completed, cancelled, failed, or deleted). If a new work is enqueued while a batch is still running, its size adds smoothly to the active batch!

### 7.3 Offline Library Scanner
- Scans Downloads folder/SAF tree for work directories containing audio or image files.
- Rebuilds **hierarchical `work.tree`** (`folder` nodes sorted before files alphabetically) from `relPath` so Offline Work Details preserves folder navigation!
- Keeps `work.tracks` strictly **audio-only** (so `Play All` / Queue never tries to play an image).
- Probes local audio duration (`MediaMetadataRetriever` or fast header parser for `.wav`/`.flac`/`.mp3`/`.m4a`/`.ogg`/`.opus`) so offline tracks display accurate `Dur` (`MM:SS` / `H:MM:SS`), while hiding the `Dur` column for online tracks (where API returns 0).

---

## 8. UI / UX Screens & Exact Feature Parity

### 8.1 Mobile-First Navigation
- **Bottom Navigation Bar** (4 destinations):
  1. `Catalog`
  2. `Offline` (with active download count badge + slim batch progress bar `pct% • done / total MB`)
  3. `Playlists`
  4. `History`
- **Persistent Mini Player Bar** anchored directly above Bottom Navigation when a track is loaded (Cover thumb, Track title, Work title, Play/Pause, Next, FX button, Tap to open Full Player Sheet).

### 8.2 Catalog Screen
- Top search bar + Search history dropdown + Multi-tag filter sheet (with localized English tags dictionary + search) + Sort selector (`Create Date`, `Downloads`, `Rating`, `Reviews`, `Price`, `Asc`/`Desc`) + **Subtitled Only** chip + **Translate Titles** chip + **Grid / List** toggle.
- **Grid Mode (`WorkCard`) & List Mode:**
  - Cover image (supports global **Blur Covers** privacy toggle).
  - Top-left pill: `RJxxxxxx` code.
  - Top-right pills: **`SUB`** (if `hasSubtitle`) and green **`SAVED`** badge (`#34D399` / theme `success`) synced live against the Offline Library index across **Catalog, Playlists, and History**!
  - Title truncated cleanly (`2` lines Grid, `3` lines List) + **Full Title Popup / Tooltip** on long-press (or hover with pointer/mouse on tablets/DeX, max width constrained cleanly with CJK word/char wrapping).
  - Context/overflow menu: Play All, Download All, Download Select..., Add to Playlist..., Filter by Circle, Copy RJ Code.
- Pagination bar (`Prev`, Page `X / Y`, Jump to page, `Next`).

### 8.3 Work Detail Screen
- Cover thumbnail (tappable for **Full-Resolution Cover Lightbox**, always unblurred even when Blur Covers is on).
- RJ Code copy chip, Translated Title (synced with global `Translate Titles` toggle!), clickable Circle link, VA chips (tap to filter catalog), Tag chips (tap to filter catalog), Stats (`★ rating`, `DL count`, release date, price), Description expandable.
- Primary actions: **Play All**, **Download All**, **Select Download...** (opens modal with tristate folder checkboxes for audio + image files, marks already-saved files), **Add to Playlist**, **Open Folder**.
- **Tracks & Files Tree:**
  - Search/filter bar, **Expand All / Collapse All**, **Flat / Tree** toggle, **Translate Tree** toggle.
  - Columns: Track/File name (folder icon / audio / image / text), Format badge (`MP3`, `FLAC`, `JPG`, `DIR`), `SUB` badge, `Dur` (**only visible on Offline works**), `Size`, `SAVED` status.
  - Row click/double-click & menu:
    - Audio: Play Now, Play Next, Add to Queue, Download Track (+ Sub).
    - Image: **Full-Resolution Zoomable Image Viewer** (`0.5x..5.0x` pinch/wheel zoom, drag pan, double-tap `1x/2x`, Reset button; never downscaled to card thumbnail size!).
    - Text/Subtitle: Text Preview modal (`.txt`/`.lrc`/`.vtt`).

### 8.4 Playlists & History Screens
- **Playlists:** List of user/system playlists, Create Playlist dialog (`Private`/`Unlisted`/`Public`), Delete Playlist, Playlist Works grid with `SAVED` badges, pagination, and `Translate Titles` toggle.
- **History:** Recently played works with last track name, resume timestamp progress bar (`▶ MM:SS / MM:SS`), `SAVED` badge, `Translate Titles` toggle, Play from Start / Remove from History / Clear All History.

### 8.5 Expanded Now Playing, Lyrics & Audio FX
- Full-screen sheet/route with blurred ambient cover backdrop, large cover art, scrubber with buffered progress indicator (for streaming), Play/Pause, Prev/Next, `-10s`/`+10s`, Shuffle, Loop, Sleep Timer badge, Audio FX button, Queue drawer/tab, Synced Lyrics view (tap line to seek, offset `-250/+250ms`, font size `A-/A+`, language/mode switch `Both / Translation Only / Original`).
- **Audio FX Sheet:** All sliders/switches from Section 5.2 + Preset dropdown (Save Custom, Delete Custom, Reset All).

### 8.6 Settings & App Lock Privacy
- **Server & Account:** Server URL input (with reset to `https://api.asmr-200.com`), Username/Password login, Account status badge, Logout.
- **Appearance & Behavior:**
  - **11 Built-in Dark Themes** (exact tokens below)
  - Language preference (`id` / `en`), Subtitle Translate target (`off` / `id` / `en`), Default Title & Tree translation toggles.
- **Storage & Downloads:**
  - Downloads Folder picker (SAF), Reset to Default, Open Folder
  - Data / Cache summary, Clear Cover Cache, Clear Subtitle Cache
  - Parallel Downloads (`1..6`)
- **Privacy & Security:**
  - **Blur Covers** switch
  - **4-Digit PIN App Lock** (`SHA-256("OMAKO_PIN_V1:" + pin)`), Auto-Lock when app goes to background (`ProcessLifecycleOwner` `ON_STOP`), Pause Playback on Lock toggle.

---

## 9. Exact Color Palettes (11 Dark Themes)

Implement all 11 themes verbatim so users get identical visual aesthetics:

| Key | Display Name | `bgMain` | `bgSidebar` | `bgSurface` | `bgElevated` | `bgHover` | `border` | `accent` | `accentDuo` | `accentDim` | `danger` | `success` | `warning` | `subtitle` | `textPrimary` | `textSecondary` | `textMuted` |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| `midnight` | Cyber (Cyan × Coral) | `#050609` | `#0A0B10` | `#10131C` | `#171B27` | `#202636` | `#262D40` | `#38BDF8` | `#FB7185` | `#164E6B` | `#F43F5E` | `#34D399` | `#FBBF24` | `#FB7185` | `#EEF2F7` | `#9BA6BA` | `#616C82` |
| `oled` | Obsidian (Sage × Violet) | `#050508` | `#090A0F` | `#0F1119` | `#161924` | `#1F2433` | `#252A3B` | `#9AE66E` | `#A78BFA` | `#365314` | `#FB7185` | `#4ADE80` | `#FBBF24` | `#A78BFA` | `#F2F5FA` | `#99A2B5` | `#5E667A` |
| `sakura` | Sakura (Rose × Sky) | `#060508` | `#0B090F` | `#120F19` | `#1A1524` | `#241D32` | `#2D243D` | `#F472B6` | `#60A5FA` | `#701A4B` | `#FB7185` | `#4ADE80` | `#FBBF24` | `#60A5FA` | `#F5F1F7` | `#B5A5BD` | `#72647A` |
| `lavender` | Twilight (Violet × Honey) | `#050509` | `#0A0911` | `#100F1B` | `#181627` | `#211E36` | `#2A2642` | `#B388FF` | `#FBBF24` | `#4C3575` | `#F43F5E` | `#34D399` | `#FBBF24` | `#FBBF24` | `#F3F1FA` | `#A7A2C2` | `#6B6685` |
| `emerald` | Matcha (Mint × Peach) | `#050807` | `#090F0D` | `#0F1714` | `#16211D` | `#1E2D28` | `#253831` | `#34D399` | `#FDA4AF` | `#065F46` | `#FB7185` | `#4ADE80` | `#FBBF24` | `#FDA4AF` | `#EEF5F2` | `#97B0A7` | `#5E756D` |
| `amber` | Lounge (Amber × Teal) | `#070605` | `#0D0B09` | `#14110E` | `#1D1814` | `#27201B` | `#332A23` | `#F59E0B` | `#2DD4BF` | `#78350F` | `#EF4444` | `#2DD4BF` | `#F59E0B` | `#2DD4BF` | `#F7F3EE` | `#B5A89B` | `#75695E` |
| `crimson` | Crimson (Ruby × Gold) | `#070506` | `#0D090B` | `#150F12` | `#1E161A` | `#2A1E24` | `#382730` | `#F43F5E` | `#FBBF24` | `#6B1426` | `#FB7185` | `#34D399` | `#FBBF24` | `#FBBF24` | `#F8F1F3` | `#B8A2A9` | `#786269` |
| `ocean` | Abyss (Indigo × Aqua) | `#05060B` | `#090B14` | `#0F1221` | `#161B30` | `#1F2642` | `#283152` | `#818CF8` | `#22D3EE` | `#2E3270` | `#F43F5E` | `#34D399` | `#FBBF24` | `#22D3EE` | `#EFF2FA` | `#9CA6C7` | `#616B8A` |
| `nordic` | Nordic (Frost × Glacier) | `#06080C` | `#0A0E14` | `#10161F` | `#17202C` | `#202B3B` | `#2A374A` | `#60A5FA` | `#5EEAD4` | `#1E3A63` | `#FB7185` | `#34D399` | `#FBBF24` | `#5EEAD4` | `#EFF4F9` | `#9BA9BA` | `#606E80` |
| `sunset` | Sunset (Tangerine × Berry) | `#080508` | `#0F0A0F` | `#171018` | `#211622` | `#2D1E2E` | `#3B283D` | `#FB923C` | `#E879F9` | `#7C2D12` | `#F43F5E` | `#4ADE80` | `#FBBF24` | `#E879F9` | `#F8F2F7` | `#B9A4B6` | `#7A6577` |
| `mono` | Monochrome (Silver × Ice) | `#060607` | `#0C0C0E` | `#131316` | `#1C1C21` | `#26262D` | `#32323B` | `#E2E8F0` | `#94A3B8` | `#334155` | `#FB7185` | `#4ADE80` | `#FBBF24` | `#CBD5E1` | `#F4F6F8` | `#A1A7B3` | `#686E7A` |

---

## 10. Android Permissions & Manifest Requirements

Declare cleanly in `AndroidManifest.xml`:
- `INTERNET`, `ACCESS_NETWORK_STATE`
- `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `FOREGROUND_SERVICE_DATA_SYNC` (for WorkManager downloads)
- `WAKE_LOCK`
- `POST_NOTIFICATIONS` (runtime permission prompt on Android 13+)
- `READ_MEDIA_AUDIO`, `READ_MEDIA_IMAGES` (Android 13+), `READ_EXTERNAL_STORAGE` (`maxSdkVersion="32"`), `WRITE_EXTERNAL_STORAGE` (`maxSdkVersion="29"`)
- Register `PlaybackService` with `android:foregroundServiceType="mediaPlayback"` and `MEDIA_BROWSER_SERVICE` / `Media3` intent filter.

---

## 11. GitHub Actions CI/CD & Rolling `nightly` Release Specification

Create `.github/workflows/nightly.yml` that matches the automated rolling-release pattern:

```yaml
name: Nightly Android Build & Release

on:
  push:
    branches:
      - main
      - master
  schedule:
    - cron: "0 18 * * *"
  workflow_dispatch:

permissions:
  contents: write

concurrency:
  group: nightly-android-${{ github.ref }}
  cancel-in-progress: true

jobs:
  build-android:
    name: Build Android APK
    runs-on: ubuntu-latest

    steps:
      - name: Checkout repository
        uses: actions/checkout@v4
        with:
          fetch-depth: 0

      - name: Set up JDK 17
        uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: "17"

      - name: Set up Android SDK
        uses: android-actions/setup-android@v3

      - name: Set up Gradle
        uses: gradle/actions/setup-gradle@v4

      - name: Make gradlew executable
        run: chmod +x ./gradlew

      - name: Run Unit Tests & Lint
        run: ./gradlew testDebugUnitTest

      - name: Build APK (Signed Release if secrets exist, else Debug APK)
        env:
          KEYSTORE_BASE64: ${{ secrets.ANDROID_KEYSTORE_BASE64 }}
          KEYSTORE_PASSWORD: ${{ secrets.ANDROID_KEYSTORE_PASSWORD }}
          KEY_ALIAS: ${{ secrets.ANDROID_KEY_ALIAS }}
          KEY_PASSWORD: ${{ secrets.ANDROID_KEY_PASSWORD }}
        run: |
          mkdir -p dist_android
          VERSION_CODE="${{ github.run_number }}"
          VERSION_NAME="nightly-$(git rev-parse --short HEAD)"
          if [ -n "$KEYSTORE_BASE64" ]; then
            echo "$KEYSTORE_BASE64" | base64 -d > app/release.keystore
            ./gradlew assembleRelease \
              -PversionCode="$VERSION_CODE" \
              -PversionName="$VERSION_NAME" \
              -Pandroid.injected.signing.store.file="$(pwd)/app/release.keystore" \
              -Pandroid.injected.signing.store.password="$KEYSTORE_PASSWORD" \
              -Pandroid.injected.signing.key.alias="$KEY_ALIAS" \
              -Pandroid.injected.signing.key.password="$KEY_PASSWORD"
            APK=$(find app/build/outputs/apk/release -name "*.apk" | head -n1)
          else
            ./gradlew assembleDebug \
              -PversionCode="$VERSION_CODE" \
              -PversionName="$VERSION_NAME"
            APK=$(find app/build/outputs/apk/debug -name "*.apk" | head -n1)
          fi
          test -n "$APK"
          cp "$APK" dist_android/OMAKO-ASMR-Android.apk
          ls -lh dist_android/

      - name: Update nightly tag to current commit
        run: |
          git config user.name "github-actions[bot]"
          git config user.email "41898282+github-actions[bot]@users.noreply.github.com"
          git tag -fa nightly -m "Nightly Android build (${{ github.sha }})"
          git push -f origin nightly

      - name: Upload to Nightly Release
        uses: softprops/action-gh-release@v2
        with:
          tag_name: nightly
          name: OMAKO-ASMR Android Nightly Build
          prerelease: true
          make_latest: false
          body: |
            Automated Android APK build (`OMAKO-ASMR-Android.apk`).

            - **Commit:** `${{ github.sha }}`
            - **Branch:** `${{ github.ref_name }}`
            - **Workflow Run:** ${{ github.server_url }}/${{ github.repository }}/actions/runs/${{ github.run_id }}
          files: |
            dist_android/OMAKO-ASMR-Android.apk
```

*Important CI & Packaging Notes:*
- Ensure `gradle/wrapper/gradle-wrapper.jar`, `gradle/wrapper/gradle-wrapper.properties`, and `gradlew` are committed so CI runs cleanly from a fresh checkout.
- Read `-PversionCode` and `-PversionName` in `app/build.gradle.kts` (`defaultConfig`) so every nightly build increments `versionCode` for seamless over-the-top APK updates.
- Do **not** commit 80+ MB `libmpv.so` binaries directly into Git; resolve `mpv-android` via a Gradle dependency (JitPack/Maven Central) or add a cached CI download step that populates `app/src/main/jniLibs/` before `assemble*`.
- Configure GitHub Secrets (`ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`) early; switching from a debug-signed APK to a release-signed APK later requires uninstalling once due to Android signature mismatch.

---

## 12. Phased Implementation Plan & Acceptance Criteria

Execute in clean, testable milestones:

1. **Milestone 1 — Project Scaffold & CI Pipeline:**
   - Initialize Gradle project, Version Catalog, Hilt, Compose Theme (all 11 palettes), Navigation shell, and `.github/workflows/nightly.yml`.
   - **Verify:** `./gradlew testDebugUnitTest assembleDebug` passes in GitHub Actions and publishes `nightly` release APK.
2. **Milestone 2 — Networking, Catalog & Work Detail:**
   - Implement `KikoeruApi`, Auth/Login, Catalog Grid/List, Multi-Tag search, Pagination, Tag localization, Work Detail tree, Full-res Cover Lightbox, Zoomable Bonus Image Viewer, and Text Viewer.
   - **Verify:** Unit tests for API DTO parsing, host normalization, and subtitle pairing pass; app browses catalog and opens work details without crashes.
3. **Milestone 3 — Media3 Background Player, Lyrics & ASMR Audio FX:**
   - Implement `PlaybackService` (`MediaSessionService`), `MpvAudioEngine` (`libmpv` + `AudioFxChainBuilder`), Synced `.lrc`/`.vtt`/`.srt` parser, Sleep Timer, Playback History auto-resume, and Mini/Full Player UI.
   - **Verify:** Audio continues playing with screen off; lockscreen/notification controls update position/play-pause; all `lavfi` FX filter string unit tests pass.
4. **Milestone 4 — Downloader, Scoped Storage & Offline Library:**
   - Implement `DownloadWorker` (`WorkManager`, `.part` resume, audio+image scope, SAF/public storage), `DownloadQueueCoordinator` (batch progress invariant), Offline Scanner (hierarchical `work.tree`, audio-only `work.tracks`, local duration probe, live `SAVED` badges across Catalog/Playlists/History).
   - **Verify:** Batch total MB never shrinks when individual files complete; downloaded files appear in Android File Manager; offline playback works in Airplane Mode.
5. **Milestone 5 — Playlists, Parallel Translator & Privacy:**
   - Implement Playlists CRUD, Parallel Subtitle & Title Translator (Catalog, Offline, History, Playlists, Work Detail), Blur Covers, and 4-digit Salted SHA-256 PIN App Lock.
   - **Verify:** All unit tests + `./gradlew lint` + release/debug APK CI build pass cleanly.
