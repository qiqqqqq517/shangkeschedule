#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""统一版本迭代脚本（入库版，替代原本地 tools/publish_new_version.py）。

职责：
1. 递增 androidApp/build.gradle.kts 的 versionName（SemVer）与 versionCode（无条件 +1）。
2. 自动同步 README.md 顶部版本徽章。
3. 自动调用 scripts/sync_website.py --no-deploy 同步 site.js、changelog.html、sitemap.xml、
   HTML 静态兜底文本与 JSON-LD softwareVersion（不修改 website/version.json，避免未发版提前推送更新）。
4. 自动运行 scripts/check_version_sync.py --quiet 核验对外展示版本一致。
5. 可选构建/安装 debug 包（自动探测本机 JBR 与 Android SDK，不再硬编码盘符）。

用法：
    python scripts/bump_version.py --bump patch --bump-only
    python scripts/bump_version.py --bump minor --bump-only --dry-run
"""
from __future__ import annotations

import argparse
import glob
import os
import re
import subprocess
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import release_common as rc
import sync_website as sw

ROOT = rc.REPO_ROOT


def patch_readme_badge(version: str, readme_path: Path = rc.README_MD) -> tuple[str, bool]:
    """更新 README.md 顶部版本徽章 badge/version-X.Y.Z-<color>。"""
    orig = readme_path.read_bytes().decode("utf-8")
    updated, count = re.subn(
        r"(badge/version-)(\d+(?:\.\d+)+)(-)",
        rf"\g<1>{version}\g<3>",
        orig,
        count=1,
    )
    return updated, count == 1 and updated != orig


def run_step(cmd: list[str], cwd: Path, env: dict[str, str] | None = None) -> None:
    print(">>>", " ".join(cmd))
    proc = subprocess.run(cmd, cwd=str(cwd), env=env)
    if proc.returncode != 0:
        raise RuntimeError(f"命令执行失败（退出码 {proc.returncode}）：{' '.join(cmd)}")


def main(argv: list[str] | None = None) -> int:
    rc.configure_utf8_stdio()
    ap = argparse.ArgumentParser(
        prog="bump_version.py",
        description="统一版本迭代：更新 Gradle 版本、README 徽章与官网本地文件（不部署、不改 version.json）",
    )
    ap.add_argument("--bump", choices=["major", "minor", "patch"], default="patch", help="SemVer 递增级别（默认 patch）")
    ap.add_argument("--bump-only", action="store_true", help="仅迭代版本号并同步对外展示版本，不构建/装机")
    ap.add_argument("--no-install", action="store_true", help="构建 debug APK 但不装机")
    ap.add_argument("--rebuild-schools", action="store_true", help="先运行 tools/build_schools.py 重建学校索引（若存在）")
    ap.add_argument("--skip-website", action="store_true", help="跳过官网本地版本同步")
    ap.add_argument("--skip-readme", action="store_true", help="跳过 README.md 版本徽章同步")
    ap.add_argument("--dry-run", action="store_true", help="预演版本号与待修改文件，不写盘")
    args = ap.parse_args(argv)

    try:
        cur_name, cur_code = rc.read_gradle_version(rc.BUILD_GRADLE)
        new_name, new_code = rc.bump_semver(cur_name, cur_code, args.bump)
    except (ValueError, OSError) as exc:
        print(f"[FAIL] {exc}", file=sys.stderr)
        return 1

    print(f"[PLAN] 版本迭代({args.bump}): {cur_name} ({cur_code}) -> {new_name} ({new_code})")

    if args.dry_run:
        if not args.skip_readme and rc.README_MD.is_file():
            _, readme_changed = patch_readme_badge(new_name, rc.README_MD)
            print(f"[dry-run] README.md 徽章：{'将更新' if readme_changed else '未命中徽章或无变化'}")
        if not args.skip_website:
            sw.sync_website(
                version=new_name,
                version_code=new_code,
                dry_run=True,
                no_deploy=True,
                repo_root=ROOT,
            )
        return 0

    try:
        if args.rebuild_schools and not args.bump_only:
            build_schools = ROOT / "tools" / "build_schools.py"
            if not build_schools.is_file():
                raise RuntimeError(f"未找到 {build_schools}，无法重建学校索引")
            run_step([sys.executable, str(build_schools)], cwd=ROOT)

        rc.write_gradle_version(new_name, new_code, rc.BUILD_GRADLE)
        print(f"[OK] 已更新 androidApp/build.gradle.kts -> v{new_name} (code {new_code})")

        if not args.skip_readme and rc.README_MD.is_file():
            new_readme, changed = patch_readme_badge(new_name, rc.README_MD)
            if changed:
                rc.README_MD.write_text(new_readme, encoding="utf-8", newline="")
                print(f"[OK] 已同步 README.md 版本徽章 -> {new_name}")
            else:
                print("[INFO] README.md 未找到版本徽章或已是最新")

        if not args.skip_website:
            sw.sync_website(
                version=new_name,
                version_code=new_code,
                dry_run=False,
                no_deploy=True,
                repo_root=ROOT,
            )

        check_script = ROOT / "scripts" / "check_version_sync.py"
        if check_script.is_file() and not args.skip_website and not args.skip_readme:
            run_step([sys.executable, str(check_script), "--quiet"], cwd=ROOT)

        if args.bump_only:
            print(f"[DONE] 版本迭代完成：v{new_name} (code {new_code})；website/version.json 保持指向最新已发布版本。")
            return 0

        java_home = rc.find_java_home(ROOT)
        if java_home is None:
            raise RuntimeError("未找到可用的 JDK/JBR，请设置 JAVA_HOME 或 SHANGKE_JAVA_HOME")
        env = dict(os.environ)
        env["JAVA_HOME"] = str(java_home)
        sdk = rc.find_android_sdk(ROOT)
        if sdk is not None:
            env["ANDROID_HOME"] = str(sdk)
        gradlew = str(ROOT / ("gradlew.bat" if os.name == "nt" else "gradlew"))
        task = ":androidApp:assembleDebug" if args.no_install else ":androidApp:installDebug"
        run_step([gradlew, task, "--console=plain"], cwd=ROOT, env=env)

        apks = glob.glob(str(ROOT / "androidApp" / "build" / "outputs" / "apk" / "debug" / f"*{new_name}*arm64*.apk"))
        print(f"[DONE] Debug 构建完成：v{new_name} (code {new_code})")
        for apk in apks:
            print(f"  APK: {apk}")
        return 0
    except (RuntimeError, ValueError, OSError) as exc:
        print(f"[FAIL] {exc}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
