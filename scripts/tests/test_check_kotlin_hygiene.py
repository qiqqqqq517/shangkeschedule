"""验证 Kotlin 工程卫生静态门禁脚本的核心拦截与放行规则。"""
from pathlib import Path
import sys
import tempfile
import unittest

SCRIPTS_DIR = Path(__file__).resolve().parents[1]
if str(SCRIPTS_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPTS_DIR))

import check_kotlin_hygiene as hygiene


class CheckKotlinHygieneTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory(prefix="shangke-hygiene-test-")
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)

    def write_kt(self, rel: str, content: str) -> Path:
        target = self.root / rel
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(content, encoding="utf-8")
        return target

    def test_clean_scope_with_exception_handler_passes(self):
        self.write_kt(
            "shared/src/commonMain/kotlin/com/shangkeschedule/Clean.kt",
            """
            private val scope = CoroutineScope(
                SupervisorJob() + Dispatchers.IO + appCoroutineExceptionHandler("Clean")
            )
            """,
        )
        checked, errors = hygiene.check_repo(self.root)
        self.assertEqual(checked, 1)
        self.assertEqual(errors, [])

    def test_remember_coroutine_scope_is_ignored(self):
        self.write_kt(
            "shared/src/commonMain/kotlin/com/shangkeschedule/Ui.kt",
            "val scope = rememberCoroutineScope()\n",
        )
        _, errors = hygiene.check_repo(self.root)
        self.assertEqual(errors, [])

    def test_unmanaged_coroutine_scope_is_rejected(self):
        self.write_kt(
            "shared/src/commonMain/kotlin/com/shangkeschedule/Bad.kt",
            "private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)\n",
        )
        _, errors = hygiene.check_repo(self.root)
        self.assertEqual(len(errors), 1)
        self.assertIn("CoroutineExceptionHandler", errors[0])

    def test_new_run_blocking_is_rejected(self):
        self.write_kt(
            "androidApp/src/main/kotlin/com/shangkeschedule/BadReceiver.kt",
            "fun onReceive() { runBlocking { } }\n",
        )
        _, errors = hygiene.check_repo(self.root)
        self.assertEqual(len(errors), 1)
        self.assertIn("runBlocking", errors[0])

    def test_raw_go_async_outside_helper_is_rejected(self):
        self.write_kt(
            "androidApp/src/main/kotlin/com/shangkeschedule/RawReceiver.kt",
            "fun onReceive() { val pending = goAsync() }\n",
        )
        _, errors = hygiene.check_repo(self.root)
        self.assertEqual(len(errors), 1)
        self.assertIn("launchAsync", errors[0])

    def test_scope_referencing_preceding_handler_variable_passes(self):
        self.write_kt(
            "androidApp/src/main/kotlin/com/shangkeschedule/service/Helper.kt",
            """
            val handler = CoroutineExceptionHandler { _, _ -> }
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + handler)
            """,
        )
        _, errors = hygiene.check_repo(self.root)
        self.assertEqual(errors, [])

    def test_unmanaged_scope_after_unused_handler_is_rejected(self):
        self.write_kt(
            "androidApp/src/main/kotlin/com/shangkeschedule/service/BadHelper.kt",
            """
            val handler = CoroutineExceptionHandler { _, _ -> }
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            """,
        )
        _, errors = hygiene.check_repo(self.root)
        self.assertEqual(len(errors), 1)
        self.assertIn("CoroutineExceptionHandler", errors[0])

    def test_file_over_1000_lines_is_rejected(self):
        self.write_kt(
            "shared/src/commonMain/kotlin/com/shangkeschedule/Huge.kt",
            "val a = 1\n" * 1001,
        )
        _, errors = hygiene.check_repo(self.root)
        self.assertEqual(len(errors), 1)
        self.assertIn("超过上限 1000", errors[0])

    def test_ios_main_is_scanned(self):
        self.write_kt(
            "shared/src/iosMain/kotlin/com/shangkeschedule/IosBad.kt",
            "private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)\n",
        )
        checked, errors = hygiene.check_repo(self.root)
        self.assertEqual(checked, 1)
        self.assertEqual(len(errors), 1)
        self.assertIn("IosBad.kt", errors[0])

    def test_global_scope_is_rejected(self):
        self.write_kt(
            "shared/src/commonMain/kotlin/com/shangkeschedule/Leaky.kt",
            "fun start() { GlobalScope.launch { } }\n",
        )
        _, errors = hygiene.check_repo(self.root)
        self.assertEqual(len(errors), 1)
        self.assertIn("GlobalScope", errors[0])

    def test_global_scope_in_comment_or_string_is_ignored(self):
        self.write_kt(
            "shared/src/commonMain/kotlin/com/shangkeschedule/SafeNote.kt",
            """
            // GlobalScope.launch { }
            val note = "avoid GlobalScope"
            """,
        )
        _, errors = hygiene.check_repo(self.root)
        self.assertEqual(errors, [])


if __name__ == "__main__":
    unittest.main()
