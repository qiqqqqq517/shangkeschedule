import os
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import release_common as rc


class ReleaseCommonTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory(prefix="shangke-release-common-")
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name)

    def test_resolve_archive_dir_prefers_modern_and_falls_back_to_legacy(self):
        repo = self.root / "shangkeschedule"
        repo.mkdir()
        legacy = self.root / "正式版-arm64"
        legacy.mkdir()
        with patch.dict(os.environ, {}, clear=False):
            os.environ.pop("SHANGKE_RELEASE_ARCHIVE_DIR", None)
            self.assertEqual(rc.resolve_archive_dir(repo), legacy)
            modern = self.root / "releases" / "arm64"
            modern.mkdir(parents=True)
            self.assertEqual(rc.resolve_archive_dir(repo), modern)

    def test_resolve_archive_dir_honors_env_override(self):
        repo = self.root / "shangkeschedule"
        repo.mkdir()
        custom = self.root / "custom-archive"
        with patch.dict(os.environ, {"SHANGKE_RELEASE_ARCHIVE_DIR": str(custom)}):
            self.assertEqual(rc.resolve_archive_dir(repo), custom.resolve())

    def test_gradle_version_read_bump_and_write(self):
        gradle = self.root / "build.gradle.kts"
        gradle.write_text('android {\n    defaultConfig {\n        versionCode = 583\n        versionName = "4.84.0"\n    }\n}\n', encoding="utf-8")
        vn, vc = rc.read_gradle_version(gradle)
        self.assertEqual((vn, vc), ("4.84.0", 583))
        self.assertEqual(rc.bump_semver(vn, vc, "patch"), ("4.84.1", 584))
        self.assertEqual(rc.bump_semver(vn, vc, "minor"), ("4.85.0", 584))
        self.assertEqual(rc.bump_semver(vn, vc, "major"), ("5.0.0", 584))
        rc.write_gradle_version("4.85.0", 584, gradle)
        self.assertEqual(rc.read_gradle_version(gradle), ("4.85.0", 584))

    def test_extract_changelog_section_handles_middle_and_tail(self):
        text = (
            "# Changelog\n\n"
            "### v4.84.0（2026-12-21）· 发布说明\n\n- 项一\n\n"
            "### v4.83.4 (2026-11-22) · 发布说明\n\n- 项二\n"
        )
        s1 = rc.extract_changelog_section(text, "4.84.0")
        self.assertIn("- 项一", s1)
        self.assertNotIn("v4.83.4", s1)
        s2 = rc.extract_changelog_section(text, "v4.83.4")
        self.assertIn("- 项二", s2)
        self.assertEqual(rc.extract_changelog_section(text, "9.9.9"), "")

    def test_verify_apk_set_passes_on_valid_three_apks(self):
        apk_dir = self.root / "apks"
        apk_dir.mkdir()
        for abi in rc.EXPECTED_ABIS:
            (apk_dir / f"shangke-v4.84.0-{abi}-release.apk").write_bytes(f"apk-{abi}".encode())

        def fake_run(cmd, timeout=120):
            target = Path(cmd[-1]).name
            abi = target.split("4.84.0-")[1].replace("-release.apk", "")
            if "badging" in cmd:
                out = f"package: name='com.shangkeschedule' versionCode='583' versionName='4.84.0'\nnative-code: '{abi}'\n"
            else:
                out = (
                    "Verified using v2 scheme (APK Signature Scheme v2): true\n"
                    f"Signer #1 certificate SHA-256 digest: {rc.PROD_CERT_SHA256}\n"
                )
            return subprocess.CompletedProcess(cmd, 0, out, "")

        with patch.object(rc, "_run_tool", side_effect=fake_run):
            results, errors = rc.verify_apk_set(apk_dir, "4.84.0", 583, "aapt2", "apksigner")
        self.assertEqual(errors, [])
        self.assertEqual(len(results), 3)
        self.assertTrue(all(r.ok for r in results))

    def test_verify_apk_set_rejects_bad_cert_multi_abi_and_extra_apk(self):
        apk_dir = self.root / "apks-bad"
        apk_dir.mkdir()
        for abi in rc.EXPECTED_ABIS:
            (apk_dir / f"shangke-v4.84.0-{abi}-release.apk").write_bytes(b"data")
        (apk_dir / "shangke-v4.84.0-universal-debug.apk").write_bytes(b"extra")

        def fake_run(cmd, timeout=120):
            if "badging" in cmd:
                out = "package: name='com.shangkeschedule' versionCode='582' versionName='4.84.0'\nnative-code: 'arm64-v8a' 'x86_64'\n"
            else:
                out = (
                    "Verified using v2 scheme (APK Signature Scheme v2): false\n"
                    "Signer #1 certificate SHA-256 digest: " + "0" * 64 + "\n"
                )
            return subprocess.CompletedProcess(cmd, 0, out, "")

        with patch.object(rc, "_run_tool", side_effect=fake_run):
            _, errors = rc.verify_apk_set(apk_dir, "4.84.0", 583, "aapt2", "apksigner")
        joined = "\n".join(errors)
        self.assertIn("额外混包", joined)
        self.assertIn("versionCode 不一致", joined)
        self.assertIn("native-code 数量不是 1", joined)
        self.assertIn("v2 验证未通过", joined)
        self.assertIn("生产证书 SHA-256 不一致", joined)


if __name__ == "__main__":
    unittest.main()
