#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""统一官网同步与部署脚本（入库版，替代原本地 tools/update_website.py）。

职责：
1. 同步 website/assets/js/site.js 的 SITE.version / SITE.versionCode。
2. 扫描 CHANGELOG.md，向 website/changelog.html 追补缺失版本（使用规范的 <h2 class="tl-h">，
   兼容全部自定义分节标题、编号列表与自然段，不再生成空壳条目）。
3. 支持 --repair-changelog 修复历史退化的 <div> 标题与空壳条目。
4. 刷新 website/sitemap.xml 的 lastmod。
5. 调用 scripts/sync_web_version_fallbacks.py 同步 website/*.html 的静态兜底文本与 JSON-LD softwareVersion。
6. 发版后显式传入 --update-version-json 时同步 website/version.json（带已发布 tag 守门）。
7. 可选调用 Cloudflare Wrangler 部署并核验线上版本。
"""
from __future__ import annotations

import argparse
import datetime
import json
import re
import subprocess
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import release_common as rc

ROOT = rc.REPO_ROOT
WEBSITE = rc.WEBSITE_DIR
SITE_JS = rc.SITE_JS
CHANGELOG_HTML = WEBSITE / "changelog.html"
SITEMAP = WEBSITE / "sitemap.xml"
VERSION_JSON = rc.VERSION_JSON
BUILD_GRADLE = rc.BUILD_GRADLE
CHANGELOG_MD = rc.CHANGELOG_MD

SECTION_TAGS = {
    "功能": ("tag-feat", "功能"),
    "新增": ("tag-feat", "功能"),
    "修复": ("tag-fix", "修复"),
    "外观": ("tag-ui", "外观"),
    "界面": ("tag-ui", "外观"),
    "视觉": ("tag-ui", "外观"),
    "重构": ("tag-fix", "改进"),
    "改进": ("tag-fix", "改进"),
    "优化": ("tag-fix", "优化"),
    "内部改进": ("tag-fix", "改进"),
    "改动方式": ("tag-fix", "改进"),
    "适配脚本": ("tag-fix", "适配"),
    "教务适配": ("tag-fix", "适配"),
}
SKIP_SECTIONS = {"构建", "验证", "构建与验证"}

JSONLD_BLOCK_RE = re.compile(
    r'(<script\s+type="application/ld\+json"\s*>\s*)(.*?)(\s*</script>)',
    re.S | re.I,
)
TL_ITEM_RE = re.compile(
    r'(?P<indent>[ \t]*)<div class="tl-item(?P<cls>[^"]*)" id="(?P<id>[^"]+)">\r?\n'
    r'[ \t]*(?:<div[^>]*>|<h2[^>]*>)<span class="tl-ver">v(?P<ver>\d+\.\d+\.\d+)</span>'
    r'<span class="tl-date">(?P<date>[^<]+)</span>(?:</div>|</h2>)\r?\n'
    r'[ \t]*<div class="tl-body">(?P<body>.*?)</div>\r?\n'
    r'[ \t]*</div>',
    re.S,
)


def html_escape(text: str) -> str:
    return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")


def anchor_id(ver: str) -> str:
    return "v" + ver.replace(".", "")


def _ver_key(ver: str) -> tuple[int, ...]:
    return tuple(int(x) for x in ver.split("."))


def classify_section(label: str) -> tuple[str, str, str] | None:
    """将 CHANGELOG 分节标题映射为 (css_class, tag_text, extra_title)；构建类返回 None。"""
    clean = label.strip()
    if clean in SKIP_SECTIONS:
        return None
    if clean in SECTION_TAGS:
        css, tag_text = SECTION_TAGS[clean]
        return css, tag_text, ""
    if any(k in clean for k in ("外观", "主题", "界面", "视觉", "图标", "配色")):
        return "tag-ui", "外观", clean
    if any(k in clean for k in ("新增", "功能")):
        return "tag-feat", "功能", clean
    return "tag-fix", "优化", clean


def parse_changelog(path: Path = CHANGELOG_MD) -> list[dict]:
    """解析 CHANGELOG.md，返回最新在前的版本条目列表（支持列表、编号列表、自然段与续行）。"""
    header_re = re.compile(
        r"^### v(\d+)\.(\d+)\.(\d+)\s*[（(](\d{4}-\d{2}-\d{2})[）)]\s*·\s*(.+)$"
    )
    section_re = re.compile(r"^(?:\*\*(.+?)\*\*|#{4,6}\s+(.+?))$")
    bullet_re = re.compile(r"^(?:[-*]|\d+\.)\s+(.+)$")

    entries: list[dict] = []
    cur: dict | None = None
    in_fence = False

    def ensure_section(entry: dict) -> dict:
        if not entry["sections"]:
            entry["sections"].append({"label": "改进", "items": []})
        return entry["sections"][-1]

    for raw_line in path.read_text(encoding="utf-8").splitlines():
        stripped = raw_line.strip()
        if stripped.startswith("```"):
            in_fence = not in_fence
            continue
        if in_fence:
            continue

        m = header_re.match(stripped)
        if m:
            cur = {
                "ver": f"{m.group(1)}.{m.group(2)}.{m.group(3)}",
                "date": m.group(4),
                "title": m.group(5).strip(),
                "sections": [],
            }
            entries.append(cur)
            continue

        if cur is None:
            continue
        if stripped.startswith("## ") or stripped == "---":
            # 到达文末「记录规范」等二级章节，停止继续归入上一版本
            if stripped.startswith("## "):
                cur = None
            continue
        if not stripped:
            continue

        s = section_re.match(stripped)
        if s:
            label = (s.group(1) or s.group(2) or "").strip()
            if label:
                cur["sections"].append({"label": label, "items": []})
            continue

        b = bullet_re.match(stripped)
        if b:
            sec = ensure_section(cur)
            sec["items"].append(b.group(1).strip())
            continue

        # 缩进续行：拼接到前一条要点；独立自然段：作为新要点保留，避免丢失正文
        if raw_line.startswith(("  ", "\t")) and cur["sections"] and cur["sections"][-1]["items"]:
            cur["sections"][-1]["items"][-1] += " " + stripped
        else:
            sec = ensure_section(cur)
            sec["items"].append(stripped)

    return entries


def lead_bold(text: str) -> tuple[str | None, str]:
    """若条目以 **标题**[:：] 开头，返回 (标题, 正文)；否则返回 (None, 原文)。"""
    m = re.match(r"^\*\*(.+?)\*\*[:：]\s*(.*)$", text)
    if m:
        return m.group(1), m.group(2)
    return None, text


def format_inline_markdown(text: str) -> str:
    """安全转义 HTML 后渲染行内 **粗体** 与 `代码`。"""
    # 先拆分代码段，避免代码里的 ** 或 < > 被二次替换
    tokens = re.split(r"(`[^`]+`)", text)
    rendered: list[str] = []
    for tok in tokens:
        if tok.startswith("`") and tok.endswith("`") and len(tok) >= 2:
            rendered.append(f"<code>{html_escape(tok[1:-1])}</code>")
        else:
            escaped = html_escape(tok)
            escaped = re.sub(r"\*\*(.+?)\*\*", r"<b>\1</b>", escaped)
            rendered.append(escaped)
    return "".join(rendered)


def render_items(items: list[str], hoist_first_lead: bool = False) -> list[str]:
    """将要点列表转为 <li> 片段；仅当首条主语被提为 h3 时才剥离首条主语。"""
    lis: list[str] = []
    for idx, item in enumerate(items):
        lead, body = lead_bold(item)
        if lead is not None and not (hoist_first_lead and idx == 0):
            rendered = f"<b>{html_escape(lead)}</b>：{format_inline_markdown(body)}"
        else:
            rendered = format_inline_markdown(body)
        lis.append(f"            <li>{rendered}</li>")
    return lis


def render_tl_body(entry: dict) -> str:
    """渲染单个版本条目的 tl-body 内部 HTML。"""
    parts: list[str] = []
    for sec in entry["sections"]:
        mapped = classify_section(sec["label"])
        if mapped is None:
            continue
        items = sec["items"]
        if not items:
            continue
        css_cls, tag_text, sec_title = mapped
        title = sec_title
        hoist = False
        if not title:
            lead = lead_bold(items[0])[0]
            if lead and lead != tag_text:
                title = lead
                hoist = True
        heading = f'          <h3><span class="tl-tag {css_cls}">{html_escape(tag_text)}</span>{html_escape(title)}</h3>'
        body = "\n".join(render_items(items, hoist_first_lead=hoist))
        parts.append(f"{heading}\n          <ul>\n{body}\n          </ul>")

    if not parts and entry.get("title"):
        # 极端兜底：条目仅有标题（无非构建分节），至少保留标题说明，绝不产出空壳
        parts.append(
            f'          <h3><span class="tl-tag tag-fix">更新</span>{html_escape(entry["title"])}</h3>'
        )
    return "\n\n".join(parts)


def gen_tl_item(entry: dict) -> str:
    """生成规范语义结构（<h2 class="tl-h">）的时间线块。"""
    body_html = render_tl_body(entry)
    return (
        f'      <div class="tl-item reveal" id="{anchor_id(entry["ver"])}">\n'
        f'        <h2 class="tl-h"><span class="tl-ver">v{entry["ver"]}</span>'
        f'<span class="tl-date">{entry["date"]}</span></h2>\n'
        f'        <div class="tl-body">\n{body_html}\n        </div>\n'
        f"      </div>"
    )


def gen_toc_entry(entry: dict) -> str:
    return (
        f'        <li><a href="#{anchor_id(entry["ver"])}">'
        f'v{entry["ver"]} · {html_escape(entry["title"])}</a></li>'
    )


def patch_site_js(version: str, version_code: int | str, site_js: Path = SITE_JS) -> tuple[str, bool]:
    orig = site_js.read_bytes().decode("utf-8")
    m = re.search(r"(const\s+SITE\s*=\s*\{)(.*?)(\r?\n\};)", orig, re.S)
    if not m:
        raise ValueError(f"无法在 {site_js} 中找到 const SITE = {{ ... }};")
    body = m.group(2)
    body, c1 = re.subn(r"(\bversion:\s*')[^']*(')", rf"\g<1>{version}\g<2>", body, count=1)
    body, c2 = re.subn(r"(\bversionCode:\s*')[^']*(')", rf"\g<1>{version_code}\g<2>", body, count=1)
    if c1 != 1 or c2 != 1:
        raise ValueError(f"site.js 的 SITE 对象缺少唯一的 version/versionCode 字段")
    updated = orig[: m.start(2)] + body + orig[m.end(2):]
    return updated, updated != orig


def _existing_max_version(html_text: str) -> tuple[int, ...]:
    vers = re.findall(r'<span class="tl-ver">v(\d+)\.(\d+)\.(\d+)</span>', html_text)
    if not vers:
        return (0, 0, 0)
    return max((int(a), int(b), int(c)) for a, b, c in vers)


def patch_changelog_html(
    entries: list[dict],
    changelog_html: Path = CHANGELOG_HTML,
    repair: bool = False,
) -> tuple[str, list[dict], int, int]:
    """追补新版本并可选修复历史退化标题/空壳条目。

    返回 (新文本, 新增版本列表, 修复的 <div> 标题数, 补全的空壳条目数)。
    """
    orig = changelog_html.read_bytes().decode("utf-8")
    text = orig
    nl = "\r\n" if "\r\n" in orig else "\n"
    by_ver = {e["ver"]: e for e in entries}
    by_date_title = {(e["date"], e["title"]): e for e in entries}
    toc_titles = {
        m.group(1): m.group(2).strip()
        for m in re.finditer(r'<li><a href="#v\d+">v(\d+\.\d+\.\d+)\s*·\s*([^<]+)</a></li>', orig)
    }

    repaired_headers = 0
    repaired_bodies = 0
    if repair:
        def _repair_match(m: re.Match[str]) -> str:
            nonlocal repaired_headers, repaired_bodies
            full = m.group(0)
            ver = m.group("ver")
            date = m.group("date")
            body = m.group("body")
            item_id = m.group("id")
            cls_tail = m.group("cls")
            indent = m.group("indent")

            header_is_div = bool(re.search(r'<div[^>]*><span class="tl-ver">', full))
            body_is_empty = not body.strip()
            if not header_is_div and not body_is_empty:
                return full

            new_body = body
            if body_is_empty:
                matched_entry = by_ver.get(ver)
                if matched_entry is None and ver in toc_titles:
                    matched_entry = by_date_title.get((date, toc_titles[ver]))
                rendered = ""
                if matched_entry is not None:
                    rendered = render_tl_body(matched_entry)
                elif ver in toc_titles:
                    rendered = (
                        f'          <h3><span class="tl-tag tag-fix">更新</span>'
                        f'{html_escape(toc_titles[ver])}</h3>'
                    )
                if rendered:
                    new_body = f"{nl}{rendered.replace(chr(10), nl)}{nl}        "
                    repaired_bodies += 1
            if header_is_div:
                repaired_headers += 1

            return (
                f'{indent}<div class="tl-item{cls_tail}" id="{item_id}">{nl}'
                f'{indent}  <h2 class="tl-h"><span class="tl-ver">v{ver}</span>'
                f'<span class="tl-date">{date}</span></h2>{nl}'
                f'{indent}  <div class="tl-body">{new_body}</div>{nl}'
                f"{indent}</div>"
            )

        text = TL_ITEM_RE.sub(_repair_match, text)

    max_existing = _existing_max_version(text)
    missing = [ent for ent in entries if _ver_key(ent["ver"]) > max_existing]
    if missing:
        tl_block = (nl + nl).join(gen_tl_item(e).replace("\n", nl) for e in missing) + nl
        toc_block = nl.join(gen_toc_entry(e) for e in missing)
        tl_marker = f'<div class="timeline doc-body" style="max-width:none">{nl}'
        toc_marker = f"<ol>{nl}"
        if tl_marker not in text or toc_marker not in text:
            raise ValueError("changelog.html 缺少时间线或索引插入标记")
        text = text.replace(tl_marker, tl_marker + nl + tl_block, 1)
        text = text.replace(toc_marker, toc_marker + toc_block + nl, 1)

    return text, missing, repaired_headers, repaired_bodies


def patch_sitemap(sitemap_path: Path = SITEMAP, today: str | None = None) -> tuple[str, bool]:
    date_str = today or datetime.date.today().isoformat()
    orig = sitemap_path.read_bytes().decode("utf-8")
    updated = re.sub(r"<lastmod>\d{4}-\d{2}-\d{2}</lastmod>", f"<lastmod>{date_str}</lastmod>", orig)
    return updated, updated != orig


def patch_html_jsonld_versions(website_dir: Path, version: str, dry_run: bool = False) -> list[str]:
    """同步 website/*.html 中 SoftwareApplication JSON-LD 的 softwareVersion。"""
    changed_files: list[str] = []
    for html_file in sorted(website_dir.glob("*.html")):
        orig = html_file.read_bytes().decode("utf-8")
        file_changed = False

        def _replace_block(m: re.Match[str]) -> str:
            nonlocal file_changed
            prefix, raw_json, suffix = m.group(1), m.group(2), m.group(3)
            try:
                obj = json.loads(raw_json)
            except ValueError:
                return m.group(0)
            if not isinstance(obj, dict) or obj.get("@type") != "SoftwareApplication":
                return m.group(0)
            if obj.get("softwareVersion") == version:
                return m.group(0)
            updated_json, count = re.subn(
                r'("softwareVersion"\s*:\s*")[^"]+(")',
                rf"\g<1>{version}\g<2>",
                raw_json,
                count=1,
            )
            if count == 1:
                file_changed = True
                return prefix + updated_json + suffix
            return m.group(0)

        new_text = JSONLD_BLOCK_RE.sub(_replace_block, orig)
        if file_changed and new_text != orig:
            changed_files.append(html_file.name)
            if not dry_run:
                html_file.write_text(new_text, encoding="utf-8", newline="")
    return changed_files


def git_has_release_tag(version: str, repo_root: Path = ROOT) -> bool:
    """检查本地或远端是否存在 vX.Y.Z 标签。"""
    tag = f"v{version}"
    local = subprocess.run(
        ["git", "rev-parse", "--verify", f"refs/tags/{tag}"],
        cwd=repo_root,
        capture_output=True,
        text=True,
        encoding="utf-8",
        errors="replace",
    )
    if local.returncode == 0:
        return True
    remote = subprocess.run(
        ["git", "ls-remote", "--tags", "origin", f"refs/tags/{tag}"],
        cwd=repo_root,
        capture_output=True,
        text=True,
        encoding="utf-8",
        errors="replace",
        timeout=30,
    )
    return remote.returncode == 0 and bool(remote.stdout.strip())


def patch_version_json(
    version: str,
    version_code: int,
    version_json_path: Path = VERSION_JSON,
) -> tuple[str, bool]:
    """更新 website/version.json 的 versionCode 与 versionName（保留其余分发字段）。"""
    orig = version_json_path.read_bytes().decode("utf-8")
    nl = "\r\n" if "\r\n" in orig else "\n"
    data = json.loads(orig)
    if not isinstance(data, dict):
        raise ValueError(f"{version_json_path} 必须是 JSON 对象")
    changed = data.get("versionCode") != version_code or data.get("versionName") != version
    data["versionCode"] = version_code
    data["versionName"] = version
    rendered = json.dumps(data, ensure_ascii=False, indent=2).replace("\n", nl)
    if orig.endswith(("\n", "\r\n")):
        rendered += nl
    return rendered, changed


def deploy_pages(website_dir: Path = WEBSITE, repo_root: Path = ROOT, dry_run: bool = False) -> str | None:
    """部署 website/ 到 Cloudflare Pages，返回解析到的预览 URL（若有）。"""
    prefix = rc.find_wrangler_command()
    if not prefix:
        raise RuntimeError(
            "未找到可用的 wrangler 或 npx.cmd；请在本机安装 Node/wrangler，"
            "或在 GitHub Actions 手动运行 Website Deploy 工作流。"
        )
    cmd = [
        *prefix,
        "pages",
        "deploy",
        str(website_dir),
        "--project-name",
        "shangkeschedule",
        "--branch",
        "main",
    ]
    if dry_run:
        print("[dry-run] 部署命令:", " ".join(cmd))
        return None
    print(">>> 部署到 Cloudflare Pages:", " ".join(cmd))
    proc = subprocess.run(
        cmd,
        cwd=str(repo_root),
        capture_output=True,
        text=True,
        encoding="utf-8",
        errors="replace",
        timeout=600,
    )
    combined = (proc.stdout or "") + "\n" + (proc.stderr or "")
    if proc.stdout:
        print(proc.stdout.rstrip())
    if proc.returncode != 0:
        if proc.stderr:
            print(proc.stderr.rstrip(), file=sys.stderr)
        raise RuntimeError(f"Cloudflare Pages 部署失败（退出码 {proc.returncode}）")
    m_url = re.search(r"https://[a-z0-9-]+\.shangkeschedule\.pages\.dev", combined)
    print(">>> 部署完成")
    return m_url.group(0) if m_url else None


def verify_live_site(version: str, version_code: int, preview_url: str | None = None) -> list[str]:
    """使用 curl.exe -fsSL（跟随 308 重定向）核验线上站点与 version.json。"""
    curl = rc.find_executable(["curl.exe", "curl"])
    if not curl:
        return ["未找到 curl，无法执行线上核验"]
    problems: list[str] = []
    targets = ["https://shangke.asia"]
    if preview_url:
        targets.insert(0, preview_url.rstrip("/"))
    for base in targets:
        home = subprocess.run(
            [curl, "-sSL", "--max-time", "20", f"{base}/"],
            capture_output=True,
            text=True,
            encoding="utf-8",
            errors="replace",
        )
        if home.returncode != 0:
            problems.append(f"无法访问 {base}/（curl rc={home.returncode}）")
        elif f"v{version}" not in home.stdout:
            problems.append(f"{base}/ 首页尚未包含 v{version}（CDN 缓存可能仍在刷新，稍后复查）")
        else:
            print(f"[OK] {base}/ 已呈现 v{version}")

        vj = subprocess.run(
            [curl, "-sSL", "--max-time", "20", f"{base}/version.json"],
            capture_output=True,
            text=True,
            encoding="utf-8",
            errors="replace",
        )
        if vj.returncode != 0:
            problems.append(f"无法访问 {base}/version.json（curl rc={vj.returncode}）")
        else:
            try:
                data = json.loads(vj.stdout)
                if data.get("versionName") != version or data.get("versionCode") != version_code:
                    problems.append(
                        f"{base}/version.json 为 {data.get('versionName')}/{data.get('versionCode')}，"
                        f"期望 {version}/{version_code}"
                    )
                else:
                    print(f"[OK] {base}/version.json = {version}/{version_code}")
            except ValueError:
                if "Just a moment" in vj.stdout or "cloudflare" in vj.stdout.lower():
                    problems.append(f"{base}/version.json 命中 Cloudflare 浏览器挑战，命令行无法直接验证")
                else:
                    problems.append(f"{base}/version.json 返回非 JSON 内容")
    return problems


def sync_website(
    version: str | None = None,
    version_code: int | None = None,
    dry_run: bool = False,
    no_deploy: bool = False,
    repair_changelog: bool = False,
    update_version_json: bool = False,
    allow_unreleased: bool = False,
    verify_live: bool = False,
    repo_root: Path = ROOT,
) -> dict:
    """执行官网同步主流程并返回结构化改动摘要。"""
    gradle_path = repo_root / "androidApp" / "build.gradle.kts"
    website_dir = repo_root / "website"
    site_js = website_dir / "assets" / "js" / "site.js"
    changelog_html = website_dir / "changelog.html"
    sitemap = website_dir / "sitemap.xml"
    version_json = website_dir / "version.json"
    changelog_md = repo_root / "CHANGELOG.md"

    g_ver, g_code = rc.read_gradle_version(gradle_path)
    target_ver = version or g_ver
    target_code = version_code if version_code is not None else g_code

    today = datetime.date.today().isoformat()
    print(f"目标版本：v{target_ver}（versionCode {target_code}） 日期 {today}")

    changed_files: list[str] = []

    new_js, js_changed = patch_site_js(target_ver, target_code, site_js)
    print(f"site.js：{'已是最新，无需改动' if not js_changed else f'→ v{target_ver} / {target_code}'}")
    if js_changed:
        changed_files.append("website/assets/js/site.js")

    entries = parse_changelog(changelog_md)
    new_html, missing, rep_headers, rep_bodies = patch_changelog_html(
        entries, changelog_html, repair=repair_changelog
    )
    html_changed = bool(missing) or rep_headers > 0 or rep_bodies > 0
    if missing:
        for ent in missing:
            print(f"changelog.html：追补 v{ent['ver']} · {ent['title']}")
    else:
        print("changelog.html：已包含 CHANGELOG 最新版本")
    if repair_changelog:
        print(f"changelog.html：修复退化标题 {rep_headers} 处，补全空壳条目 {rep_bodies} 处")
    if html_changed:
        changed_files.append("website/changelog.html")

    new_sitemap, sm_changed = patch_sitemap(sitemap, today=today)
    print("sitemap.xml：lastmod " + ("已更新" if sm_changed else "未变化"))
    if sm_changed:
        changed_files.append("website/sitemap.xml")

    new_vj: str | None = None
    vj_changed = False
    if update_version_json:
        if not allow_unreleased and not git_has_release_tag(target_ver, repo_root):
            raise RuntimeError(
                f"仓库与远端均未找到已发布标签 v{target_ver}，拒绝更新 website/version.json；"
                f"请先完成 GitHub Release（或仅在明确知情时传入 --allow-unreleased）。"
            )
        new_vj, vj_changed = patch_version_json(target_ver, target_code, version_json)
        print(f"version.json：{'已是最新，无需改动' if not vj_changed else f'→ {target_ver} / {target_code}'}")
        if vj_changed:
            changed_files.append("website/version.json")

    if dry_run:
        jsonld_files = patch_html_jsonld_versions(website_dir, target_ver, dry_run=True)
        for fn in jsonld_files:
            rel = f"website/{fn}"
            if rel not in changed_files:
                changed_files.append(rel)
        print("\n[dry-run] 本轮预计写入：")
        for path in changed_files:
            print(f"  - {path}")
        if not no_deploy:
            deploy_pages(website_dir=website_dir, repo_root=repo_root, dry_run=True)
        return {
            "version": target_ver,
            "versionCode": target_code,
            "changedFiles": changed_files,
            "addedChangelog": [e["ver"] for e in missing],
            "repairedHeaders": rep_headers,
            "repairedBodies": rep_bodies,
            "deployed": False,
        }

    if js_changed:
        site_js.write_text(new_js, encoding="utf-8", newline="")
    if html_changed:
        changelog_html.write_text(new_html, encoding="utf-8", newline="")
    if sm_changed:
        sitemap.write_text(new_sitemap, encoding="utf-8", newline="")
    if vj_changed and new_vj is not None:
        version_json.write_text(new_vj, encoding="utf-8", newline="")

    # 顺序约束：先落盘 changelog.html 等文件，再统一同步 HTML 静态兜底文本与 JSON-LD softwareVersion
    jsonld_files = patch_html_jsonld_versions(website_dir, target_ver, dry_run=False)
    for fn in jsonld_files:
        rel = f"website/{fn}"
        if rel not in changed_files:
            changed_files.append(rel)
    if jsonld_files:
        print(f"JSON-LD softwareVersion：已同步 {', '.join(jsonld_files)} → {target_ver}")
    else:
        print("JSON-LD softwareVersion：已是最新")

    fallback_script = repo_root / "scripts" / "sync_web_version_fallbacks.py"
    if fallback_script.is_file():
        fb = subprocess.run(
            [sys.executable, str(fallback_script), "--apply"],
            cwd=str(repo_root),
            capture_output=True,
            text=True,
            encoding="utf-8",
            errors="replace",
        )
        if fb.returncode != 0:
            raise RuntimeError(f"sync_web_version_fallbacks.py --apply 失败：\n{fb.stdout}\n{fb.stderr}")
        vc = subprocess.run(
            [sys.executable, str(fallback_script), "--check"],
            cwd=str(repo_root),
            capture_output=True,
            text=True,
            encoding="utf-8",
            errors="replace",
        )
        if vc.returncode != 0:
            raise RuntimeError(f"HTML 静态兜底复核未通过：\n{vc.stdout}\n{vc.stderr}")
        print("website/*.html 静态兜底文本：同步与复核通过")

    preview_url = None
    deployed = False
    if not no_deploy:
        preview_url = deploy_pages(website_dir=website_dir, repo_root=repo_root, dry_run=False)
        deployed = True

    live_problems: list[str] = []
    if verify_live or deployed:
        live_problems = verify_live_site(target_ver, target_code, preview_url=preview_url)
        for prob in live_problems:
            print(f"[WARN] {prob}")

    return {
        "version": target_ver,
        "versionCode": target_code,
        "changedFiles": sorted(set(changed_files)),
        "addedChangelog": [e["ver"] for e in missing],
        "repairedHeaders": rep_headers,
        "repairedBodies": rep_bodies,
        "deployed": deployed,
        "previewUrl": preview_url,
        "liveProblems": live_problems,
    }


def main(argv: list[str] | None = None) -> int:
    rc.configure_utf8_stdio()
    ap = argparse.ArgumentParser(description="同步官网版本、更新日志、JSON-LD 与 sitemap，并可选部署到 Cloudflare Pages")
    ap.add_argument("--dry-run", action="store_true", help="只打印将产生的改动，不写文件、不部署")
    ap.add_argument("--no-deploy", action="store_true", help="只同步本地官网文件，不部署")
    ap.add_argument("--version", help="显式指定目标版本号（默认读取 build.gradle.kts）")
    ap.add_argument("--version-code", type=int, help="显式指定目标 versionCode（默认读取 build.gradle.kts）")
    ap.add_argument("--repair-changelog", action="store_true", help="修复 changelog.html 中退化的 <div> 标题与历史空壳条目")
    ap.add_argument("--update-version-json", action="store_true", help="同步 website/version.json（仅在正式发版后使用）")
    ap.add_argument("--allow-unreleased", action="store_true", help="允许在尚未打 tag 时更新 website/version.json")
    ap.add_argument("--verify-live", action="store_true", help="核验线上 https://shangke.asia/ 与 version.json")
    args = ap.parse_args(argv)

    try:
        result = sync_website(
            version=args.version,
            version_code=args.version_code,
            dry_run=args.dry_run,
            no_deploy=args.no_deploy,
            repair_changelog=args.repair_changelog,
            update_version_json=args.update_version_json,
            allow_unreleased=args.allow_unreleased,
            verify_live=args.verify_live,
        )
    except (RuntimeError, ValueError, OSError) as exc:
        print(f"[FAIL] {exc}", file=sys.stderr)
        return 1

    if args.verify_live and result.get("liveProblems"):
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
