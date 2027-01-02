#!/usr/bin/env python3
"""Pack a Wanban mini-app module into a .wba package and refresh index.json.

Implements E-07 §三 / C-01 (source format v2):
  1. assemble the app module (Android library) and take its classes.jar
  2. convert classes.jar -> app.dex with d8
  3. validate manifest + dex (no tv.wanban.sdk classes bundled)
  4. zip manifest.json + app.dex + assets/ -> apps/<id>/<version>.wba
  5. refresh sources/apps/index.json and generate legacy index.json (version/repo/base/proxy/items,
     each item adds file / size / sha256)

Usage:
  python tools/pack.py --app maze --version 0.1.0
  python tools/pack.py --app maze --version 0.1.0 --skip-build --dex path/to/classes.dex
"""
from __future__ import annotations

import argparse
import hashlib
import json
import os
import re
import shutil
import struct
import subprocess
import sys
import zipfile
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from source_catalog import source_path, sync, APP_INDEX
from sdk_artifact import artifact_path, validate_lock

ROOT = Path(__file__).resolve().parent.parent
RAW_BASE_DEFAULT = "https://raw.githubusercontent.com/Qign/wanban-apps/main/"
BASE_DEFAULT = "apps/"
PROXY_DEFAULT = "https://gh-proxy.org/"
SOURCE_VERSION = 2
ID_RE = re.compile(r"^[a-z][a-z0-9-]*(\.[a-z0-9][a-z0-9-]*)+$")
ENTRY_RE = re.compile(r"^[A-Za-z_$][\w$]*(\.[A-Za-z_$][\w$]*)+$")
SDK_PREFIX = "Ltv/wanban/sdk/"

MAX_PACKAGE_BYTES = 8 * 1024 * 1024
MAX_UNPACKED_BYTES = 16 * 1024 * 1024
MAX_PACKAGE_ENTRIES = 512
HOST_SDK_VERSION = 1


def fail(message: str) -> "NoReturn":
    print(f"[pack] ERROR: {message}", file=sys.stderr)
    raise SystemExit(1)


def find_android_sdk() -> Path:
    for candidate in (os.environ.get("ANDROID_HOME"), os.environ.get("ANDROID_SDK_ROOT")):
        if candidate and Path(candidate).is_dir():
            return Path(candidate)
    props = ROOT / "local.properties"
    if props.is_file():
        for line in props.read_text(encoding="utf-8").splitlines():
            if line.startswith("sdk.dir="):
                return Path(line.split("=", 1)[1].replace("\\:", ":").replace("\\\\", "\\"))
    fail("Android SDK not found: set ANDROID_HOME or local.properties sdk.dir")


def find_d8(sdk: Path) -> Path:
    tools = sdk / "build-tools"
    versions = sorted((p for p in tools.iterdir() if p.is_dir()), key=lambda p: p.name)
    for version_dir in reversed(versions):
        for name in ("d8.bat", "d8"):
            candidate = version_dir / name
            if candidate.is_file():
                return candidate
    fail(f"d8 not found under {tools}")


def compile_options(sdk: Path) -> Path:
    platforms = sdk / "platforms"
    versions = sorted(
        (p for p in platforms.iterdir() if p.is_dir() and ".backup" not in p.name),
        key=lambda p: p.name,
    )
    if not versions:
        fail(f"no android platform under {platforms}")
    return versions[-1] / "android.jar"


def gradle_command() -> Path:
    candidate = ROOT / ("gradlew.bat" if os.name == "nt" else "gradlew")
    if not candidate.is_file():
        fail(f"gradle wrapper not found: {candidate}")
    return candidate


def run(cmd: list[str], **kwargs) -> None:
    print("[pack] $", " ".join(str(c) for c in cmd))
    env = os.environ.copy()
    java_home = env.get("JAVA_HOME")
    if java_home:
        env["PATH"] = str(Path(java_home) / "bin") + os.pathsep + env.get("PATH", "")
    result = subprocess.run([str(c) for c in cmd], cwd=str(ROOT), env=env, **kwargs)
    if result.returncode != 0:
        fail(f"command failed ({result.returncode}): {cmd[0]}")


def assemble_dex(app_name: str) -> Path:
    sdk = find_android_sdk()
    run([gradle_command(), f":apps:{app_name}:assembleRelease", ":sdk:assembleRelease",
         ":sdk:verifyPublicApi", f"-PpythonExecutable={sys.executable}", "--console=plain"])
    aar = ROOT / "src/apps" / app_name / "build" / "outputs" / "aar" / f"{app_name}-release.aar"
    if not aar.is_file():
        fail(f"AAR not found: {aar}")
    work = ROOT / "build" / "pack" / app_name
    if work.exists():
        shutil.rmtree(work)
    work.mkdir(parents=True)
    with zipfile.ZipFile(aar) as zf:
        jar = work / "classes.jar"
        jar.write_bytes(zf.read("classes.jar"))
    # Resolve default interface methods against the public SDK without bundling it.
    lock = validate_lock(ROOT)
    sdk_jar = work / "sdk-classpath.jar"
    data = artifact_path(ROOT).read_bytes()
    if hashlib.sha256(data).hexdigest() != lock['artifact_sha256']:
        fail("D8 SDK artifact differs from the release pin")
    sdk_jar.write_bytes(data)
    dex_out = work / "dex"
    dex_out.mkdir()
    run([
        find_d8(sdk), "--release",
        "--lib", compile_options(sdk),
        "--classpath", sdk_jar,
        "--min-api", "26",
        "--output", dex_out,
        jar,
    ])
    dex = dex_out / "classes.dex"
    if not dex.is_file():
        fail(f"d8 produced no classes.dex under {dex_out}")
    return dex


def dex_defined_classes(dex: bytes) -> list[str]:
    """Parse the dex header enough to list class descriptors defined in the file."""
    if len(dex) < 0x70 or dex[:4] != b"dex\n":
        fail("not a dex file")
    string_ids_size, string_ids_off = struct.unpack_from("<II", dex, 0x38)
    type_ids_size, type_ids_off = struct.unpack_from("<II", dex, 0x40)
    class_defs_size, class_defs_off = struct.unpack_from("<II", dex, 0x60)
    if string_ids_off + string_ids_size * 4 > len(dex) or type_ids_off + type_ids_size * 4 > len(dex):
        fail("dex header out of range")

    def read_string(index: int) -> str:
        offset = struct.unpack_from("<I", dex, string_ids_off + index * 4)[0]
        # uleb128 length prefix, then MUTF-8 bytes up to NUL; descriptors are ASCII.
        pos = offset
        while dex[pos] & 0x80:
            pos += 1
        end = dex.index(b"\x00", pos + 1)
        return dex[pos + 1:end].decode("utf-8", "replace")

    descriptors: list[str] = []
    for i in range(class_defs_size):
        class_idx = struct.unpack_from("<I", dex, class_defs_off + i * 32)[0]
        type_idx = struct.unpack_from("<I", dex, type_ids_off + class_idx * 4)[0]
        descriptors.append(read_string(type_idx))
    return descriptors


def load_app_manifest(app_name: str) -> dict:
    path = ROOT / "src/apps" / app_name / "manifest.json"
    if not path.is_file():
        fail(f"manifest not found: {path}")
    data = json.loads(path.read_text(encoding="utf-8"))
    if data.get("version") != SOURCE_VERSION:
        fail(f"manifest version must be {SOURCE_VERSION}")
    items = data.get("items")
    if not isinstance(items, list) or len(items) != 1:
        fail("app manifest must contain exactly one items[] entry")
    return items[0]


def validate_entry(entry: dict, version: str) -> None:
    app_id = entry.get("id", "")
    if not ID_RE.match(app_id):
        fail(f"bad id (C-01 namespaced id required): {app_id!r}")
    for key in ("name", "type", "kind", "version", "entry"):
        if not entry.get(key):
            fail(f"missing required field: {key}")
    if entry["type"] not in ("game", "app"):
        fail(f"bad type: {entry['type']!r}")
    if entry["kind"] != "DEX":
        fail(f"this packer only builds kind=DEX (got {entry['kind']!r})")
    if entry["version"] != version:
        fail(f"manifest version {entry['version']!r} != --version {version!r}")
    if int(entry.get("apiVersion", 1)) > HOST_SDK_VERSION:
        fail(f"apiVersion {entry.get('apiVersion')} exceeds host SDK v{HOST_SDK_VERSION}")
    if not ENTRY_RE.match(entry["entry"]):
        fail(f"bad entry class: {entry['entry']!r}")


def zip_add(zf: zipfile.ZipFile, arcname: str, data: bytes) -> None:
    info = zipfile.ZipInfo(arcname, date_time=(2026, 1, 1, 0, 0, 0))
    info.compress_type = zipfile.ZIP_DEFLATED
    info.external_attr = 0o644 << 16
    zf.writestr(info, data)


def build_wba(app_name: str, entry: dict, dex_path: Path) -> Path:
    dex_bytes = dex_path.read_bytes()
    defined = dex_defined_classes(dex_bytes)
    offending = [d for d in defined if d.startswith(SDK_PREFIX)]
    if offending:
        fail(f"dex bundles SDK classes (compileOnly broken?): {offending}")
    if not any(d == "L" + entry["entry"].replace(".", "/") + ";" for d in defined):
        fail(f"entry class {entry['entry']} not found in dex: {defined}")

    package_manifest = json.dumps(
        {"version": SOURCE_VERSION, "items": [entry]}, ensure_ascii=False, indent=2
    ) + "\n"

    out = ROOT / "apps" / entry["id"] / f"{entry['version']}.wba"
    if out.exists():
        fail(f"published version already exists, refusing to overwrite: {out}")
    out.parent.mkdir(parents=True, exist_ok=True)
    tmp = out.with_suffix(".wba.tmp")
    with zipfile.ZipFile(tmp, "w", zipfile.ZIP_DEFLATED) as zf:
        zip_add(zf, "manifest.json", package_manifest.encode("utf-8"))
        zip_add(zf, "app.dex", dex_bytes)
        assets = ROOT / "src/apps" / app_name / "src" / "main" / "assets"
        if assets.is_dir():
            for file in sorted(p for p in assets.rglob("*") if p.is_file()):
                zip_add(zf, "assets/" + file.relative_to(assets).as_posix(), file.read_bytes())
    with zipfile.ZipFile(tmp, "r") as zf:
        files = zf.infolist()
        over_budget = len(files) > MAX_PACKAGE_ENTRIES or sum(f.file_size for f in files) > MAX_UNPACKED_BYTES
    if over_budget:
        tmp.unlink()
        fail("package exceeds entry or unpacked-size budget")
    if tmp.stat().st_size > MAX_PACKAGE_BYTES:
        tmp.unlink()
        fail(f"package exceeds {MAX_PACKAGE_BYTES} bytes")
    tmp.replace(out)
    return out


def load_items(index_path: Path, legacy_path: Path) -> list[dict]:
    """Read existing items; migrate a legacy manifest.json (apps[]) if present."""
    if index_path.is_file():
        data = json.loads(index_path.read_text(encoding="utf-8"))
        return [i for i in data.get("items", []) if isinstance(i, dict)]
    if legacy_path.is_file():
        legacy = json.loads(legacy_path.read_text(encoding="utf-8"))
        rows = []
        for app in legacy.get("apps", []):
            row = dict(app)
            row.pop("url", None)
            rows.append(row)
        return rows
    return []


def update_index(entry: dict, wba: Path, raw_base: str, base: str, proxy: str) -> Path:
    index_path = source_path(ROOT, "index.json")
    if not index_path.exists() and (ROOT / "index.json").exists():
        fail("Missing sources/apps/index.json; finish source migration before packing")
    if index_path.exists() and (ROOT / "index.json").exists() and sync(ROOT, only=[APP_INDEX], check=True):
        fail("Catalog outlets differ; edit sources/apps/index.json and run tools/source_catalog.py")
    index_path.parent.mkdir(parents=True, exist_ok=True)
    legacy_path = ROOT / "manifest.json"
    data = wba.read_bytes()
    file_rel = wba.relative_to(ROOT / base.strip("/")).as_posix()
    row = dict(entry)
    row.pop("url", None)
    row["file"] = file_rel
    row["size"] = len(data)
    row["sha256"] = hashlib.sha256(data).hexdigest()
    items = [i for i in load_items(index_path, legacy_path) if i.get("id") != entry["id"]]
    for old in items:
        old.pop("url", None)
    items.append(row)
    items.sort(key=lambda a: a.get("id", ""))
    index = {
        "version": SOURCE_VERSION,
        "repo": raw_base.rstrip("/") + "/",
        "base": base,
        "proxy": proxy,
        "items": items,
    }
    index_path.write_text(json.dumps(index, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    sync(ROOT, only=[APP_INDEX])
    return index_path


def main() -> None:
    parser = argparse.ArgumentParser(description="Build and pack a Wanban mini-app (.wba)")
    parser.add_argument("--app", required=True, help="module name under src/apps/ (e.g. maze)")
    parser.add_argument("--version", required=True, help="must match src/apps/<app>/manifest.json version")
    parser.add_argument("--dex", help="use an existing classes.dex instead of building")
    parser.add_argument("--skip-build", action="store_true", help="skip gradle assemble (requires --dex)")
    parser.add_argument("--raw-base", default=RAW_BASE_DEFAULT, help="raw URL prefix written to index.json repo")
    parser.add_argument("--base", default=BASE_DEFAULT, help="sub directory holding packages (index.json base)")
    parser.add_argument("--proxy", default=PROXY_DEFAULT, help="accelerator prefix written to index.json")
    args = parser.parse_args()

    entry = load_app_manifest(args.app)
    validate_entry(entry, args.version)

    if args.dex:
        dex_path = Path(args.dex).resolve()
        if not dex_path.is_file():
            fail(f"dex not found: {dex_path}")
    elif args.skip_build:
        fail("--skip-build requires --dex")
    else:
        dex_path = assemble_dex(args.app)

    wba = build_wba(args.app, entry, dex_path)
    index_path = update_index(entry, wba, args.raw_base, args.base, args.proxy)
    print(f"[pack] package : {wba.relative_to(ROOT)} ({wba.stat().st_size} bytes)")
    print(f"[pack] sha256  : {hashlib.sha256(wba.read_bytes()).hexdigest()}")
    print(f"[pack] index   : {index_path.relative_to(ROOT)}")


if __name__ == "__main__":
    main()
