import subprocess
import sys
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import release as rel
import release_common as rc


class ReleaseCliTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory(prefix="shangke-release-cli-")
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name)

    def test_update_archive_readme_is_idempotent(self):
        readme = self.root / "README.md"
        readme.write_text("# 归档\n\n## 当前内容\n\n- `old.apk`\n", encoding="utf-8")
        first = rel.update_archive_readme(
            readme,
            apk_name="shangke-v4.85.0-arm64-v8a-release.apk",
            size=5375100,
            version="4.85.0",
            version_code=584,
            sha256="a" * 64,
            date_str="2026-12-25",
        )
        second = rel.update_archive_readme(
            readme,
            apk_name="shangke-v4.85.0-arm64-v8a-release.apk",
            size=5375100,
            version="4.85.0",
            version_code=584,
            sha256="a" * 64,
            date_str="2026-12-25",
        )
        self.assertTrue(first)
        self.assertFalse(second)
        text = readme.read_text(encoding="utf-8")
        self.assertEqual(text.count("shangke-v4.85.0-arm64-v8a-release.apk"), 1)
        self.assertIn("5,375,100 B", text)

    def test_distribution_guard_blocks_when_missing_or_all_failed(self):
        ok, msgs = rel.check_distribution_guard("4.85.0", self.root)
        self.assertFalse(ok)
        self.assertTrue(msgs)

        state = rel.load_state("4.85.0", self.root)
        state["stages"]["distribute"] = {"baidu": {"ok": False}, "quark": {"ok": False}}
        rel.save_state("4.85.0", state, self.root)
        ok, _ = rel.check_distribution_guard("4.85.0", self.root)
        self.assertFalse(ok)

        state["stages"]["distribute"]["quark"] = {"ok": True}
        rel.save_state("4.85.0", state, self.root)
        ok, warns = rel.check_distribution_guard("4.85.0", self.root)
        self.assertTrue(ok)
        self.assertTrue(any("baidu" in w for w in warns))

    def test_verify_remote_assets_checks_count_size_and_digest(self):
        local = [
            rc.ApkCheckResult(
                path="/tmp/a.apk",
                name="shangke-v4.85.0-arm64-v8a-release.apk",
                size=100,
                sha256="1" * 64,
                filename_abi="arm64-v8a",
            )
        ]
        good = {"assets": [{"name": local[0].name, "size": 100, "digest": "sha256:" + "1" * 64}]}
        self.assertEqual(rel._verify_remote_assets(local, good), [])

        bad = {"assets": [{"name": local[0].name, "size": 99, "digest": "sha256:" + "2" * 64}]}
        probs = rel._verify_remote_assets(local, bad)
        self.assertEqual(len(probs), 2)

    def test_push_ref_bounded_falls_back_to_wincred_for_tag(self):
        calls = []

        def fake_run(cmd, cwd=None, env=None, timeout=300):
            calls.append(cmd)
            if cmd[0] == "git":
                return subprocess.CompletedProcess(cmd, 128, "", "fatal: could not read Password for 'https://gitee.com': terminal prompts disabled")
            return subprocess.CompletedProcess(cmd, 0, "[push] OK", "")

        with patch.object(rel, "run_cmd", side_effect=fake_run):
            ok, msg = rel._push_ref_bounded("gitee", "v4.85.0", self.root, is_tag=True)
        self.assertTrue(ok, msg)
        self.assertEqual(len(calls), 2)
        self.assertIn("--tag", calls[1])
        self.assertIn("v4.85.0", calls[1])


if __name__ == "__main__":
    unittest.main()
