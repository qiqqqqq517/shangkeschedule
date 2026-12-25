#!/usr/bin/env python3
"""本地开发环境一键初始化与体检脚本。

默认执行：
  1. 配置 git core.hooksPath = .githooks（激活提交前静态安全门禁）
  2. 校验 Git / Python 3 / Node.js / JDK 21 / Android SDK (local.properties)

使用 `--check` 可进入只读体检模式（不修改任何 git 配置）。
"""
import argparse
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys


ANDROID_STUDIO_JBR_CANDIDATES = (
    Path(r"C:\Program Files\Android\Android Studio\jbr"),
    Path("/Applications/Android Studio.app/Contents/jbr/Contents/Home"),
)


def run_cmd(cmd: list[str], cwd: Path | None = None) -> tuple[int, str]:
    try:
        proc = subprocess.run(
            cmd,
            cwd=cwd,
            capture_output=True,
            encoding="utf-8",
            errors="replace",
            timeout=15,
        )
        out = (proc.stdout or "") + (proc.stderr or "")
        return proc.returncode, out.strip()
    except (OSError, subprocess.SubprocessError) as exc:
        return 1, str(exc)


def find_repo_root() -> Path:
    code, out = run_cmd(["git", "rev-parse", "--show-toplevel"])
    if code != 0 or not out:
        return Path(__file__).resolve().parents[1]
    return Path(out.splitlines()[0]).resolve()


def detect_java() -> tuple[bool, str]:
    candidates: list[tuple[str, Path]] = []
    java_home = os.environ.get("JAVA_HOME")
    if java_home:
        exe = Path(java_home) / "bin" / ("java.exe" if os.name == "nt" else "java")
        candidates.append(("JAVA_HOME", exe))
    which_java = shutil.which("java")
    if which_java:
        candidates.append(("PATH", Path(which_java)))
    for jbr in ANDROID_STUDIO_JBR_CANDIDATES:
        exe = jbr / "bin" / ("java.exe" if os.name == "nt" else "java")
        if exe.exists():
            candidates.append(("Android Studio JBR", exe))

    for source, exe in candidates:
        if not exe.exists():
            continue
        code, out = run_cmd([str(exe), "-version"])
        if code == 0:
            first_line = out.splitlines()[0] if out else "unknown"
            match = re.search(r'"(\d+)', first_line)
            major = int(match.group(1)) if match else 0
            if major >= 21:
                return True, f"{first_line} ({source}: {exe.parent.parent})"
            return False, f"检测到 JDK {major}，项目要求 JDK 21+ ({source}: {exe.parent.parent})"
    return False, "未找到 JDK 21（请安装 Temurin 21 或设置 JAVA_HOME 指向 Android Studio JBR）"


def check_local_properties(root: Path) -> tuple[bool, str]:
    lp = root / "local.properties"
    if not lp.exists():
        return False, "缺少 local.properties（请创建并配置 sdk.dir=<Android SDK 路径>）"
    text = lp.read_text(encoding="utf-8", errors="replace")
    match = re.search(r"^\s*sdk\.dir\s*=\s*(.+)$", text, re.MULTILINE)
    if not match:
        return False, "local.properties 未配置 sdk.dir"
    raw = match.group(1).strip().replace(r"\:", ":").replace(r"\\", "\\")
    sdk_path = Path(raw)
    if sdk_path.exists():
        return True, f"Android SDK 就绪 ({sdk_path})"
    return False, f"local.properties 指向的 sdk.dir 不存在: {sdk_path}"


def configure_hooks(root: Path, check_only: bool) -> tuple[bool, str]:
    code, current = run_cmd(["git", "config", "--get", "core.hooksPath"], cwd=root)
    if code == 0 and current.strip() == ".githooks":
        return True, "core.hooksPath = .githooks"
    if check_only:
        return False, f"core.hooksPath 未指向 .githooks（当前：{current or '未设置'}），请运行 python scripts/setup_dev.py"
    set_code, err = run_cmd(["git", "config", "core.hooksPath", ".githooks"], cwd=root)
    if set_code != 0:
        return False, f"设置 core.hooksPath 失败：{err}"
    return True, "已自动设置 core.hooksPath = .githooks"


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="只读体检模式，不写入任何 git 配置")
    args = parser.parse_args(argv)

    root = find_repo_root()
    results: list[tuple[str, bool, str, bool]] = []  # (name, ok, detail, required)

    # 1. Git hooks
    ok, detail = configure_hooks(root, args.check)
    results.append(("Git Hooks", ok, detail, True))

    # 2. Python
    py_ver = f"{sys.version_info.major}.{sys.version_info.minor}.{sys.version_info.micro}"
    results.append(("Python 3", sys.version_info >= (3, 10), f"Python {py_ver} ({sys.executable})", True))

    # 3. Node.js
    node_exe = shutil.which("node")
    if node_exe:
        ncode, nout = run_cmd([node_exe, "-v"])
        results.append(("Node.js", ncode == 0, f"{nout} ({node_exe})" if ncode == 0 else nout, False))
    else:
        results.append(("Node.js", False, "未安装（仅适配脚本测试与 IMA 工具需要）", False))

    # 4. JDK 21
    j_ok, j_detail = detect_java()
    results.append(("JDK 21+", j_ok, j_detail, True))

    # 5. Android SDK
    sdk_ok, sdk_detail = check_local_properties(root)
    results.append(("Android SDK", sdk_ok, sdk_detail, False))

    print(f"[setup-dev] 仓库根目录: {root}")
    has_required_failure = False
    for name, ok, detail, required in results:
        tag = "OK  " if ok else ("FAIL" if required else "WARN")
        if not ok and required:
            has_required_failure = True
        print(f"  [{tag}] {name:<12} {detail}")

    if has_required_failure:
        print("\n[setup-dev] 存在必需项未就绪，请按上述提示修复后重试。")
        return 1
    print("\n[setup-dev] 开发环境就绪。可运行 `python scripts/project_checks.py --full` 验证静态门禁。")
    return 0


if __name__ == "__main__":
    sys.exit(main())
