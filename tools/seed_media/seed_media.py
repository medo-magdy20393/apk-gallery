#!/usr/bin/env python3
"""Seed a large synthetic media library and record performance baselines.

Host-side companion for Gallery v2 ticket 05. It has no Android-side code and
does not change application dependencies. All generated files stay under a
git-ignored output directory; device writes are confined to one dedicated
fixture folder and are opt-in with ``--apply``.

See README.md in this directory for the full workflow and the measurement
procedure that ticket 28 repeats.

Commands:
    generate  build a deterministic set of JPEGs + manifest
    verify    check counts, JPEG validity and exact/near-copy relationships
    device    print read-only device/build parameters as JSON
    load      push the fixture to a dedicated device folder (dry-run by default)
    measure   parse a gfxinfo capture, or capture a fling run (opt-in)
"""

from __future__ import annotations

import argparse
import colorsys
import hashlib
import json
import os
import random
import re
import shutil
import subprocess
import sys
import time
from pathlib import Path

try:
    from PIL import Image, ImageDraw, ImageEnhance
except ImportError:  # pragma: no cover - environment guard
    print(
        "Pillow is required. Install it with: py -m pip install Pillow",
        file=sys.stderr,
    )
    raise SystemExit(2)


SCHEMA = 1
SIGNATURE = "gallery-v2-seed-media/1"
REPO_ROOT = Path(__file__).resolve().parents[2]
DEFAULT_OUT = REPO_ROOT / "build" / "seed-media-fixture"
# Writes are confined to this one fixed folder; there is deliberately no
# --device-dir flag that could redirect them somewhere unsafe.
SAFE_DEVICE_DIR = "/sdcard/Pictures/GalleryV2Seed"
DEVICE_DIR_RE = re.compile(r"^/sdcard/Pictures/[A-Za-z0-9_-]+$")
PACKAGE_RE = re.compile(r"^[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)+$")
FILENAME_RE = re.compile(r"^(?:src|exact|near)_\d{5}\.jpg$")
DEFAULT_PACKAGE = "com.apkgallery"
MARKER_NAME = ".gallery-v2-seed.json"
LOCAL_MARKER_NAME = ".gallery-v2-seed-local.json"
DHASH_SIZE = 8
DHASH_MAX_DISTANCE = 12  # generous upper bound; real near copies are usually 0-4


# --------------------------------------------------------------------------- #
# small helpers
# --------------------------------------------------------------------------- #
def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(1 << 20), b""):
            digest.update(chunk)
    return digest.hexdigest()


def write_json(path: Path, payload: object) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    tmp = path.with_suffix(path.suffix + ".tmp")
    tmp.write_text(json.dumps(payload, indent=2, sort_keys=True) + "\n", encoding="utf-8")
    tmp.replace(path)


def dhash(image: Image.Image) -> int:
    """64-bit difference hash; insensitive to small brightness/quality changes."""
    grey = image.convert("L").resize(
        (DHASH_SIZE + 1, DHASH_SIZE), Image.Resampling.LANCZOS
    )
    pixels = list(getattr(grey, "get_flattened_data", grey.getdata)())
    bits = 0
    for row in range(DHASH_SIZE):
        for col in range(DHASH_SIZE):
            left = pixels[row * (DHASH_SIZE + 1) + col]
            right = pixels[row * (DHASH_SIZE + 1) + col + 1]
            bits = (bits << 1) | (1 if left > right else 0)
    return bits


def hamming(a: int, b: int) -> int:
    return (a ^ b).bit_count()


def shell_quote(value: str) -> str:
    """Quote a single shell argument, rejecting anything that could break out."""
    if (
        not isinstance(value, str)
        or not value
        or "'" in value
        or "\n" in value
        or "\r" in value
        or "\x00" in value
    ):
        raise SystemExit(f"unsafe value rejected before shell interpolation: {value!r}")
    return "'" + value + "'"


def validate_device_dir(value: str) -> str:
    candidate = (value or "").rstrip("/")
    if not DEVICE_DIR_RE.fullmatch(candidate):
        raise SystemExit(
            f"unsafe device directory rejected: {value!r}; writes are confined to "
            f"{SAFE_DEVICE_DIR}"
        )
    return candidate


def validate_package(value: str) -> str:
    if not isinstance(value, str) or not PACKAGE_RE.fullmatch(value):
        raise SystemExit(f"unsafe package name rejected: {value!r}")
    return value


def validate_filenames(names: object) -> list[str]:
    """Only the exact names this tool generates may be used in commands/pushes."""
    if not isinstance(names, (list, tuple)):
        raise SystemExit(f"fixture filename list is missing or invalid: {names!r}")
    seen: set[str] = set()
    result: list[str] = []
    for name in names:
        if not isinstance(name, str) or not FILENAME_RE.fullmatch(name):
            raise SystemExit(f"unsafe/unexpected fixture filename rejected: {name!r}")
        if name in seen:
            raise SystemExit(f"duplicate fixture filename rejected: {name!r}")
        seen.add(name)
        result.append(name)
    return result


def load_manifest(path: Path) -> dict:
    if not path.is_file():
        raise SystemExit(f"manifest not found: {path}")
    payload = json.loads(path.read_text(encoding="utf-8"))
    if payload.get("schema") != SCHEMA:
        raise SystemExit(f"unsupported manifest schema: {payload.get('schema')}")
    validate_filenames([entry["name"] for entry in payload["entries"]])
    return payload


def local_ownership(out: Path) -> dict[str, str]:
    """Map name -> sha256 of files this tool previously generated in ``out``.

    A local marker is preferred; a manifest from an earlier run is also an
    ownership record because it lists the exact names and hashes we wrote.
    """
    owned: dict[str, str] = {}
    for candidate in (out / LOCAL_MARKER_NAME, out / "manifest.json"):
        if not candidate.is_file():
            continue
        try:
            payload = json.loads(candidate.read_text(encoding="utf-8"))
        except (OSError, json.JSONDecodeError, ValueError):
            continue
        if payload.get("tool") != SIGNATURE and payload.get("signature") != SIGNATURE:
            continue
        if candidate.name == LOCAL_MARKER_NAME:
            files = payload.get("files", {})
            if isinstance(files, dict):
                for name, digest in files.items():
                    if isinstance(name, str) and FILENAME_RE.fullmatch(name) and isinstance(digest, str):
                        owned.setdefault(name, digest)
        else:
            for entry in payload.get("entries", []):
                name, digest = entry.get("name"), entry.get("sha256")
                if isinstance(name, str) and FILENAME_RE.fullmatch(name) and isinstance(digest, str):
                    owned.setdefault(name, digest)
    return owned


def validate_metadata_targets(out: Path) -> None:
    """Refuse to replace metadata files unless each target is ours."""
    signatures = {
        LOCAL_MARKER_NAME: ("signature",),
        "manifest.json": ("tool", "signature"),
    }
    for filename, fields in signatures.items():
        path = out / filename
        if not path.exists():
            continue
        try:
            payload = json.loads(path.read_text(encoding="utf-8"))
        except (OSError, json.JSONDecodeError, ValueError):
            payload = None
        if not isinstance(payload, dict) or not any(
            payload.get(field) == SIGNATURE for field in fields
        ):
            raise SystemExit(
                f"refusing to replace unowned metadata file: {path}"
            )


# --------------------------------------------------------------------------- #
# generate
# --------------------------------------------------------------------------- #
def make_source(index: int, width: int, height: int, seed: int) -> Image.Image:
    rng = random.Random(seed * 1_000_003 + index)
    hue = (index * 137) % 360
    image = Image.new("RGB", (width, height), (16, 18, 24))
    draw = ImageDraw.Draw(image)

    # Wide colour bands give each source a distinct large-scale appearance.
    bands = 16
    for band in range(bands):
        y0 = band * height // bands
        y1 = (band + 1) * height // bands
        sat = 0.45 + 0.4 * ((band + index) % 5) / 4
        val = 0.35 + 0.6 * ((band * 3 + index) % 7) / 6
        colour = tuple(int(c * 255) for c in colorsys.hsv_to_rgb((hue + band * 9) % 360 / 360, sat, val))
        draw.rectangle((0, y0, width, y1), fill=colour)

    # A handful of deterministic shapes.
    for _ in range(7):
        x0, x1 = sorted(rng.sample(range(width), 2))
        y0, y1 = sorted(rng.sample(range(height), 2))
        colour = tuple(rng.randrange(256) for _ in range(3))
        if rng.random() < 0.5:
            draw.rectangle((x0, y0, x1, y1), fill=colour)
        else:
            draw.ellipse((x0, y0, x1, y1), fill=colour)

    # An 8x8 barcode derived from the index guarantees distinct pixel content
    # (and therefore distinct JPEG bytes) even if two seeds collide on hue.
    bits = hashlib.sha256(f"seed:{seed}:index:{index}".encode("ascii")).digest()[:8]
    cell = max(4, min(width, height) // 40)
    for byte_i, byte in enumerate(bits):
        for bit_i in range(8):
            if byte & (1 << bit_i):
                x = 6 + byte_i * (cell + 2)
                y = height - 6 - (8 - bit_i) * (cell + 2)
                draw.rectangle((x, y, x + cell, y + cell), fill=(255, 255, 255))
    draw.text((8, 8), f"GV2 {index:05d}", fill=(255, 255, 255))
    return image


def make_near(source: Image.Image, index: int, quality: int) -> Image.Image:
    rng = random.Random(9_000_001 + index)
    factor = rng.uniform(0.965, 0.985) if index % 2 else rng.uniform(1.015, 1.035)
    near = ImageEnhance.Brightness(source).enhance(factor)
    # A tiny deterministic mark guarantees the bytes differ from the source.
    draw = ImageDraw.Draw(near)
    x = rng.randrange(max(1, near.width - 12))
    y = rng.randrange(max(1, near.height - 12))
    draw.rectangle((x, y, x + 7, y + 7), fill=(rng.randrange(256), rng.randrange(256), rng.randrange(256)))
    return near


def cmd_generate(args: argparse.Namespace) -> int:
    out = Path(args.out).resolve()
    validate_metadata_targets(out)
    files_dir = out / "files"
    files_dir.mkdir(parents=True, exist_ok=True)

    # Same ownership boundary as the device side: only remove files we can prove
    # this tool generated (recorded in the local marker or previous manifest),
    # and never touch a stray/modified JPEG that happens to sit in --out/files.
    expected_names = validate_filenames(
        [f"src_{i:05d}.jpg" for i in range(args.count)]
        + [f"exact_{i:05d}.jpg" for i in range(args.exact_copies)]
        + [f"near_{i:05d}.jpg" for i in range(args.near_copies)]
    )
    expected = set(expected_names)
    owned = local_ownership(out)
    existing = sorted(path for path in files_dir.glob("*.jpg"))
    for path in existing:
        if path.name not in expected:
            raise SystemExit(
                f"refusing to generate: unowned file in output directory: {path}"
            )
        if owned.get(path.name) != sha256_file(path):
            raise SystemExit(
                f"refusing to overwrite unowned/modified file: {path}"
            )
    for path in existing:
        path.unlink()
    if existing:
        print(f"replaced {len(existing)} previously generated JPEG(s) in {files_dir}")

    params = {
        "count": args.count,
        "exact_copies": args.exact_copies,
        "near_copies": args.near_copies,
        "seed": args.seed,
        "width": args.width,
        "height": args.height,
        "quality": args.quality,
    }
    entries: list[dict] = []

    def add(role: str, index: int, image: Image.Image, source_name: str | None, quality: int) -> dict:
        digest = hashlib.sha256()
        name = f"{role}_{index:05d}.jpg"
        path = files_dir / name
        image.save(path, "JPEG", quality=quality)
        digest.update(path.read_bytes())
        entry = {
            "role": role,
            "name": name,
            "sha256": digest.hexdigest(),
            "source": source_name,
            "width": image.width,
            "height": image.height,
            "quality": quality,
        }
        entries.append(entry)
        return entry

    print(f"generating {args.count} distinct JPEGs ({args.width}x{args.height}, q{args.quality}) ...")
    sources: list[dict] = []
    for i in range(args.count):
        image = make_source(i, args.width, args.height, args.seed)
        sources.append(add("src", i, image, None, args.quality))
        if (i + 1) % 500 == 0:
            print(f"  {i + 1}/{args.count}")

    for i in range(args.exact_copies):
        source = sources[i % len(sources)]
        src_path = files_dir / source["name"]
        dst = files_dir / f"exact_{i:05d}.jpg"
        shutil.copyfile(src_path, dst)  # byte-for-byte
        entries.append({
            "role": "exact",
            "name": dst.name,
            "sha256": source["sha256"],
            "source": source["name"],
            "width": source["width"],
            "height": source["height"],
            "quality": source["quality"],
        })

    for i in range(args.near_copies):
        source = sources[i % len(sources)]
        src = Image.open(files_dir / source["name"])
        src.load()
        near_quality = min(95, args.quality + (3 if i % 2 else -3))
        near = make_near(src, i, near_quality)
        entry = add("near", i, near, source["name"], near_quality)
        if entry["sha256"] == source["sha256"]:
            raise SystemExit(f"near copy {entry['name']} unexpectedly identical to source")

    manifest = {
        "schema": SCHEMA,
        "tool": SIGNATURE,
        "params": params,
        "counts": {
            "sources": args.count,
            "exact": args.exact_copies,
            "near": args.near_copies,
            "total": len(entries),
        },
        "entries": entries,
    }
    manifest_path = out / "manifest.json"
    write_json(manifest_path, manifest)
    write_json(out / LOCAL_MARKER_NAME, {
        "signature": SIGNATURE,
        "files": {entry["name"]: entry["sha256"] for entry in entries},
    })
    print(
        f"wrote {len(entries)} JPEGs to {files_dir} and {manifest_path} "
        f"(sha256 {sha256_file(manifest_path)[:16]})"
    )
    return 0


# --------------------------------------------------------------------------- #
# verify
# --------------------------------------------------------------------------- #
def cmd_verify(args: argparse.Namespace) -> int:
    manifest_path = Path(args.manifest).resolve()
    manifest = load_manifest(manifest_path)
    files_dir = manifest_path.parent / "files"
    entries = manifest["entries"]
    params = manifest["params"]
    problems: list[str] = []
    by_name = {entry["name"]: entry for entry in entries}
    if len(by_name) != len(entries):
        problems.append("duplicate filenames in manifest")

    by_hash: dict[str, list[dict]] = {}
    exact_group_sizes: list[int] = []
    near_distances: list[int] = []
    for entry in entries:
        path = files_dir / entry["name"]
        if not path.is_file():
            problems.append(f"missing file: {path}")
            continue
        actual = sha256_file(path)
        if actual != entry["sha256"]:
            problems.append(f"hash mismatch: {entry['name']}")
        by_hash.setdefault(actual, []).append(entry)

        try:
            with Image.open(path) as probe:
                fmt = probe.format
                size = probe.size
                probe.verify()
            with Image.open(path) as decoded:
                decoded.load()
        except Exception as exc:  # noqa: BLE001 - any decode failure is a real problem
            problems.append(f"invalid JPEG {entry['name']}: {exc}")
            continue
        if fmt != "JPEG":
            problems.append(f"not a JPEG: {entry['name']} ({fmt})")
        if size != (params["width"], params["height"]):
            problems.append(f"wrong dimensions: {entry['name']} {size}")

    declared_counts = manifest["counts"]
    actual_counts = {"sources": 0, "exact": 0, "near": 0}
    for entry in entries:
        key = "sources" if entry["role"] == "src" else entry["role"]
        if key in actual_counts:
            actual_counts[key] += 1
    for key, value in actual_counts.items():
        if value != declared_counts.get(key):
            problems.append(f"count mismatch for {key}: {value} != {declared_counts.get(key)}")
    if len(entries) != declared_counts.get("total"):
        problems.append(f"total count mismatch: {len(entries)} != {declared_counts.get('total')}")

    for entry in entries:
        source_name = entry["source"]
        if entry["role"] == "src":
            if source_name is not None:
                problems.append(f"source {entry['name']} has a parent")
            continue
        source = by_name.get(source_name) if source_name else None
        if source is None:
            problems.append(f"{entry['role']} {entry['name']} has unknown source {source_name!r}")
            continue
        if source["role"] != "src":
            problems.append(f"{entry['name']} points at non-source {source_name}")
        if entry["role"] == "exact":
            if entry["sha256"] != source["sha256"]:
                problems.append(f"exact copy {entry['name']} is not byte-identical to {source_name}")
        else:  # near
            if entry["sha256"] == source["sha256"]:
                problems.append(f"near copy {entry['name']} is byte-identical to {source_name}")
            src_path = files_dir / source["name"]
            near_path = files_dir / entry["name"]
            if src_path.is_file() and near_path.is_file():
                with Image.open(src_path) as src_img, Image.open(near_path) as near_img:
                    distance = hamming(dhash(src_img), dhash(near_img))
                near_distances.append(distance)
                if distance > DHASH_MAX_DISTANCE:
                    problems.append(
                        f"near copy {entry['name']} dHash distance {distance} > {DHASH_MAX_DISTANCE}"
                    )

    for digest, group in by_hash.items():
        roles = {item["role"] for item in group}
        if "near" in roles and len(group) > 1:
            problems.append(f"near copy shares bytes with {digest[:12]}")
        if "src" in roles:
            exact_group_sizes.append(len(group))
    duplicate_groups = [n for n in exact_group_sizes if n > 1]
    if declared_counts.get("exact", 0) > 0 and not duplicate_groups:
        problems.append("no byte-identical duplicate groups found")
    unique_source_hashes = {
        entry["sha256"] for entry in entries if entry["role"] == "src"
    }
    if len(unique_source_hashes) != actual_counts["sources"]:
        problems.append("two distinct sources share the same bytes")

    report = {
        "manifest": str(manifest_path),
        "manifest_sha256": sha256_file(manifest_path),
        "counts": actual_counts,
        "total_files": len(entries),
        "duplicate_groups": len(duplicate_groups),
        "largest_duplicate_group": max(duplicate_groups, default=0),
        "near_copy_dhash_distance": {
            "samples": len(near_distances),
            "max": max(near_distances, default=0),
            "mean": round(sum(near_distances) / len(near_distances), 2) if near_distances else None,
            "limit": DHASH_MAX_DISTANCE,
        },
        "problems": problems,
        "ok": not problems,
    }
    print(json.dumps(report, indent=2))
    if args.report:
        write_json(Path(args.report).resolve(), report)
    return 0 if not problems else 1


# --------------------------------------------------------------------------- #
# adb plumbing
# --------------------------------------------------------------------------- #
def find_adb(explicit: str | None) -> str:
    if explicit:
        path = Path(explicit).expanduser()
        if not path.is_file():
            raise SystemExit(f"adb not found at {path}")
        return str(path)
    for env in ("ANDROID_HOME", "ANDROID_SDK_ROOT"):
        root = os.environ.get(env)
        if root:
            candidate = Path(root) / "platform-tools" / ("adb.exe" if os.name == "nt" else "adb")
            if candidate.is_file():
                return str(candidate)
    found = shutil.which("adb")
    if found:
        return found
    raise SystemExit("adb not found; set ANDROID_HOME or pass --adb <path>")


def adb_run(adb: str, serial: str | None, *args: str, check: bool = True) -> subprocess.CompletedProcess:
    command = [adb]
    if serial:
        command += ["-s", serial]
    command += list(args)
    result = subprocess.run(command, capture_output=True, text=True)
    if check and result.returncode != 0:
        raise SystemExit(
            f"adb command failed: {' '.join(command)}\n{result.stdout}{result.stderr}"
        )
    return result


def connected_serials(adb: str) -> list[str]:
    result = adb_run(adb, None, "devices")
    serials: list[str] = []
    for line in result.stdout.splitlines()[1:]:
        parts = line.split()
        if len(parts) >= 2 and parts[1] == "device":
            serials.append(parts[0])
    return serials


def require_authorized_device(adb: str, serial: str | None, apply: bool) -> str:
    serials = connected_serials(adb)
    if not apply:
        return serial or (serials[0] if serials else "<no-device-dry-run>")
    if not serial:
        raise SystemExit("--apply requires --serial <device-serial> (explicit authorisation)")
    if serial not in serials:
        raise SystemExit(
            f"device {serial} is not connected/authorised; found {serials or 'none'}. "
            "Coordinate with the parent before loading fixtures onto a device."
        )
    return serial


def getprop(adb: str, serial: str, key: str) -> str:
    return adb_run(adb, serial, "shell", "getprop", key, check=False).stdout.strip()


def device_info(adb: str, serial: str, manifest_path: Path | None) -> dict:
    size = adb_run(adb, serial, "shell", "wm size", check=False).stdout.strip()
    density = adb_run(adb, serial, "shell", "wm density", check=False).stdout.strip()
    battery = adb_run(adb, serial, "shell", "dumpsys battery", check=False).stdout
    temp_match = re.search(r"^\s*temperature:\s*(\d+)\s*$", battery, re.M | re.I)
    return {
        "serial": serial,
        "model": getprop(adb, serial, "ro.product.model"),
        "brand": getprop(adb, serial, "ro.product.brand"),
        "fingerprint": getprop(adb, serial, "ro.build.fingerprint"),
        "release": getprop(adb, serial, "ro.build.version.release"),
        "sdk": getprop(adb, serial, "ro.build.version.sdk"),
        "build_type": getprop(adb, serial, "ro.build.type"),
        "wm_size": size,
        "wm_density": density,
        "battery_temperature_tenths_c": int(temp_match.group(1)) if temp_match else None,
        "adb_version": adb_run(adb, None, "version").stdout.strip().splitlines()[0],
        "fixture_manifest_sha256": sha256_file(manifest_path) if manifest_path and manifest_path.is_file() else None,
    }


def cmd_device(args: argparse.Namespace) -> int:
    adb = find_adb(args.adb)
    serial = require_authorized_device(adb, args.serial, apply=False)
    if serial.startswith("<"):
        raise SystemExit("device command needs a connected device: pass --serial or connect one")
    manifest = Path(args.manifest).resolve() if args.manifest else None
    print(json.dumps(device_info(adb, serial, manifest), indent=2))
    return 0


# --------------------------------------------------------------------------- #
# load
# --------------------------------------------------------------------------- #
def fixture_state(adb: str, serial: str, device_dir: str) -> dict:
    """Read the whole fixture directory (including hidden entries) and marker."""
    device_dir = validate_device_dir(device_dir)
    if adb_run(adb, serial, "shell", f"test -d {shell_quote(device_dir)}", check=False).returncode != 0:
        return {"exists": False, "entries": [], "marker": None}
    listing = adb_run(adb, serial, "shell", f"ls -1a {shell_quote(device_dir)}", check=False)
    if listing.returncode != 0:
        raise SystemExit(
            f"cannot list fixture directory {device_dir}: "
            f"{listing.stderr.strip() or listing.stdout.strip()}"
        )
    entries = [
        line.strip()
        for line in listing.stdout.splitlines()
        if line.strip() not in ("", ".", "..")
    ]
    marker_file = f"{device_dir}/{MARKER_NAME}"
    raw = adb_run(adb, serial, "shell", f"cat {shell_quote(marker_file)}", check=False)
    marker = None
    if raw.returncode == 0 and raw.stdout.strip():
        try:
            marker = json.loads(raw.stdout)
        except json.JSONDecodeError:
            marker = None
    return {"exists": True, "entries": entries, "marker": marker}


def chunks(items: list[str], size: int):
    for start in range(0, len(items), size):
        yield items[start:start + size]


def marker_names(marker: dict | None) -> list[str] | None:
    """Filenames this tool explicitly recorded on the device, or None."""
    if not marker or marker.get("signature") != SIGNATURE:
        return None
    return validate_filenames(marker.get("filenames", []))


def refuse_unknown(device_dir: str, entries: list[str], owned: list[str]) -> None:
    allowed = set(owned) | {MARKER_NAME}
    unknown = [entry for entry in entries if entry not in allowed]
    if unknown:
        sample = ", ".join(unknown[:5])
        raise SystemExit(
            f"refusing to touch {device_dir}: {len(unknown)} unmarked/unknown entr(y|ies) "
            f"({sample}{' ...' if len(unknown) > 5 else ''}); this tool never modifies "
            "content it cannot prove it wrote"
        )


def wipe_owned(adb: str, serial: str, device_dir: str, state: dict, marker_local: Path) -> None:
    marker = state["marker"]
    if not marker or marker.get("signature") != SIGNATURE:
        raise SystemExit("refusing to wipe: fixture marker missing or belongs to another tool")
    owned = marker_names(marker)
    refuse_unknown(device_dir, state["entries"], owned)
    # Explicit filenames, never a *.jpg wildcard; batched to stay below ARG_MAX.
    for batch in chunks(sorted(owned), 80):
        paths = " ".join(shell_quote(f"{device_dir}/{name}") for name in batch)
        adb_run(adb, serial, "shell", f"rm -f {paths}")
    print(f"wiped {len(owned)} recorded fixture JPEG(s) by explicit filename (marker kept)")
    empty = {
        "signature": SIGNATURE,
        "manifest_sha256": None,
        "file_count": 0,
        "filenames": [],
        "written_by": "tools/seed_media/seed_media.py",
    }
    write_json(marker_local, empty)
    adb_run(adb, serial, "push", str(marker_local), f"{device_dir}/{MARKER_NAME}")


def cmd_load(args: argparse.Namespace) -> int:
    manifest_path = Path(args.manifest).resolve()
    manifest = load_manifest(manifest_path)  # validates every manifest filename
    files_dir = manifest_path.parent / "files"
    if not files_dir.is_dir():
        raise SystemExit(f"generated files directory not found: {files_dir}")
    names = validate_filenames([entry["name"] for entry in manifest["entries"]])
    if len(names) != manifest["counts"]["total"]:
        raise SystemExit("manifest entry count does not match its declared total")
    manifest_sha = sha256_file(manifest_path)
    device_dir = validate_device_dir(SAFE_DEVICE_DIR)
    marker_local = manifest_path.parent / MARKER_NAME
    print(f"fixture: {manifest_path} ({len(names)} validated files)")
    print(f"device:  {args.serial or '<not specified>'}  dir: {device_dir}  "
          f"mode: {'APPLY' if args.apply else 'DRY RUN'}")

    if not args.apply:
        # Host-only dry run: no adb lookup, no device interaction of any kind.
        print("DRY RUN: no device changes. Pass --apply --serial <id> after parent coordination.")
        if args.wipe_fixture:
            print("would wipe only the filenames recorded in the device marker")
        print(f"would push {len(names)} manifest-listed JPEGs to {device_dir}, "
              f"then scan with mode={args.scan}")
        return 0

    adb = find_adb(args.adb)
    serial = require_authorized_device(adb, args.serial, apply=True)
    if args.serial is None:
        raise SystemExit("--apply requires --serial")

    state = fixture_state(adb, serial, device_dir)
    if args.wipe_fixture:
        wipe_owned(adb, serial, device_dir, state, marker_local)
        state = fixture_state(adb, serial, device_dir)
        if not args.also_load:
            return 0

    marker = state["marker"]
    if marker is not None and marker.get("signature") != SIGNATURE:
        raise SystemExit("refusing to write: fixture marker belongs to a different tool")
    owned = marker_names(marker)
    if owned is None:
        if state["entries"]:
            raise SystemExit(
                f"refusing to write: {device_dir} contains {len(state['entries'])} unmarked "
                "entries; this tool never overwrites unknown device content"
            )
        owned = []
    refuse_unknown(device_dir, state["entries"], owned)

    # An emptied marker (after --wipe-fixture) owns no filenames and is safe to
    # load into; a non-empty marker from a different manifest needs a wipe first.
    if owned and marker.get("manifest_sha256") != manifest_sha:
        collisions = sorted(set(names) & set(owned))
        detail = f"; same-name collisions: {collisions[:3]}" if collisions else ""
        raise SystemExit(
            "refusing to write: the device fixture was loaded from a different manifest "
            f"(manifest SHA-256 mismatch{detail}); run with --wipe-fixture "
            "(add --also-load to reload in the same invocation) first"
        )

    # Write the marker first so an interrupted/incomplete load can be resumed:
    # the recorded names are then the only ones we are allowed to overwrite.
    adb_run(adb, serial, "shell", f"mkdir -p {shell_quote(device_dir)}")
    marker_payload = {
        "signature": SIGNATURE,
        "manifest_sha256": manifest_sha,
        "file_count": len(names),
        "filenames": names,
        "written_by": "tools/seed_media/seed_media.py",
    }
    write_json(marker_local, marker_payload)
    adb_run(adb, serial, "push", str(marker_local), f"{device_dir}/{MARKER_NAME}")

    print("pushing validated, manifest-listed JPEGs ...")
    for batch in chunks(names, 80):
        locals_ = []
        for name in batch:
            local = files_dir / name
            if not local.is_file():
                raise SystemExit(f"missing generated file listed in manifest: {local}")
            locals_.append(str(local))
        adb_run(adb, serial, "push", *locals_, f"{device_dir}/")

    after = fixture_state(adb, serial, device_dir)
    refuse_unknown(device_dir, after["entries"], names)
    missing = sorted(set(names) - set(after["entries"]))
    if missing:
        raise SystemExit(
            f"incomplete load: {len(missing)} expected JPEGs are missing on the device "
            f"(e.g. {missing[:3]}); re-run the same command to fill them in"
        )
    print(f"device reports all {len(names)} expected JPEGs in {device_dir}")

    if args.scan == "dir":
        adb_run(
            adb, serial, "shell",
            "am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE "
            f"-d file://{shell_quote(device_dir)}",
        )
    elif args.scan == "files":
        for batch in chunks(names, 40):
            script = "; ".join(
                "am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE "
                f"-d file://{shell_quote(f'{device_dir}/{name}')} >/dev/null 2>&1"
                for name in batch
            )
            adb_run(adb, serial, "shell", script + "; echo SCAN_DONE")
        print("scan broadcasts issued for each validated manifest filename")
    elif args.scan != "none":
        raise SystemExit(f"unknown scan mode: {args.scan}")

    write_json(marker_local, marker_payload)  # keep the local marker alongside the manifest
    print(
        "Done. The folder becomes an Album named "
        f"{device_dir.rsplit('/', 1)[-1]}. Android 12+ may ignore scan broadcasts, and "
        "on resume the app only re-queries MediaStore — it does not index unscanned "
        "files. Verify actual indexing on the device using the pending record."
    )
    return 0


# --------------------------------------------------------------------------- #
# measure
# --------------------------------------------------------------------------- #
JANKY_RE = re.compile(r"^\s*Janky frames:\s*(\d+)(?:\s*\(([\d.]+)%\))?\s*$", re.M)
TOTAL_RE = re.compile(r"^\s*Total frames rendered:\s*(\d+)\s*$", re.M)
CAPTURE_HINT = (
    "capture with: adb -s <id> shell dumpsys gfxinfo <pkg> framestats"
)


def parse_gfxinfo(text: str) -> dict:
    """Jank ratio from the gfxinfo *summary* window, never from PROFILEDATA rows.

    Both numbers must come from the same summary: `Janky frames` is the
    numerator and `Total frames rendered` is the denominator. The
    `---PROFILEDATA---` table is a bounded tail of that window and its row
    count (and the `Flags` column) is not an equivalent jank indicator.
    """
    # Android 13 prints an aggregate process summary before individual Window
    # sections. Those windows repeat counters and are not the measurement this
    # command intends to report. Keep summary-only captures supported.
    process_scope = re.split(r"^\s*Window:\s*", text, maxsplit=1, flags=re.M)[0]
    has_window_sections = bool(re.search(r"^\s*Window:\s*", text, re.M))
    scope = process_scope if has_window_sections else text
    janky_matches = JANKY_RE.findall(scope)
    if not janky_matches:
        raise SystemExit(f"gfxinfo summary is missing 'Janky frames'; {CAPTURE_HINT}")
    janky_values = {int(match[0]) for match in janky_matches}
    if len(janky_values) > 1 or len(janky_matches) > 1:
        raise SystemExit(
            "ambiguous gfxinfo summary: found multiple 'Janky frames' lines "
            f"(values {sorted(janky_values)}); capture one window at a time"
        )
    janky = janky_values.pop()

    total_matches = TOTAL_RE.findall(scope)
    if not total_matches:
        raise SystemExit(f"gfxinfo summary is missing 'Total frames rendered'; {CAPTURE_HINT}")
    totals = {int(value) for value in total_matches}
    if len(totals) > 1 or len(total_matches) > 1:
        raise SystemExit(
            f"ambiguous gfxinfo summary: found multiple 'Total frames rendered' "
            f"lines (values {sorted(totals)}); capture one window at a time"
        )
    total = totals.pop()
    if total <= 0:
        raise SystemExit(f"invalid gfxinfo total: 'Total frames rendered' is {total}")
    if janky < 0 or janky > total:
        raise SystemExit(
            f"invalid gfxinfo totals: Janky frames {janky} > Total frames rendered {total}"
        )

    pct_values = {float(match[1]) for match in janky_matches if match[1]}
    if len(pct_values) > 1:
        raise SystemExit(
            f"ambiguous gfxinfo summary: conflicting 'Janky frames' percentages {sorted(pct_values)}"
        )
    reported_pct = pct_values.pop() if pct_values else None
    ratio = janky / total

    check = None
    if reported_pct is not None:
        check = abs(ratio * 100 - reported_pct) <= 0.5
        if not check:
            raise SystemExit(
                f"inconsistent gfxinfo summary: {janky}/{total} = {ratio * 100:.2f}% "
                f"does not agree with reported {reported_pct:.2f}% "
                "(the totals may come from different windows)"
            )

    # Retained for context only: gfxinfo keeps a bounded frame history, so this
    # tail row count is deliberately NOT the ratio's denominator.
    profile_rows = 0
    in_profile = False
    for line in text.splitlines():
        stripped = line.strip()
        if stripped.startswith("---PROFILEDATA---"):
            in_profile = True
            continue
        if in_profile:
            if not stripped:
                continue
            if stripped.startswith("---"):
                in_profile = False
                continue
            if stripped[0].isdigit() and stripped.count(",") >= 5:
                profile_rows += 1

    return {
        "janky_frames_numerator": janky,
        "total_frames_denominator": total,
        "janky_frame_ratio": round(ratio, 4),
        "reported_percentage": reported_pct,
        "cross_check_within_0_5pp": check,
        "profile_rows_in_capture": profile_rows,
        "method": (
            "denominator = 'Total frames rendered' from the same gfxinfo summary "
            "as 'Janky frames' (the numerator); PROFILEDATA row count is only a "
            "bounded tail of that window and Flags is not used as a jank indicator"
        ),
    }


def cmd_measure(args: argparse.Namespace) -> int:
    if args.mode == "parse":
        text = Path(args.input).read_text(encoding="utf-8", errors="replace")
        print(json.dumps(parse_gfxinfo(text), indent=2))
        return 0

    # capture mode: device writes only adb dumps; no app/device content is changed.
    package = validate_package(args.package)
    adb = find_adb(args.adb)
    serial = require_authorized_device(adb, args.serial, args.apply)
    if not args.apply:
        print("DRY RUN: pass --apply --serial <id> to capture a fling run")
        return 0
    if args.serial is None:
        raise SystemExit("capture requires --serial")

    out_dir = Path(args.out).resolve()
    out_dir.mkdir(parents=True, exist_ok=True)
    device = device_info(adb, serial, Path(args.manifest).resolve() if args.manifest else None)
    write_json(out_dir / "device.json", device)

    size_match = re.search(r"(\d+)x(\d+)", device["wm_size"])
    width, height = (int(size_match.group(1)), int(size_match.group(2))) if size_match else (1080, 2400)
    x = width // 2
    y1 = int(height * 0.82)
    y2 = int(height * 0.25)

    adb_run(adb, serial, "shell", f"dumpsys gfxinfo {package} reset")
    for i in range(args.swipes):
        adb_run(
            adb, serial, "shell",
            f"input swipe {x} {y1} {x} {y2} {args.swipe_duration_ms}",
        )
        time.sleep(args.pause_s)
    time.sleep(args.settle_s)
    raw = adb_run(
        adb, serial, "shell", f"dumpsys gfxinfo {package} framestats"
    ).stdout
    capture = out_dir / "gfxinfo.txt"
    capture.write_text(raw, encoding="utf-8")
    result = parse_gfxinfo(raw)
    result["capture"] = str(capture)
    result["swipes"] = args.swipes
    write_json(out_dir / "measure.json", result)
    print(json.dumps(result, indent=2))
    return 0


# --------------------------------------------------------------------------- #
# cli
# --------------------------------------------------------------------------- #
def build_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(description=__doc__)
    subs = parser.add_subparsers(dest="command", required=True)

    gen = subs.add_parser("generate", help="generate JPEGs + manifest")
    gen.add_argument("--out", default=str(DEFAULT_OUT))
    gen.add_argument("--count", type=int, default=3000)
    gen.add_argument("--exact-copies", type=int, default=600)
    gen.add_argument("--near-copies", type=int, default=600)
    gen.add_argument("--seed", type=int, default=20_261_205)
    gen.add_argument("--width", type=int, default=640)
    gen.add_argument("--height", type=int, default=480)
    gen.add_argument("--quality", type=int, default=85)
    gen.set_defaults(func=cmd_generate)

    ver = subs.add_parser("verify", help="verify a generated fixture")
    ver.add_argument("--manifest", default=str(DEFAULT_OUT / "manifest.json"))
    ver.add_argument("--report", help="optional path for the JSON report")
    ver.set_defaults(func=cmd_verify)

    dev = subs.add_parser("device", help="print read-only device/build parameters")
    dev.add_argument("--adb")
    dev.add_argument("--serial")
    dev.add_argument("--manifest")
    dev.set_defaults(func=cmd_device)

    load = subs.add_parser("load", help="push the fixture into a dedicated device folder")
    load.add_argument("--manifest", default=str(DEFAULT_OUT / "manifest.json"))
    load.add_argument("--adb")
    load.add_argument("--serial")
    load.add_argument("--apply", action="store_true", help="actually change the device")
    # --device-dir was removed: writes are confined to SAFE_DEVICE_DIR.
    load.add_argument("--scan", choices=("dir", "files", "none"), default="files")
    load.add_argument("--wipe-fixture", action="store_true", help="delete only our fixture JPEGs")
    load.add_argument("--also-load", action="store_true", help="with --wipe-fixture, reload afterwards")
    load.set_defaults(func=cmd_load)

    measure = subs.add_parser("measure", help="parse gfxinfo or capture a fling run")
    measure.add_argument("--mode", choices=("parse", "capture"), default="parse")
    measure.add_argument("--input", help="gfxinfo text file for --mode parse")
    measure.add_argument("--adb")
    measure.add_argument("--serial")
    measure.add_argument("--apply", action="store_true")
    measure.add_argument("--package", default=DEFAULT_PACKAGE)
    measure.add_argument("--swipes", type=int, default=12)
    measure.add_argument("--swipe-duration-ms", type=int, default=90)
    measure.add_argument("--pause-s", type=float, default=0.2)
    measure.add_argument("--settle-s", type=float, default=1.0)
    measure.add_argument("--out", default=str(REPO_ROOT / "build" / "seed-media-captures"))
    measure.add_argument("--manifest")
    measure.set_defaults(func=cmd_measure)

    return parser


def main() -> int:
    parser = build_parser()
    args = parser.parse_args()
    if args.command == "measure" and args.mode == "parse" and not args.input:
        parser.error("--mode parse requires --input <gfxinfo.txt>")
    return args.func(args)


if __name__ == "__main__":
    raise SystemExit(main())
