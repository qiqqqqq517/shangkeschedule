import io
import json
import sys
import tempfile
import unittest
import urllib.error
from pathlib import Path
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import check_release_body as crb


class FakeResp(io.BytesIO):
    def __enter__(self):
        return self

    def __exit__(self, *exc):
        return False


class CheckReleaseBodyTest(unittest.TestCase):
    def test_compare_bodies_passes_when_exact_match(self):
        body = "### v4.84.0（2026-12-21）· 发布说明\n\n- 修复问题"
        self.assertEqual(crb.compare_bodies(body, body + "\r\n"), [])

    def test_compare_bodies_rejects_mojibake_and_replacement_char(self):
        local = "### v4.84.0（2026-12-21）· 发布说明\n\n- 正常中文"
        garbled = "### v4.84.0（2026-12-21）· 发布说明\n\n- 姝ｅ父涓枃乱码膨胀多出汉字"
        problems = crb.compare_bodies(local, garbled)
        self.assertTrue(any("不一致" in p for p in problems))
        self.assertTrue(any("CJK 计数膨胀" in p for p in problems))
        self.assertTrue(any("U+FFFD" in p for p in crb.compare_bodies(local, local + "\ufffd")))

    def test_remote_body_prefers_gh_draft_support(self):
        with patch.object(crb, "_remote_body_via_gh", return_value=("草稿正文", True)) as via_gh, \
             patch.object(crb, "_remote_body_via_rest") as via_rest:
            self.assertEqual(crb.remote_body("v4.84.0"), "草稿正文")
        via_gh.assert_called_once_with("v4.84.0")
        via_rest.assert_not_called()

    def test_remote_body_rest_falls_back_to_draft_list_on_404(self):
        draft_list = [{"tag_name": "v4.84.0", "draft": True, "body": "REST 草稿正文"}]

        def fake_urlopen(req, timeout=30):
            if "/releases/tags/" in req.full_url:
                raise urllib.error.HTTPError(req.full_url, 404, "Not Found", {}, None)
            return FakeResp(json.dumps(draft_list).encode("utf-8"))

        with patch.object(crb, "_remote_body_via_gh", return_value=None), \
             patch.object(crb, "gh_token", return_value="dummy-token"), \
             patch.object(crb.urllib.request, "urlopen", side_effect=fake_urlopen):
            self.assertEqual(crb.remote_body("v4.84.0"), "REST 草稿正文")

    def test_local_file_mode_passes_offline(self):
        with tempfile.TemporaryDirectory() as tmp:
            cl = Path(tmp) / "CHANGELOG.md"
            body = "### v4.84.0（2026-12-21）· 发布说明\n\n- 验证通过"
            cl.write_text(body + "\n", encoding="utf-8")
            notes = Path(tmp) / "notes.md"
            notes.write_text(body, encoding="utf-8")
            with patch.object(crb, "CHANGELOG", cl):
                self.assertEqual(crb.main(["v4.84.0", "--local-file", str(notes)]), 0)


if __name__ == "__main__":
    unittest.main()
