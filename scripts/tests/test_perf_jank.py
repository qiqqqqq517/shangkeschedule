"""验证 PF6 掉帧采集脚本的场景解析、gfxinfo 解析与基线回归判定。"""
import json
from pathlib import Path
import sys
import tempfile
import unittest

SCRIPTS_DIR = Path(__file__).resolve().parents[1]
if str(SCRIPTS_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPTS_DIR))

import perf_jank

SAMPLE_GFXINFO = """
Total frames rendered: 1200
Janky frames: 30 (2.50%)
50th percentile: 6ms
90th percentile: 10ms
95th percentile: 12ms
99th percentile: 24ms
Number Missed Vsync: 8
Number Slow draw: 5
Number Slow bitmap uploads: 1
"""


class PerfJankTest(unittest.TestCase):
    def test_parse_complete_gfxinfo(self):
        parsed = perf_jank.parse(SAMPLE_GFXINFO)
        self.assertEqual(parsed["total"], 1200)
        self.assertEqual(parsed["janky"], 30)
        self.assertEqual(parsed["janky_pct"], 2.5)
        self.assertEqual(parsed["p50"], 6)
        self.assertEqual(parsed["p90"], 10)
        self.assertEqual(parsed["p95"], 12)
        self.assertEqual(parsed["p99"], 24)
        self.assertEqual(parsed["missed_vsync"], 8)
        self.assertEqual(parsed["slow_draw"], 5)
        self.assertEqual(parsed["slow_bitmap"], 1)

    def test_parse_empty_gfxinfo_returns_nones(self):
        parsed = perf_jank.parse("")
        self.assertIsNone(parsed["total"])
        self.assertIsNone(parsed["janky_pct"])
        self.assertIsNone(parsed["p99"])

    def test_parse_scene_targets_default_and_aliases(self):
        default_targets = perf_jank.parse_scene_targets()
        self.assertEqual(len(default_targets), 6)
        self.assertIn(("冰川", "课表"), default_targets)
        self.assertIn(("松雾", "今日"), default_targets)
        self.assertIn(("墨卷", "课表"), default_targets)

        self.assertEqual(
            perf_jank.parse_scene_targets("松雾-课表"),
            [("松雾", "课表")],
        )
        self.assertEqual(
            perf_jank.parse_scene_targets("柔绘-课表,书卷-今日"),
            [("松雾", "课表"), ("墨卷", "今日")],
        )
        self.assertEqual(perf_jank.parse_scene_targets("不存在-课表"), [])

    def test_check_against_baseline_missing_file_returns_true(self):
        with tempfile.TemporaryDirectory(prefix="shangke-perf-") as tmp:
            missing = Path(tmp) / "missing.json"
            self.assertTrue(perf_jank.check_against_baseline({"scenes": []}, str(missing)))

    def test_check_against_baseline_accepts_stable_and_legacy_names(self):
        with tempfile.TemporaryDirectory(prefix="shangke-perf-") as tmp:
            baseline = Path(tmp) / "baseline.json"
            baseline.write_text(
                json.dumps(
                    {
                        "scenes": [
                            {"theme": "柔绘", "tab": "课表", "janky_pct": 2.5, "p99": 25},
                        ]
                    },
                    ensure_ascii=False,
                ),
                encoding="utf-8",
            )
            payload = {
                "scenes": [
                    {"theme": "松雾", "tab": "课表", "janky_pct": 3.0, "p99": 28},
                    {"theme": "墨卷", "tab": "今日", "janky_pct": 1.0, "p99": 15},
                ]
            }
            self.assertTrue(perf_jank.check_against_baseline(payload, str(baseline)))

    def test_check_against_baseline_detects_janky_regression(self):
        with tempfile.TemporaryDirectory(prefix="shangke-perf-") as tmp:
            baseline = Path(tmp) / "baseline.json"
            baseline.write_text(
                json.dumps(
                    {
                        "scenes": [
                            {"theme": "冰川", "tab": "课表", "janky_pct": 2.0, "p99": 20},
                        ]
                    },
                    ensure_ascii=False,
                ),
                encoding="utf-8",
            )
            payload = {
                "scenes": [
                    {"theme": "冰川", "tab": "课表", "janky_pct": 5.0, "p99": 20},
                ]
            }
            self.assertFalse(perf_jank.check_against_baseline(payload, str(baseline)))

    def test_check_against_baseline_detects_p99_regression(self):
        with tempfile.TemporaryDirectory(prefix="shangke-perf-") as tmp:
            baseline = Path(tmp) / "baseline.json"
            baseline.write_text(
                json.dumps(
                    {
                        "scenes": [
                            {"theme": "墨卷", "tab": "今日", "janky_pct": 2.0, "p99": 20},
                        ]
                    },
                    ensure_ascii=False,
                ),
                encoding="utf-8",
            )
            payload = {
                "scenes": [
                    {"theme": "墨卷", "tab": "今日", "janky_pct": 2.1, "p99": 26},
                ]
            }
            self.assertFalse(perf_jank.check_against_baseline(payload, str(baseline)))


if __name__ == "__main__":
    unittest.main()
