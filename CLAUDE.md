# Project Rules & Context

Add your project-level rules, context, and guidelines here. This file is loaded automatically by Claude Code and helps establish shared understanding for all work in this project.

## Key Information
- **Project Goal**: A native Android gallery app — device-folder Albums with date-grouped tile grids, and a Favourites section (heart icon in the full-screen viewer) as the core feature. Domain terms live in `CONTEXT.md`; decisions in `docs/adr/`.
- **Tech Stack**: Kotlin + Jetpack Compose, min SDK 26 (Android 8.0). Room for favourites storage, MediaStore for media discovery.
- **Key Constraints**: Favourites are app-private (see ADR 0001), never Android's `IS_FAVORITE` flag. Albums map 1:1 to device folders, never nested. Date grouping uses date-added, not EXIF date-taken.
- **Design**: Material 3 with dynamic color (Material You), fallback palette below Android 12; follows system light/dark, no in-app toggle. The favourite heart is always red, independent of the dynamic palette. Media grids are uniform square tiles with hairline gaps; adjustable columns default to 3 and range from 2 to 6. Home screen is a two-column grid of album cover cards (cover = most recent item, name + count beneath), with the Favourites card pinned first and styled distinctively.

## Architecture
- **Navigation is a Navigation Compose NavHost** (`ui/navigation/GalleryNavHost.kt`), string routes: `home`, `album/{bucketId}`, `favourites`, `ignored_folders`. `MainActivity` keeps the permission gate outside the NavHost. `AlbumScreen` takes `bucketId` (never pass domain objects or item lists through nav args) and auto-pops when the album empties. `FullScreenViewer` is an in-composable overlay inside `MediaGridContent`, NOT a route. Only install a `BackHandler` when intercepting back (multi-select, viewer overlay) — the NavHost handles normal back.
- **Shared grid**: `MediaGridContent` (ui/components) is the one date-grouped grid used by `AlbumScreen` and `FavouritesScreen`. It owns the `TopAppBar`, `BackHandler`, multi-select, and launches `FullScreenViewer`.
- **Data seams and storage**: `GalleryApp` owns the process scope and constructs `GalleryContainer` once; it wires production implementations (no DI framework). Data interfaces are `MediaSource`, `FavouritesSource`, `IgnoredFoldersSource`, `SettingsSource` and `MediaDetailsReader`; `MediaActions` owns media operations. Screens receive seams explicitly for tests. Pure domain use cases (`AlbumsUseCase`, `FavouritesSectionUseCase`) stay Android-free for JVM tests. Room `GalleryDatabase` is schema v3 (favourites + ignored folders); settings use SharedPreferences. Stale favourites are purged only from a successful, complete current snapshot under trusted Full Media Access and with no locked folders hidden. Replayed or partial snapshots cannot authorize purge (ADR 0002).

## Build & Release
- Release version is 2.0.0 (versionCode 2); release enables R8 and resource shrinking.
- Build: `./gradlew assembleRelease` → `app/build/outputs/apk/release/app-release.apk`.
- **Verify gate:** `sh ./gradlew verifyChange --no-daemon` (Windows cmd: `gradlew.bat verifyChange --no-daemon`) runs unit tests, `lintDebug` and `assembleDebug`. The versioned hook `.githooks/pre-push` runs the same command; enable it once per clone with `git config core.hooksPath .githooks`. It is opt-in and the dormant `.github/workflows/verify.yml` uses the same gate when a remote is added.
- **Release shrinking:** release enables R8 (`isMinifyEnabled`) and resource shrinking (`isShrinkResources`). Add keep rules only when a release smoke test shows a need — never turn the shrinkers off.
- **Release signing:** optional, git-ignored `keystore.properties` at the repo root, with explicit `storeFile`, `storePassword`, `keyAlias` and `keyPassword` properties. `storeFile` may be absolute or relative to the directory holding the properties file. A missing/empty property, unreadable file or missing keystore file fails the build clearly; there is no silent fallback. With no file, release is signed with the **debug key** and Gradle prints a warning — fine for side-loading, never for a real release. Never ship an unsigned release APK — Android rejects it as "package appears to be invalid".
- Unit tests are plain JVM tests: `./gradlew test`.

## Important Notes
- **Access and purge**: PhotosOnly, SelectedPhotos, and None can browse where access exists, but do not authorize stale-favourite purge. Unknown or untrusted grants can browse; only Full returned by this foreground permission request establishes trust, and `ON_PAUSE` revokes it. Purge also requires a successful current complete query and no locked folders hidden. Permission state is rechecked on `ON_RESUME` so grants made in Settings are reflected.
- **SDK permission behavior**: API 34+ runtime requests explicitly include `READ_MEDIA_VISUAL_USER_SELECTED` with the applicable `READ_MEDIA_IMAGES` and `READ_MEDIA_VIDEO` permissions. API 33 requests applicable image/video permissions; API 26–32 use `READ_EXTERNAL_STORAGE`.
- **Media actions**: `MediaActions` owns trash, move, share, edit, set-as, and copy operations. API 30+ Trash uses MediaStore consent; API 29 uses recoverable-delete consent when required; API 26–28 directly mutate the provider. Only platform consent operations use `IntentSenderRequest`; Edit/Set as and Share are chooser intents. Copy destinations are on primary storage (API 29+ where this limitation applies).
- **Viewer and grid**: GIF and animated WebP animate only on the active full-screen photo (animated WebP on API 28+); tiles and covers stay still. The viewer includes More, Info, Set as, Copy to album and Slideshow. Grids support tile-to-viewer transitions, swipe-down close, remembered 2–6 columns and Date Scrubber.

## Agent skills

### Issue tracker

Issues and specs live as local markdown files under `.scratch/<feature>/`. See `docs/agents/issue-tracker.md`.

### Triage labels

Default label vocabulary (`needs-triage`, `needs-info`, `ready-for-agent`, `ready-for-human`, `wontfix`). See `docs/agents/triage-labels.md`.

### Domain docs

Single-context: `CONTEXT.md` and `docs/adr/` at the repo root. See `docs/agents/domain.md`.
