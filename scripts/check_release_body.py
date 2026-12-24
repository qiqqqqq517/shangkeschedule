#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""发版防乱码门禁：核对 GitHub Release（含 Draft 草稿与正式版）正文与 CHANGELOG 对应段落逐字一致。

背景（2026-09-30 实测事故）：Windows PowerShell 5.1 的 `Get-Content` 在不带
`-Encoding` 时，会把无 BOM 的 UTF-8 文件按系统 ANSI（GBK）解码，导致抽出的
notes 段落实为 mojibake。同时 GitHub REST `/releases/tags/{tag}` 对 Draft
Release 返回 404，旧实现无法在转正式前校验草稿正文；现优先使用 `gh release view`
（原生支持草稿与正式版），不可用时再回退 REST（含草稿列表回退）。

用法：
    python scripts/check_release_body.py v4.84.0
    python scripts/check_release_body.py v4.84.0 --local-file build_qa/release-4.84.0/release-notes.md

退出码 0 表示通过；非 0 表示正文不一致或含乱码特征。
依赖：`gh` 已登录（取远端正文或 token 用，不打印）。
"""

from __future__ import annotations

import argparse
import json
import re
import shutil
import subprocess
import sys
import urllib.error
import urllib.request
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import release_common as rc

REPO_ROOT = rc.REPO_ROOT
CHANGELOG = rc.CHANGELOG_MD
REPO = rc.GITHUB_REPO


def local_paragraph(version: str, changelog_path: Path | None = None) -> str:
    path = changelog_path or CHANGELOG
    text = path.read_text(encoding="utf-8")  # 严格按 UTF-8 读，不走系统编码
    ver = version[1:] if version.startswith("v") else version
    paragraph = rc.extract_changelog_section(text, ver)
    if not paragraph:
        raise SystemExit(f"CHANGELOG.md 中未找到 {version} 段落")
    return paragraph


def gh_token() -> str:
    proc = subprocess.run(
        ["gh", "auth", "token"],
        capture_output=True,
        text=True,
        encoding="utf-8",
        errors="replace",
        timeout=30,
    )
    token = (proc.stdout or "").strip()
    if not token:
        raise SystemExit("无法从 gh 获取 token（未登录？）")
    return token


def _remote_body_via_gh(tag: str) -> tuple[str, bool] | None:
    gh = shutil.which("gh")
    if not gh:
        return None
    proc = subprocess.run(
        [gh, "release", "view", tag, "--repo", REPO, "--json", "body,isDraft"],
        capture_output=True,
        text=True,
        encoding="utf-8",
        errors="replace",
        timeout=45,
    )
    if proc.returncode != 0:
        return None
    try:
        data = json.loads(proc.stdout)
    except ValueError:
        return None
    return (data.get("body") or ""), bool(data.get("isDraft"))


def _remote_body_via_rest(tag: str) -> tuple[str, bool]:
    headers = {
        "Authorization": "token " + gh_token(),
        "User-Agent": "shangke-check",
        "Accept": "application/vnd.github+json",
    }
    tag_url = f"https://api.github.com/repos/{REPO}/releases/tags/{tag}"
    try:
        req = urllib.request.Request(tag_url, headers=headers)
        with urllib.request.urlopen(req, timeout=30) as resp:
            data = json.load(resp)
            return (data.get("body") or ""), bool(data.get("draft"))
    except urllib.error.HTTPError as exc:
        if exc.code != 404:
            raise SystemExit(f"读取 GitHub Release {tag} 失败：HTTP {exc.code}") from exc

    # /releases/tags/{tag} 对草稿返回 404；回退查询 /releases 列表匹配同名草稿
    list_url = f"https://api.github.com/repos/{REPO}/releases?per_page=30"
    req = urllib.request.Request(list_url, headers=headers)
    with urllib.request.urlopen(req, timeout=30) as resp:
        items = json.load(resp)
    if isinstance(items, list):
        for item in items:
            if isinstance(item, dict) and item.get("tag_name") == tag:
                return (item.get("body") or ""), bool(item.get("draft"))
    raise SystemExit(f"GitHub 上未找到标签为 {tag} 的正式或草稿 Release")


def remote_body(tag: str) -> str:
    """获取远端 Release 正文（兼容草稿与正式版）。"""
    via_gh = _remote_body_via_gh(tag)
    if via_gh is not None:
        return via_gh[0]
    body, _ = _remote_body_via_rest(tag)
    return body


def cjk_count(s: str) -> int:
    return sum(1 for ch in s if "\u4e00" <= ch <= "\u9fff")


def compare_bodies(local_text: str, remote_text: str) -> list[str]:
    local = local_text.strip().replace("\r\n", "\n")
    remote = remote_text.strip().replace("\r\n", "\n")
    problems: list[str] = []
    if local != remote:
        problems.append(
            "正文与 CHANGELOG 段落不一致 "
            f"(local={len(local)}字/{cjk_count(local)}CJK, "
            f"remote={len(remote)}字/{cjk_count(remote)}CJK)"
        )
    for label, text in (("local", local), ("remote", remote)):
        if "\ufffd" in text:
            problems.append(f"{label} 含 U+FFFD 替换字符")
    if len(remote) > len(local) and cjk_count(remote) > cjk_count(local):
        problems.append(
            f"CJK 计数膨胀 (local={cjk_count(local)} → remote={cjk_count(remote)})，"
            "疑似 UTF-8 按 GBK 解码的 mojibake"
        )
    return problems


def main(argv: list[str] | None = None) -> int:
    rc.configure_utf8_stdio()
    ap = argparse.ArgumentParser(description="核对 GitHub Release（含草稿）或本地 notes 文件正文与 CHANGELOG 一致")
    ap.add_argument("tag", help="版本号标签，例如 v4.84.0")
    ap.add_argument("--local-file", type=Path, help="仅校验本地提取的 notes 文件，不联网查询 GitHub")
    args = ap.parse_args(argv)

    if not re.fullmatch(r"v\d+\.\d+\.\d+", args.tag):
        print("用法: python scripts/check_release_body.py vX.Y.Z [--local-file <path>]")
        return 2
    tag = args.tag
    local = local_paragraph(tag)
    if args.local_file is not None:
        if not args.local_file.is_file():
            print(f"门禁未通过 {tag}：找不到本地文件 {args.local_file}")
            return 1
        target_text = args.local_file.read_text(encoding="utf-8")
        source_label = str(args.local_file)
    else:
        target_text = remote_body(tag)
        source_label = "GitHub Release"

    problems = compare_bodies(local, target_text)
    if problems:
        print(f"门禁未通过 {tag}（来源：{source_label}）：")
        for p in problems:
            print("  - " + p)
        return 1
    print(f"门禁通过 {tag}（来源：{source_label}）：正文与 CHANGELOG 逐字一致，无乱码特征 ({len(local.strip())}字)")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
