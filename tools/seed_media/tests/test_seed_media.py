"""Host-only regression tests for ticket 05's fixture tool.

No real device is touched: ADB is faked at the ``adb_run`` seam and every
command/push is recorded so the safety invariants can be asserted directly.
"""

from __future__ import annotations

import json
import shlex
import sys
from pathlib import Path

import pytest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import seed_media as sm  # noqa: E402


class Result:
    def __init__(self, returncode: int = 0, stdout: str = "", stderr: str = ""):
        self.returncode = returncode
        self.stdout = stdout
        self.stderr = stderr


class FakeAdb:
    """In-memory device: records every command and models only what load uses."""

    def __init__(self, entries=(), marker=None, serial: str = "fake-serial"):
        self.serial = serial
        self.dir_exists = True
        self.files: set[str] = set(entries)
        self.marker = json.loads(json.dumps(marker)) if marker is not None else None
        if self.marker is not None:
            self.files.add(sm.MARKER_NAME)
        self.commands: list[tuple[str, ...]] = []
        self.pushes: list[str] = []
        self.removals: list[str] = []
        self.broadcasts: list[str] = []

    def run(self, _adb, _serial, *args, check: bool = True):
        self.commands.append(args)
        if args == ("devices",):
            return Result(stdout=f"List of devices attached\n{self.serial}\tdevice\n")
        if args[0] == "push":
            return self._push(args[1:])
        if args[0] == "shell":
            return self._shell(args[1])
        raise AssertionError(f"unexpected adb invocation: {args}")

    def _shlex(self, command: str) -> list[str]:
        parts = shlex.split(command)
        assert "*" not in parts, f"wildcard in shell command: {command}"
        return parts

    def _assert_dir(self, value: str) -> None:
        assert value == sm.SAFE_DEVICE_DIR, f"write escaped the safe folder: {value}"

    def _shell(self, command: str) -> Result:
        parts = self._shlex(command)
        if parts[:2] == ["test", "-d"]:
            self._assert_dir(parts[2])
            return Result(0 if self.dir_exists else 1)
        if parts[:2] == ["ls", "-1a"]:
            self._assert_dir(parts[2])
            names = [".", "..", *sorted(self.files)]
            return Result(stdout="\n".join(names) + "\n")
        if parts[0] == "cat":
            assert parts[1] == f"{sm.SAFE_DEVICE_DIR}/{sm.MARKER_NAME}"
            if self.marker is None:
                return Result(1, stderr="No such file or directory")
            return Result(stdout=json.dumps(self.marker))
        if parts[:2] == ["mkdir", "-p"]:
            self._assert_dir(parts[2])
            self.dir_exists = True
            return Result()
        if parts[0] == "rm":
            assert parts[1] == "-f"
            for path in parts[2:]:
                assert path.startswith(f"{sm.SAFE_DEVICE_DIR}/")
                name = path.rsplit("/", 1)[1]
                assert sm.FILENAME_RE.fullmatch(name), f"rm of unrecorded name: {name}"
                self.files.discard(name)
                self.removals.append(name)
            return Result()
        if parts[:2] == ["am", "broadcast"]:
            self.broadcasts.append(command)
            return Result(stdout="Broadcast completed: result=0\n")
        raise AssertionError(f"unexpected shell command: {command}")

    def _push(self, args: tuple[str, ...]) -> Result:
        locals_, remote = args[:-1], args[-1]
        assert remote in (f"{sm.SAFE_DEVICE_DIR}/", f"{sm.SAFE_DEVICE_DIR}/{sm.MARKER_NAME}"), (
            f"push escaped the safe folder: {remote}"
        )
        assert locals_, "empty push"
        for local in locals_:
            name = Path(local).name
            assert sm.FILENAME_RE.fullmatch(name) or name == sm.MARKER_NAME, (
                f"bulk/untracked push of {local!r}"
            )
            self.pushes.append(name)
            self.files.add(name)
            if name == sm.MARKER_NAME:
                self.marker = json.loads(Path(local).read_text(encoding="utf-8"))
        return Result()


@pytest.fixture()
def small_fixture(tmp_path):
    out = tmp_path / "fixture"
    args = sm.build_parser().parse_args([
        "generate",
        "--out", str(out),
        "--count", "6",
        "--exact-copies", "2",
        "--near-copies", "2",
        "--width", "64",
        "--height", "48",
        "--quality", "80",
    ])
    assert sm.cmd_generate(args) == 0
    return out


def manifest_names(manifest_path: Path) -> list[str]:
    payload = json.loads(manifest_path.read_text(encoding="utf-8"))
    return [entry["name"] for entry in payload["entries"]]


def load_args(manifest_path: Path, *extra: str):
    return sm.build_parser().parse_args([
        "load",
        "--manifest", str(manifest_path),
        "--apply",
        "--serial", "fake-serial",
        "--scan", "none",
        *extra,
    ])


@pytest.fixture()
def fake_adb(monkeypatch):
    def install(fake: FakeAdb) -> FakeAdb:
        monkeypatch.setattr(sm, "adb_run", fake.run)
        monkeypatch.setattr(sm, "find_adb", lambda _explicit: "fake-adb")
        return fake

    return install


# --------------------------------------------------------------------------- #
# performance parsing
# --------------------------------------------------------------------------- #
def gfxinfo_text(total=4800, janky=240, percent="5.00", rows=120):
    lines = [
        "Applications: Graphics info",
        f"  Total frames rendered: {total}",
        f"  Janky frames: {janky} ({percent}%)",
        "  Number of High Input Latency: 0",
        "---PROFILEDATA---",
        "Flags,IntendedVsync,Vsync,OldestInputEvent,NewestInputEvent,HandleInputStart,"
        "AnimationStart,PerformTraversalsStart,DrawStart,SyncQueued,SyncStart,"
        "IssueDrawCommandsStart,SwapBuffers,FrameCompleted,DequeueBufferDuration,QueueBufferDuration",
    ]
    for i in range(rows):
        # Flags here deliberately disagree with the summary ratio: Flags is not
        # an equivalent jank indicator and the table is only a bounded tail.
        flag = 1 if i % 3 == 0 else 0
        lines.append(f"{flag},{1000000 + i},1000002,0,0,1,2,3,4,5,6,7,8,9,0,0")
    lines.append("---PROFILEDATA END---")
    return "\n".join(lines) + "\n"


def test_jank_ratio_uses_summary_totals_not_profile_rows():
    result = sm.parse_gfxinfo(gfxinfo_text())
    assert result["janky_frames_numerator"] == 240
    assert result["total_frames_denominator"] == 4800
    assert result["janky_frame_ratio"] == 0.05
    assert result["profile_rows_in_capture"] == 120  # bounded tail, not the denominator
    assert result["cross_check_within_0_5pp"] is True


def test_android_process_summary_takes_precedence_over_window_counters():
    capture = Path(__file__).resolve().parents[3] / "build" / "seed-media-captures" / "baseline" / "gfxinfo.txt"
    result = sm.parse_gfxinfo(capture.read_text(encoding="utf-8"))
    assert result["janky_frames_numerator"] == 8
    assert result["total_frames_denominator"] == 385
    assert result["janky_frame_ratio"] == 0.0208


def test_battery_temperature_parses_android_dumpsys_label(monkeypatch):
    class Fake:
        def __call__(self, _adb, _serial, *args, **kwargs):
            if args[:2] == ("shell", "wm size"):
                return Result(stdout="Physical size: 1080x2400")
            if args[:2] == ("shell", "wm density"):
                return Result(stdout="Physical density: 480")
            if args[:2] == ("shell", "dumpsys battery"):
                return Result(stdout="Current Battery Service state:\n  AC powered: true\n  temperature: 290\n")
            if args[:2] == ("version",):
                return Result(stdout="Android Debug Bridge version 1.0.41\n")
            if args[:2] == ("shell", "getprop"):
                return Result(stdout="test")
            raise AssertionError(args)

    monkeypatch.setattr(sm, "adb_run", Fake())
    assert sm.device_info("adb", "serial", None)["battery_temperature_tenths_c"] == 290


@pytest.mark.parametrize(
    ("text", "expected"),
    [
        (gfxinfo_text().replace("  Total frames rendered: 4800\n", ""), "Total frames rendered"),
        (gfxinfo_text().replace("  Janky frames: 240 (5.00%)\n", ""), "Janky frames"),
        (gfxinfo_text() + "  Total frames rendered: 5000\n", "ambiguous"),
        (gfxinfo_text(total=0, percent="0.00"), "invalid"),
        (gfxinfo_text(janky=5000, percent="104.17"), "invalid"),
        (gfxinfo_text(percent="8.00"), "inconsistent"),
    ],
)
def test_bad_gfxinfo_totals_fail_clearly(text, expected):
    with pytest.raises(SystemExit) as exc:
        sm.parse_gfxinfo(text)
    assert expected in str(exc.value)


def test_flags_without_summary_totals_is_not_a_fallback():
    # A capture with only a PROFILEDATA table must fail, even with many Flags=1 rows.
    text = gfxinfo_text().replace("  Total frames rendered: 4800\n", "")
    text = text.replace("  Janky frames: 240 (5.00%)\n", "")
    with pytest.raises(SystemExit, match="missing 'Janky frames'"):
        sm.parse_gfxinfo(text)


# --------------------------------------------------------------------------- #
# device safety
# --------------------------------------------------------------------------- #
def test_load_pushes_only_validated_manifest_files(small_fixture, fake_adb):
    fake = fake_adb(FakeAdb())
    names = manifest_names(small_fixture / "manifest.json")
    assert sm.cmd_load(load_args(small_fixture / "manifest.json")) == 0
    assert set(fake.pushes) == set(names) | {sm.MARKER_NAME}
    assert not any(name.endswith("/.") or name == "." for name in fake.pushes)
    assert fake.removals == [] and fake.broadcasts == []
    marker = json.loads((small_fixture / sm.MARKER_NAME).read_text(encoding="utf-8"))
    assert marker["filenames"] == names
    assert all(command[0] != "rm" for command in fake.commands)


def test_load_refuses_unmarked_entries(small_fixture, fake_adb):
    fake = fake_adb(FakeAdb(entries=["stray.jpg"]))
    with pytest.raises(SystemExit, match="unmarked"):
        sm.cmd_load(load_args(small_fixture / "manifest.json"))
    assert fake.pushes == []


def test_load_refuses_foreign_marker(small_fixture, fake_adb):
    fake = fake_adb(FakeAdb(marker={"signature": "someone-else/1"}))
    with pytest.raises(SystemExit, match="different tool"):
        sm.cmd_load(load_args(small_fixture / "manifest.json"))
    assert fake.pushes == []


def test_load_refuses_unknown_entry_inside_marked_folder(small_fixture, fake_adb):
    names = manifest_names(small_fixture / "manifest.json")
    marker = {"signature": sm.SIGNATURE, "filenames": names, "manifest_sha256": "x"}
    fake = fake_adb(FakeAdb(entries=names[:2] + ["unknown.jpg"], marker=marker))
    with pytest.raises(SystemExit, match="unknown"):
        sm.cmd_load(load_args(small_fixture / "manifest.json"))
    assert fake.pushes == [] and fake.removals == []


def test_load_resumes_incomplete_prior_load(small_fixture, fake_adb):
    names = manifest_names(small_fixture / "manifest.json")
    marker = {"signature": sm.SIGNATURE, "filenames": names,
              "manifest_sha256": sm.sha256_file(small_fixture / "manifest.json")}
    fake = fake_adb(FakeAdb(entries=names[:2], marker=marker))
    assert sm.cmd_load(load_args(small_fixture / "manifest.json")) == 0
    assert set(names).issubset(fake.files)


def test_different_manifest_requires_explicit_wipe(small_fixture, tmp_path, fake_adb):
    names = manifest_names(small_fixture / "manifest.json")
    marker = {"signature": sm.SIGNATURE, "filenames": names, "manifest_sha256": "old-manifest"}
    fake = fake_adb(FakeAdb(entries=names, marker=marker))
    with pytest.raises(SystemExit, match="different manifest"):
        sm.cmd_load(load_args(small_fixture / "manifest.json"))
    assert fake.pushes == [] and fake.removals == []

    # --wipe-fixture deletes only the recorded filenames, then reloads.
    assert sm.cmd_load(load_args(small_fixture / "manifest.json", "--wipe-fixture", "--also-load")) == 0
    assert fake.removals == sorted(names)
    assert set(fake.pushes) == set(names) | {sm.MARKER_NAME}


def test_wipe_refuses_unknown_content(small_fixture, fake_adb):
    names = manifest_names(small_fixture / "manifest.json")
    marker = {"signature": sm.SIGNATURE, "filenames": names}
    fake = fake_adb(FakeAdb(entries=names + ["keepsake.jpg"], marker=marker))
    with pytest.raises(SystemExit, match="unknown"):
        sm.cmd_load(load_args(small_fixture / "manifest.json", "--wipe-fixture"))
    assert fake.removals == []


def test_scan_uses_explicit_manifest_names(small_fixture, fake_adb):
    fake = fake_adb(FakeAdb())
    args = sm.build_parser().parse_args([
        "load", "--manifest", str(small_fixture / "manifest.json"),
        "--apply", "--serial", "fake-serial", "--scan", "files",
    ])
    assert sm.cmd_load(args) == 0
    names = manifest_names(small_fixture / "manifest.json")
    assert fake.broadcasts
    assert all(name in " ".join(fake.broadcasts) for name in names)
    assert not any("*.jpg" in command for command in fake.broadcasts)


def test_dry_run_never_looks_for_adb(small_fixture, monkeypatch):
    def forbidden(_explicit):
        raise AssertionError("dry run must not touch adb")

    monkeypatch.setattr(sm, "find_adb", forbidden)
    args = sm.build_parser().parse_args([
        "load", "--manifest", str(small_fixture / "manifest.json"), "--wipe-fixture",
    ])
    assert sm.cmd_load(args) == 0


def test_unsafe_inputs_rejected_before_adb(monkeypatch):
    def forbidden(_explicit):
        raise AssertionError("unsafe input must be rejected before adb")

    monkeypatch.setattr(sm, "find_adb", forbidden)
    args = sm.build_parser().parse_args([
        "measure", "--mode", "capture", "--apply", "--serial", "fake-serial",
        "--package", "com.evil; rm -rf /",
    ])
    with pytest.raises(SystemExit, match="unsafe package name"):
        sm.cmd_measure(args)


@pytest.mark.parametrize(
    "value",
    ["/sdcard/Download/other", "/sdcard/Pictures/../../secret", "/sdcard/Pictures/x; rm", ""],
)
def test_device_dir_validation(value):
    with pytest.raises(SystemExit, match="unsafe device directory"):
        sm.validate_device_dir(value)


@pytest.mark.parametrize(
    "value",
    [["../evil.jpg"], ["src_00000.jpg", "src_00000.jpg"], ["files/.jpg"], ["src_00000.JPG"]],
)
def test_filename_validation(value):
    with pytest.raises(SystemExit, match="rejected"):
        sm.validate_filenames(value)


# --------------------------------------------------------------------------- #
# local generation ownership
# --------------------------------------------------------------------------- #
def test_generate_is_idempotent_and_refuses_unowned_files(small_fixture):
    manifest = small_fixture / "manifest.json"
    first_sha = sm.sha256_file(manifest)
    args = sm.build_parser().parse_args([
        "generate", "--out", str(small_fixture),
        "--count", "6", "--exact-copies", "2", "--near-copies", "2",
        "--width", "64", "--height", "48", "--quality", "80",
    ])
    assert sm.cmd_generate(args) == 0
    assert sm.sha256_file(manifest) == first_sha

    stray = small_fixture / "files" / "stray.jpg"
    stray.write_bytes(b"not ours")
    with pytest.raises(SystemExit, match="unowned"):
        sm.cmd_generate(args)
    assert stray.is_file()  # never deleted

    stray.unlink()
    owned = small_fixture / "files" / "src_00000.jpg"
    owned.write_bytes(b"tampered")
    with pytest.raises(SystemExit, match="modified"):
        sm.cmd_generate(args)
    assert owned.read_bytes() == b"tampered"  # left untouched, not overwritten


@pytest.mark.parametrize(
    ("filename", "contents"),
    [
        ("manifest.json", '{"owner":"someone-else"}'),
        (sm.LOCAL_MARKER_NAME, '{"signature":"someone-else/1"}'),
    ],
)
def test_generate_refuses_unowned_metadata_targets(tmp_path, filename, contents):
    out = tmp_path / "fixture"
    out.mkdir()
    target = out / filename
    target.write_text(contents, encoding="utf-8")
    args = sm.build_parser().parse_args([
        "generate", "--out", str(out), "--count", "1",
        "--exact-copies", "0", "--near-copies", "0",
        "--width", "64", "--height", "48",
    ])
    with pytest.raises(SystemExit, match="unowned metadata"):
        sm.cmd_generate(args)
    assert target.read_text(encoding="utf-8") == contents
    assert not (out / "files").exists()
