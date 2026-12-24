import json
import sys
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import bump_version as bv
import sync_website as sw


SAMPLE_CHANGELOG_MD = """# Changelog

### v4.85.0（2026-12-25）· 发布说明

#### 桌面小组件

- 跨天刷新改为先同步再重绘。
  这是续行说明。

#### 外观

- **主题升级**：微调对比度与边框。

#### 构建

- versionCode 584，versionName 4.85.0。

### v4.84.0（2026-12-21）· 无序与自然段说明

#### 功能

这里是自然段正文。

1. **第一步**：复制提示词。
2. **第二步**：粘贴导入。
"""


class SyncWebsiteAndBumpTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory(prefix="shangke-sync-web-")
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name)

    def test_parse_changelog_handles_custom_sections_paragraphs_and_numbered_lists(self):
        md = self.root / "CHANGELOG.md"
        md.write_text(SAMPLE_CHANGELOG_MD, encoding="utf-8")
        entries = sw.parse_changelog(md)
        self.assertEqual([e["ver"] for e in entries], ["4.85.0", "4.84.0"])

        html_new = sw.gen_tl_item(entries[0])
        self.assertIn('<h2 class="tl-h"><span class="tl-ver">v4.85.0</span>', html_new)
        self.assertIn("桌面小组件", html_new)
        self.assertIn("这是续行说明。", html_new)
        self.assertIn("tag-ui", html_new)
        self.assertNotIn("versionCode 584", html_new)

        html_para = sw.gen_tl_item(entries[1])
        self.assertIn("这里是自然段正文。", html_para)
        self.assertIn("<b>第一步</b>：复制提示词。", html_para)

    def test_repair_changelog_fixes_div_headers_and_empty_bodies(self):
        md = self.root / "CHANGELOG.md"
        md.write_text(SAMPLE_CHANGELOG_MD, encoding="utf-8")
        entries = sw.parse_changelog(md)

        ch_html = self.root / "changelog.html"
        ch_html.write_text(
            '<ol>\n'
            '        <li><a href="#v4840">v4.84.0 · 无序与自然段说明</a></li>\n'
            '        <li><a href="#v4000">v4.0.0 · 仅在目录存在的历史版本</a></li>\n'
            '</ol>\n'
            '<div class="timeline doc-body" style="max-width:none">\n\n'
            '      <div class="tl-item reveal" id="v4840">\n'
            '        <div><span class="tl-ver">v4.84.0</span><span class="tl-date">2026-12-21</span></div>\n'
            '        <div class="tl-body">\n\n'
            '        </div>\n'
            '      </div>\n\n'
            '      <div class="tl-item reveal" id="v4000">\n'
            '        <h2 class="tl-h"><span class="tl-ver">v4.0.0</span><span class="tl-date">2026-01-01</span></h2>\n'
            '        <div class="tl-body">\n'
            '        </div>\n'
            '      </div>\n'
            '</div>\n',
            encoding="utf-8",
        )
        updated, missing, rep_headers, rep_bodies = sw.patch_changelog_html(entries, ch_html, repair=True)
        self.assertEqual([m["ver"] for m in missing], ["4.85.0"])
        self.assertEqual(rep_headers, 1)
        self.assertEqual(rep_bodies, 2)
        self.assertNotIn('<div><span class="tl-ver">', updated)
        self.assertIn("这里是自然段正文。", updated)
        self.assertIn("仅在目录存在的历史版本", updated)

    def test_patch_html_jsonld_updates_software_version_only(self):
        web = self.root / "website"
        web.mkdir()
        (web / "index.html").write_text(
            '<script type="application/ld+json">\n'
            '{"@type": "SoftwareApplication", "softwareVersion": "4.78.12", "name": "上课"}\n'
            '</script>\n'
            '<script type="application/ld+json">\n'
            '{"@type": "BreadcrumbList", "itemListElement": []}\n'
            '</script>\n',
            encoding="utf-8",
        )
        changed = sw.patch_html_jsonld_versions(web, "4.85.0", dry_run=False)
        self.assertEqual(changed, ["index.html"])
        text = (web / "index.html").read_text(encoding="utf-8")
        self.assertIn('"softwareVersion": "4.85.0"', text)
        self.assertNotIn("4.78.12", text)

    def test_sync_website_refuses_unreleased_version_json_without_flag(self):
        (self.root / "androidApp").mkdir()
        (self.root / "androidApp" / "build.gradle.kts").write_text(
            'versionCode = 584\nversionName = "4.85.0"\n', encoding="utf-8"
        )
        (self.root / "CHANGELOG.md").write_text(SAMPLE_CHANGELOG_MD, encoding="utf-8")
        web = self.root / "website"
        (web / "assets" / "js").mkdir(parents=True)
        (web / "assets" / "js" / "site.js").write_text(
            "const SITE = {\n  version: '4.84.0',\n  versionCode: '583',\n};\n", encoding="utf-8"
        )
        (web / "changelog.html").write_text(
            '<ol>\n</ol>\n<div class="timeline doc-body" style="max-width:none">\n</div>\n', encoding="utf-8"
        )
        (web / "sitemap.xml").write_text("<urlset><url><lastmod>2026-12-01</lastmod></url></urlset>", encoding="utf-8")
        (web / "version.json").write_text(json.dumps({"versionCode": 583, "versionName": "4.84.0"}), encoding="utf-8")

        with patch.object(sw, "git_has_release_tag", return_value=False):
            with self.assertRaisesRegex(RuntimeError, "未找到已发布标签"):
                sw.sync_website(no_deploy=True, update_version_json=True, repo_root=self.root)

            sw.sync_website(no_deploy=True, update_version_json=True, allow_unreleased=True, repo_root=self.root)
        vj = json.loads((web / "version.json").read_text(encoding="utf-8"))
        self.assertEqual(vj["versionName"], "4.85.0")
        self.assertEqual(vj["versionCode"], 584)

    def test_bump_readme_badge(self):
        readme = self.root / "README.md"
        readme.write_text("![Version](https://img.shields.io/badge/version-4.84.0-blueviolet)\n", encoding="utf-8")
        updated, changed = bv.patch_readme_badge("4.85.0", readme)
        self.assertTrue(changed)
        self.assertIn("badge/version-4.85.0-blueviolet", updated)


if __name__ == "__main__":
    unittest.main()
