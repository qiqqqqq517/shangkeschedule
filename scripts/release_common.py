#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""发版流程公共基础设施：路径探测、版本号读写、CHANGELOG 抽取与 APK 校验。

所有发版相关脚本统一复用本模块，避免在多个脚本里硬编码盘符、JBR/SDK 路径或重复实现校验逻辑。
"""
from __future__ import annotations

import hashlib
import io
import os
import re
import shutil
import subprocess
import sys
from dataclasses import asdict, dataclass, field
from pathlib import Path
from typing import Iterable

REPO_ROOT = Path(__file__).resolve().parents[1]
BUILD_GRADLE = REPO_ROOT / "androidApp" / "build.gradle.kts"
CHANGELOG_MD = REPO_ROOT / "CHANGELOG.md"
README_MD = REPO_ROOT / "README.md"
WEBSITE_DIR = REPO_ROOT / "website"
SITE_JS = WEBSITE_DIR / "assets" / "js" / "site.js"
VERSION_JSON = WEBSITE_DIR / "version.json"
DEFAULT_RELEASE_APK_DIR = REPO_ROOT / "androidApp" / "build" / "outputs" / "apk" / "release"

EXPECTED_ABIS: tuple[str, ...] = ("arm64-v8a", "armeabi-v7a", "x86_64")
PROD_CERT_SHA256 = "4ae49d8c97d881c7c249115b833f932c70f9b429624e88e68807e8fc2232475f"
GITHUB_REPO = "qiqqqqq517/shangkeschedule"


def configure_utf8_stdio() -> None:
    """在 Windows GBK 控制台下将 stdout/stderr 各自重绑为 UTF-8，避免假失败。"""
    if sys.stdout.encoding and sys.stdout.encoding.lower() not in ("utf-8", "utf8"):
        if hasattr(sys.stdout, "reconfigure"):
            sys.stdout.reconfigure(encoding="utf-8", errors="replace")
        else:
            sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding="utf-8", errors="replace")
    if sys.stderr.encoding and sys.stderr.encoding.lower() not in ("utf-8", "utf8"):
        if hasattr(sys.stderr, "reconfigure"):
            sys.stderr.reconfigure(encoding="utf-8", errors="replace")
        else:
            sys.stderr = io.TextIOWrapper(sys.stderr.buffer, encoding="utf-8", errors="replace")


def resolve_archive_dir(repo_root: Path = REPO_ROOT) -> Path:
    """解析仓库外 arm64 正式包归档目录。

    优先级：
    1. 环境变量 SHANGKE_RELEASE_ARCHIVE_DIR
    2. 规范路径 <workspace>/releases/arm64（若目录或其父目录 releases/ 存在）
    3. 历史路径 <workspace>/正式版-arm64（仅当新路径不存在且旧路径存在时兼容回退）
    4. 默认返回规范路径 <workspace>/releases/arm64
    """
    env_dir = os.environ.get("SHANGKE_RELEASE_ARCHIVE_DIR", "").strip()
    if env_dir:
        return Path(env_dir).expanduser().resolve()
    workspace = repo_root.resolve().parent
    modern = workspace / "releases" / "arm64"
    legacy = workspace / "正式版-arm64"
    if modern.is_dir() or (workspace / "releases").is_dir():
        return modern
    if legacy.is_dir():
        return legacy
    return modern


def _has_java_bin(path: Path) -> bool:
    exe = "java.exe" if os.name == "nt" else "java"
    return (path / "bin" / exe).is_file()


def find_java_home(repo_root: Path = REPO_ROOT) -> Path | None:
    """按环境变量与本机常见路径探测可用的 JDK / JBR。"""
    workspace = repo_root.resolve().parent
    candidates: list[Path] = []
    for env_key in ("SHANGKE_JAVA_HOME", "JAVA_HOME"):
        val = os.environ.get(env_key, "").strip()
        if val:
            candidates.append(Path(val))
    candidates.extend([
        Path(r"C:\Program Files\Android\Android Studio\jbr"),
        Path(r"D:\Android\Android Studio\jbr"),
        workspace / ".build" / "jdk",
    ])
    seen: set[str] = set()
    for cand in candidates:
        key = str(cand).lower()
        if key in seen:
            continue
        seen.add(key)
        if _has_java_bin(cand):
            return cand
    return None


def _parse_local_properties_sdk(repo_root: Path) -> Path | None:
    lp = repo_root / "local.properties"
    if not lp.is_file():
        return None
    for line in lp.read_text(encoding="utf-8", errors="replace").splitlines():
        line = line.strip()
        if not line or line.startswith("#") or not line.startswith("sdk.dir"):
            continue
        _, _, raw = line.partition("=")
        raw = raw.strip().replace(r"\:", ":").replace(r"\\", "\\")
        if raw:
            return Path(raw)
    return None


def find_android_sdk(repo_root: Path = REPO_ROOT) -> Path | None:
    """探测 Android SDK 根目录。"""
    workspace = repo_root.resolve().parent
    candidates: list[Path] = []
    for env_key in ("ANDROID_HOME", "ANDROID_SDK_ROOT"):
        val = os.environ.get(env_key, "").strip()
        if val:
            candidates.append(Path(val))
    local_sdk = _parse_local_properties_sdk(repo_root)
    if local_sdk is not None:
        candidates.append(local_sdk)
    candidates.extend([
        Path(r"D:\Android\SDK"),
        Path(r"D:\Android\Sdk"),
        workspace / ".build" / "android-sdk",
    ])
    local_app = os.environ.get("LOCALAPPDATA", "").strip()
    if local_app:
        candidates.append(Path(local_app) / "Android" / "Sdk")
    for cand in candidates:
        if cand.is_dir() and (cand / "build-tools").is_dir():
            return cand
    return None


def _version_sort_key(name: str) -> tuple[int, ...]:
    nums = [int(x) for x in re.findall(r"\d+", name)]
    return tuple(nums) if nums else (0,)


def find_build_tool(tool_name: str, repo_root: Path = REPO_ROOT) -> Path | None:
    """在 Android SDK build-tools 中按版本降序查找工具（如 aapt2 / apksigner）。"""
    sdk = find_android_sdk(repo_root)
    names = [tool_name]
    if os.name == "nt":
        if not tool_name.lower().endswith((".exe", ".bat", ".cmd")):
            names = [f"{tool_name}.exe", f"{tool_name}.bat", f"{tool_name}.cmd", tool_name]
    if sdk is not None:
        bt_root = sdk / "build-tools"
        if bt_root.is_dir():
            dirs = sorted(
                (p for p in bt_root.iterdir() if p.is_dir()),
                key=lambda p: _version_sort_key(p.name),
                reverse=True,
            )
            for ver_dir in dirs:
                for cand_name in names:
                    cand = ver_dir / cand_name
                    if cand.is_file():
                        return cand
    for cand_name in names:
        hit = shutil.which(cand_name)
        if hit and not hit.lower().endswith(".ps1"):
            return Path(hit)
    return None


def find_executable(candidates: Iterable[str]) -> str | None:
    """跨平台查找可直接由 subprocess 执行的可执行文件（Windows 跳过 .ps1）。"""
    for name in candidates:
        hit = shutil.which(name)
        if hit:
            if os.name == "nt" and hit.lower().endswith(".ps1"):
                stem = Path(hit).with_suffix("")
                for ext in (".cmd", ".exe", ".bat"):
                    alt = Path(str(stem) + ext)
                    if alt.is_file():
                        return str(alt)
                continue
            return hit
    return None


def find_wrangler_command() -> list[str] | None:
    """返回可直接调用 wrangler 的 argv 前缀（优先 wrangler，其次 npx.cmd --yes wrangler）。"""
    wrangler = find_executable(["wrangler.cmd", "wrangler.exe", "wrangler"] if os.name == "nt" else ["wrangler"])
    if wrangler:
        return [wrangler]
    npx = find_executable(["npx.cmd", "npx.exe", "npx"] if os.name == "nt" else ["npx"])
    if npx:
        return [npx, "--yes", "wrangler"]
    return None


def read_gradle_version(gradle_path: Path = BUILD_GRADLE) -> tuple[str, int]:
    """从 androidApp/build.gradle.kts 读取 (versionName, versionCode)。"""
    text = gradle_path.read_text(encoding="utf-8")
    m_code = re.search(r"^\s*versionCode\s*=\s*(\d+)\s*$", text, re.M)
    m_name = re.search(r'^\s*versionName\s*=\s*"(\d+\.\d+\.\d+)"\s*$', text, re.M)
    if not m_code or not m_name:
        raise ValueError(f"无法从 {gradle_path} 解析 versionCode / versionName")
    return m_name.group(1), int(m_code.group(1))


def bump_semver(version_name: str, version_code: int, kind: str) -> tuple[str, int]:
    """按语义化版本递增 versionName，并无条件 versionCode + 1。"""
    if not re.fullmatch(r"\d+\.\d+\.\d+", version_name):
        raise ValueError(f"非法版本号：{version_name}")
    major, minor, patch = (int(x) for x in version_name.split("."))
    if kind == "major":
        major, minor, patch = major + 1, 0, 0
    elif kind == "minor":
        minor, patch = minor + 1, 0
    elif kind == "patch":
        patch += 1
    else:
        raise ValueError(f"不支持的 bump 类型：{kind}")
    return f"{major}.{minor}.{patch}", version_code + 1


def write_gradle_version(version_name: str, version_code: int, gradle_path: Path = BUILD_GRADLE) -> None:
    """将新版本号写回 androidApp/build.gradle.kts（保留原有换行符）。"""
    orig = gradle_path.read_bytes().decode("utf-8")
    updated, c1 = re.subn(r"(^\s*versionCode\s*=\s*)\d+", rf"\g<1>{version_code}", orig, count=1, flags=re.M)
    updated, c2 = re.subn(r'(^\s*versionName\s*=\s*")[^"]+(")', rf"\g<1>{version_name}\g<2>", updated, count=1, flags=re.M)
    if c1 != 1 or c2 != 1:
        raise ValueError(f"写入版本号失败，未唯一匹配 versionCode/versionName：{gradle_path}")
    gradle_path.write_text(updated, encoding="utf-8", newline="")


def extract_changelog_section(changelog_text: str, version: str) -> str:
    """按严格 UTF-8 抽取 CHANGELOG.md 中对应 vX.Y.Z 的完整段落。"""
    ver = version[1:] if version.startswith("v") else version
    pattern = re.compile(rf"(?ms)^### v{re.escape(ver)}\s*[（(].*?(?=^### |\Z)")
    match = pattern.search(changelog_text)
    return match.group(0).rstrip("\r\n") if match else ""


def sha256_file(path: Path) -> str:
    """流式计算文件 SHA-256 十六进制小写摘要。"""
    digest = hashlib.sha256()
    with path.open("rb") as fh:
        for chunk in iter(lambda: fh.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


@dataclass
class ApkCheckResult:
    path: str
    name: str
    size: int
    sha256: str
    filename_abi: str | None = None
    version_name: str | None = None
    version_code: int | None = None
    native_codes: list[str] = field(default_factory=list)
    v2_verified: bool = False
    cert_sha256: str | None = None
    errors: list[str] = field(default_factory=list)

    @property
    def ok(self) -> bool:
        return not self.errors

    def to_dict(self) -> dict:
        data = asdict(self)
        data["ok"] = self.ok
        return data


def _run_tool(cmd: list[str], timeout: int = 120) -> subprocess.CompletedProcess[str]:
    return subprocess.run(
        cmd,
        capture_output=True,
        text=True,
        encoding="utf-8",
        errors="replace",
        timeout=timeout,
    )


def verify_single_apk(
    apk_path: Path,
    expected_version: str,
    expected_code: int,
    aapt2: Path | str,
    apksigner: Path | str,
    expected_cert: str = PROD_CERT_SHA256,
    expected_abis: tuple[str, ...] = EXPECTED_ABIS,
) -> ApkCheckResult:
    """逐项核验单个正式 APK：命名、badging 版本/单 ABI、V2 签名与证书 SHA-256。"""
    apk = apk_path.resolve()
    result = ApkCheckResult(
        path=str(apk),
        name=apk.name,
        size=apk.stat().st_size,
        sha256=sha256_file(apk),
    )

    m_name = re.fullmatch(
        rf"shangke-v{re.escape(expected_version)}-([a-z0-9_-]+)-release\.apk",
        apk.name,
    )
    if not m_name:
        result.errors.append(f"文件名不符合 shangke-v{expected_version}-<abi>-release.apk 规范：{apk.name}")
    else:
        result.filename_abi = m_name.group(1)
        if result.filename_abi not in expected_abis:
            result.errors.append(f"文件名 ABI 不在允许集合内：{result.filename_abi}")

    badging = _run_tool([str(aapt2), "dump", "badging", str(apk)])
    if badging.returncode != 0:
        result.errors.append(f"aapt2 dump badging 失败（rc={badging.returncode}）")
    else:
        out = badging.stdout
        m_vc = re.search(r"versionCode='(\d+)'", out)
        m_vn = re.search(r"versionName='([^']+)'", out)
        if m_vc:
            result.version_code = int(m_vc.group(1))
        if m_vn:
            result.version_name = m_vn.group(1)
        if result.version_code != expected_code:
            result.errors.append(f"versionCode 不一致：实际={result.version_code}，期望={expected_code}")
        if result.version_name != expected_version:
            result.errors.append(f"versionName 不一致：实际={result.version_name}，期望={expected_version}")

        abis: list[str] = []
        for match in re.finditer(r"^native-code:\s*(.+)$", out, re.M):
            abis.extend(re.findall(r"'([^']+)'", match.group(1)))
        result.native_codes = abis
        if len(abis) != 1:
            result.errors.append(f"native-code 数量不是 1：{abis}")
        elif result.filename_abi and abis[0] != result.filename_abi:
            result.errors.append(f"native-code 与文件名不匹配：badging={abis[0]}，文件名={result.filename_abi}")
        elif abis[0] not in expected_abis:
            result.errors.append(f"native-code 不在预期 ABI 列表：{abis[0]}")

    sign = _run_tool([str(apksigner), "verify", "--verbose", "--print-certs", str(apk)])
    combined = f"{sign.stdout}\n{sign.stderr}"
    if sign.returncode != 0:
        result.errors.append(f"apksigner verify 失败（rc={sign.returncode}）")
    if re.search(r"Verified using v2 scheme \(APK Signature Scheme v2\):\s*true", combined, re.I):
        result.v2_verified = True
    else:
        result.errors.append("APK Signature Scheme v2 验证未通过")

    m_cert = re.search(r"Signer #1 certificate SHA-256 digest:\s*([0-9a-fA-F]{64})", combined)
    if not m_cert:
        m_cert = re.search(r"SHA-256 digest:\s*([0-9a-fA-F]{64})", combined)
    if m_cert:
        result.cert_sha256 = m_cert.group(1).lower()
    if expected_cert:
        if result.cert_sha256 != expected_cert.lower():
            result.errors.append(
                f"生产证书 SHA-256 不一致：实际={result.cert_sha256}，期望={expected_cert.lower()}"
            )

    return result


def verify_apk_set(
    apk_dir: Path,
    expected_version: str,
    expected_code: int,
    aapt2: Path | str,
    apksigner: Path | str,
    expected_cert: str = PROD_CERT_SHA256,
    expected_abis: tuple[str, ...] = EXPECTED_ABIS,
) -> tuple[list[ApkCheckResult], list[str]]:
    """校验目录中目标版本的全部正式包集合（恰好 3 包、覆盖 3 个不同 ABI、无混包）。"""
    errors: list[str] = []
    if not apk_dir.is_dir():
        return [], [f"APK 目录不存在：{apk_dir}"]

    all_apks = sorted(p for p in apk_dir.glob("*.apk") if p.is_file())
    matched = sorted(apk_dir.glob(f"shangke-v{expected_version}-*-release.apk"))
    if len(matched) != len(expected_abis):
        errors.append(
            f"目标版本 v{expected_version} 正式包数量应为 {len(expected_abis)}，实际为 {len(matched)}："
            f"{[p.name for p in matched]}"
        )
    extra_current = [
        p.name for p in all_apks
        if f"v{expected_version}" in p.name and p not in matched
    ]
    if extra_current:
        errors.append(f"目录中存在同版本额外混包：{extra_current}")

    results = [
        verify_single_apk(
            apk,
            expected_version=expected_version,
            expected_code=expected_code,
            aapt2=aapt2,
            apksigner=apksigner,
            expected_cert=expected_cert,
            expected_abis=expected_abis,
        )
        for apk in matched
    ]

    seen_abis: list[str] = []
    for item in results:
        if len(item.native_codes) == 1:
            seen_abis.append(item.native_codes[0])
        errors.extend(f"{item.name}: {err}" for err in item.errors)

    missing_abis = [abi for abi in expected_abis if abi not in seen_abis]
    if missing_abis:
        errors.append(f"缺少预期 ABI 产物：{missing_abis}")
    if len(seen_abis) != len(set(seen_abis)):
        errors.append(f"存在重复 ABI 产物：{seen_abis}")

    return results, errors
