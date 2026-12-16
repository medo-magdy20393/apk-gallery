# Seed media & performance baseline (Gallery v2 ticket 05)

Host-side tool for building a large, deterministic synthetic library, loading it
into **one dedicated device folder**, and measuring the grid performance that
nav-and-perf ticket 04 left open. It adds no Android code, no app dependency and
no network use.

The dedicated device folder is an Album in this app (Albums map 1:1 to device
folders), so the same fixture is also the test bed for Cleanup's duplicate and
similar detection later.

## Dependencies

- **Python 3.10+** on the host (tested on 3.14 / Windows).
- **Pillow** (`py -m pip install Pillow`) — used to draw the JPEGs and to decode
  them during verification. Nothing else is required for `generate` / `verify`.
- **ADB**, only for `device`, `load` and `measure --mode capture`. It is found
  via `--adb`, then `ANDROID_HOME` / `ANDROID_SDK_ROOT` (`platform-tools/adb`),
  then `PATH`. On this machine it lives at
  `%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe` but is **not on `PATH`**;
  the automatic SDK lookup handles that.
- Android Studio with Layout Inspector (Hedgehog or newer) for the
  recomposition counts. No app instrumentation is required.

Generated JPEGs, manifests, verification reports and captures default to
`build/`, which the root `.gitignore` already ignores. If you choose a custom
output directory, keep it ignored too.

## Quick start

Run from the repository root:

```powershell
# 1. Generate 3,000 distinct JPEGs + 600 exact copies + 600 near copies.
python tools/seed_media/seed_media.py generate --out build/seed-media-fixture

# 2. Verify counts, JPEG validity and the exact/near relationships.
python tools/seed_media/seed_media.py verify --manifest build/seed-media-fixture/manifest.json `
    --report build/seed-media-fixture/verify.json

# 3. Inspect device/build parameters (read-only).
python tools/seed_media/seed_media.py device --serial <serial> `
    --manifest build/seed-media-fixture/manifest.json

# 4. DRY RUN — prints the plan, changes nothing on the device.
python tools/seed_media/seed_media.py load --manifest build/seed-media-fixture/manifest.json

# 5. Only after parent coordination, with an explicit serial:
python tools/seed_media/seed_media.py load --manifest build/seed-media-fixture/manifest.json `
    --apply --serial <serial> --scan files
```

`generate` is deterministic: the same `--seed` and counts rebuild byte-identical
files and an identical manifest, so repeats do not grow the library. It has the
same ownership boundary as `load`: before rewriting anything in `--out/files`
it checks the local ownership marker (or the previous manifest) and refuses if
a `*.jpg` there is unowned or has been modified. It never deletes a stray file
that did not come from this tool. A first run into a fresh directory needs no
marker; point at a new `--out` if an old directory contains unowned JPEGs.

## What the fixture contains

| Role | Default count | Property |
|---|---|---|
| `src` | 3,000 | Distinct 640x480 JPEGs (colour bands, shapes, an index-derived 8x8 barcode and a label), quality 85. |
| `exact` | 600 | Byte-for-byte `copyfile` of a source; same SHA-256, different filename → an exact Duplicate Group. |
| `near` | 600 | Same picture re-encoded at quality 82/88 after a small brightness change and a tiny mark → different bytes, very close pixels. |

`manifest.json` records each file's role, name, SHA-256, dimensions, quality,
its source, and the seed/counts. Copies are spread round-robin over the sources,
so 600 exact copies form 600 two-item Duplicate Groups.

`verify` independently re-hashes every file, decodes it with Pillow (`verify()`
plus a full `load()`), checks the declared dimensions, checks that each exact
copy is byte-identical to its declared source, checks that each near copy has a
*different* hash from its source, and measures each near copy's 64-bit dHash
distance from that source. The observed maximum on the default fixture is 8 of
64 bits (limit 12); exact groups and counts are reported too. Any failure exits
with code 1 and a `problems` list.

## Device safety

- `load` is a **dry run unless `--apply` is passed**, and `--apply` in turn
  requires an explicit `--serial`. The dry run is entirely host-side: it does
  not even look for ADB, so no device is touched by default.
- Writes are confined to the **fixed** folder `/sdcard/Pictures/GalleryV2Seed`.
  There is no `--device-dir` flag to redirect them; every path embedded in a
  shell command is validated against that safe prefix and shell-quoted, and
  package/filename inputs are validated before use. Invalid input fails before
  ADB is invoked.
- Only filenames validated against the manifest and the tool's own
  `role_00000.jpg` pattern are pushed (in small batches). There is no
  whole-directory `adb push files/.`, so an untracked file in `files/` can
  never be copied to the device.
- Before writing, the tool reads the hidden marker (`.gallery-v2-seed.json`),
  listing **all** entries including hidden ones, and records the exact
  filenames it wrote. It refuses to write if the marker belongs to another
  tool, if the folder has any unmarked/unknown entry, or if the manifest SHA-256
  differs from the recorded one (a same-name collision). An interrupted prior
  load is resumed by re-pushing only the recorded names.
- `--wipe-fixture` (also requiring `--apply`) deletes only those explicitly
  recorded filenames — never a `*.jpg` wildcard — and refuses if anything
  unknown is present in the folder. It is the only delete path in the tool. Use
  `--also-load` to reload in the same invocation after switching manifests.
- `--scan files` broadcasts `MEDIA_SCANNER_SCAN_FILE` once for each validated
  manifest filename; `--scan dir` scans the folder once; `--scan none` skips.
  Android 12+ may ignore scan broadcasts. On `ON_RESUME` the app **re-queries
  MediaStore; it does not index unscanned files itself**. Whether the pushed
  files actually appear as an Album must be verified on the device (see the
  pending steps below) — do not assume resuming the app indexes them.
- Loading thousands of items onto a device needs parent coordination. Do not
  pass `--apply` on someone's personal device.

## Performance procedure (repeat this for ticket 28)

### Preconditions and parameters to record

1. An **authorized, connected test device** with the fixture loaded and the
   `GalleryV2Seed` Album open, at the top of the grid, in portrait.
2. Use the **same device and the same fixture** for baseline and comparison,
   and the same gesture parameters. The **APKs intentionally differ**: the
   baseline is the current release and the comparison is the ticket 28 release
   2.0 candidate — that difference is what is being measured, not a parameter
   that must match. Use a release APK for the jank measurement; use a
   debuggable build from the same commit for the recomposition counts.
3. Quiet conditions: screen on, charging, battery not hot, no other heavy app,
   same orientation, no orientation change mid-run.
4. Record these with the tool and shell, and paste them next to the numbers:

```powershell
python tools/seed_media/seed_media.py device --serial <serial> --manifest build/seed-media-fixture/manifest.json
git rev-parse HEAD
python -c "import hashlib,pathlib; p=pathlib.Path('app/build/outputs/apk/release/app-release.apk'); print(hashlib.sha256(p.read_bytes()).hexdigest())"
adb -s <serial> shell dumpsys package com.apkgallery | Select-String versionName
```

Record: serial, model, fingerprint, Android release/SDK, `wm size`, `wm
density`, build type, battery temperature, ADB version, git commit, APK SHA-256,
versionName/versionCode, build variant, fixture manifest SHA-256 and counts,
plus the swipe parameters below. Never compare numbers taken with a different
device, fixture or gesture setup; the APK SHA-256/version *should* differ
between baseline and comparison — record both, but do not treat that difference
as invalidating the comparison.

### Janky-frame ratio while flinging

Automated capture (the Album must already be open and foregrounded):

```powershell
python tools/seed_media/seed_media.py measure --mode capture --apply --serial <serial> `
    --package com.apkgallery --swipes 12 --swipe-duration-ms 90 `
    --pause-s 0.2 --settle-s 1 --out build/seed-media-captures/baseline
```

Equivalent manual commands:

```powershell
adb -s <serial> shell dumpsys gfxinfo com.apkgallery reset
# repeat 12 times, ~0.2 s apart (adapt coordinates to wm size):
adb -s <serial> shell input swipe 540 1968 540 600 90
adb -s <serial> shell dumpsys gfxinfo com.apkgallery framestats > build/seed-media-captures/baseline/gfxinfo.txt
python tools/seed_media/seed_media.py measure --mode parse --input build/seed-media-captures/baseline/gfxinfo.txt
```

**Ratio method:** use gfxinfo's `Janky frames` divided by `Total frames rendered`
from the same summary returned by `dumpsys gfxinfo com.apkgallery framestats`.
The parser reports those two values and their ratio, and cross-checks gfxinfo's
percentage within 0.5 percentage points when present. `PROFILEDATA` is only a
bounded tail of frame details; its row count and `Flags` values are not used as
the denominator or as a substitute for the summary counters. Use the same swipe
count, duration, pause, settle time and scroll direction for baseline and
comparison; report the ratio, not a subjective "feel".

On Android 13, the process summary precedes per-window `Window:` sections.
When window sections are present, the parser selects only that process summary;
window counters can repeat the same totals or include zero-frame windows.
Summary-only captures remain supported. Battery temperature is read from the
case-insensitive `temperature:` line in `dumpsys battery` (tenths of a degree C).

### Recomposition counts while selecting

Use Android Studio Layout Inspector against a **debuggable** build from the
same commit:

1. Open the fixture Album on the device, then attach Layout Inspector to
   `com.apkgallery` and enable **Show recomposition counts**.
2. Note the count shown on the shared grid node (`MediaGridContent`'s
   `LazyVerticalGrid`), then perform one selection event with `adb shell input`,
   and read the count again.
3. Record four **deltas** (after − before), using the same tile positions on
   both runs: (a) long-press to enter multi-select, (b) tap a second tile,
   (c) tap a third tile, (d) exit selection.
4. Repeat each event three times and record the median delta.

**Measurement method / denominator:** there is no percentage denominator.
The unit is *recompositions of the grid composable per selection event*,
computed as `count_after_event − count_immediately_before_event` from Layout
Inspector. Report the four deltas (and their medians), not a total. This counts
the shared grid only; it is exactly the thing ticket 04's stable keys and
`contentType` are meant to reduce.

Optional, **not part of this ticket**: a debug-only in-app counter could make
this headless. That would be a production-code change with its own verification
and is deliberately not included here.

### Comparison for ticket 28

Repeat the procedure unchanged with the release 2.0 candidate on the same
device/fixture and record the new numbers beside the baseline in
`.scratch/nav-and-perf/issues/04-grid-performance.md`. A comparison is valid
only when every recorded parameter matches; call out any difference explicitly.
A lower janky-frame ratio and lower selection deltas are the target. Record
numbers only from a real authorized-device run — never estimate them.

## Current baseline status

**Device baseline recorded; recomposition measurement pending.** The authorized
POCO X3 Pro run indexed 4,200 items and measured 8/385 janky frames (2.08%)
across the documented 12-swipe procedure. Device/build details and remaining
recomposition work are recorded in
`.scratch/nav-and-perf/issues/04-grid-performance.md`.

### Ticket 20 media analysis benchmark

Prerequisites: build/install the debug app and androidTest APK on one authorized
connected device (`adb devices`), load the generated fixture into
`Pictures/GalleryV2Seed`, and grant the app media/photo access in Android
Settings. The benchmark requires the fixture to be readable; when opted in,
missing or duplicate fixture rows fail the instrumentation test.

Run only the benchmark on the attached device. The instrumentation arguments
select the benchmark class and opt in to the run.

```powershell
adb shell am instrument -w -e runMediaAnalysisBenchmark true -e class com.apkgallery.benchmark.MediaAnalysisBenchmarkTest com.apkgallery.test/androidx.test.runner.AndroidJUnitRunner
```

The test processes SHA-256 for all seeded images and samples one image in 25
for BitmapFactory and `loadThumbnail` timings. SHA-256 and thumbnail measurements
run before sampled decode, then dHash consumes that same bounded 128 px decode;
this fixed order can affect later timings through cache and thermal state.
