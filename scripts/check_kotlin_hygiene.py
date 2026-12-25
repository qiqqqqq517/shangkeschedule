#!/usr/bin/env python3
"""Kotlin 生产代码工程卫生门禁：防止大文件反弹、无托管协程与阻塞/广播泄漏回流。"""
import argparse
from pathlib import Path
import re
import sys

SRC_DIRS = (
    "androidApp/src/main/kotlin",
    "desktopApp/src/main/kotlin",
    "shared/src/commonMain/kotlin",
    "shared/src/androidMain/kotlin",
    "shared/src/iosMain/kotlin",
    "shared/src/jvmMain/kotlin",
    "shared/src/jvmCommonMain/kotlin",
)

MAX_FILE_LINES = 1000

# 仅允许已逐项论证、保留最小范围的 runBlocking（新文件禁止无理由新增）
RUN_BLOCKING_ALLOWLIST = {
    "androidApp/src/main/kotlin/com/shangkeschedule/service/notification/morning/MorningAlarmCoordinator.kt",
    "androidApp/src/main/kotlin/com/shangkeschedule/service/notification/morning/MorningAlarmDisableCleanup.kt",
    "androidApp/src/main/kotlin/com/shangkeschedule/service/notification/receiver/ReminderAlarmReceiver.kt",
    "androidApp/src/main/kotlin/com/shangkeschedule/widget/courselist/CourseListRemoteViewsService.kt",
    "shared/src/androidMain/kotlin/com/shangkeschedule/ui/schoolselection/web/WebViewRequestInterceptor.kt",
}

GO_ASYNC_ALLOWLIST = {
    "androidApp/src/main/kotlin/com/shangkeschedule/service/BroadcastReceiverAsync.kt",
}

EXCEPTION_HANDLER_RE = re.compile(r"\b(appCoroutineExceptionHandler|CoroutineExceptionHandler)\b")
HANDLER_VAR_RE = re.compile(
    r"\b(?:val|var)\s+([A-Za-z_]\w*)\b[^=\n]*=.*\b(?:appCoroutineExceptionHandler|CoroutineExceptionHandler)\b"
)
RAW_SCOPE_RE = re.compile(r"(?<!remember)\bCoroutineScope\s*\(")
RUN_BLOCKING_RE = re.compile(r"\brunBlocking\s*[({]")
GO_ASYNC_RE = re.compile(r"\bgoAsync\s*\(")
GLOBAL_SCOPE_RE = re.compile(r"\bGlobalScope\b")
COMMENT_PREFIXES = ("//", "*", "/*")


def strip_inline_comment(line: str) -> str:
    """移除行尾 // 注释与双引号字符串字面量，避免注释和内嵌脚本误报。"""
    no_str = re.sub(r'"(?:\\.|[^"\\])*"', '""', line)
    return re.sub(r"//.*", "", no_str)


def has_exception_handler(lines: list[str], line_index: int) -> bool:
    """检查 CoroutineScope(...) 调用窗内是否直接或通过局部 handler 变量挂载了异常处理器。"""
    window = "\n".join(strip_inline_comment(lines[j]) for j in range(line_index, min(len(lines), line_index + 5)))
    if EXCEPTION_HANDLER_RE.search(window):
        return True
    for j in range(max(0, line_index - 8), line_index):
        prev = lines[j].strip()
        if not prev or prev.startswith(COMMENT_PREFIXES):
            continue
        match = HANDLER_VAR_RE.search(strip_inline_comment(lines[j]))
        if match and re.search(rf"\b{re.escape(match.group(1))}\b", window):
            return True
    return False


def scan_file(path: Path, rel: str) -> list[str]:
    errors: list[str] = []
    text = path.read_text(encoding="utf-8", errors="replace")
    lines = text.splitlines()

    if len(lines) > MAX_FILE_LINES:
        errors.append(f"{rel}: 文件行数 {len(lines)} 超过上限 {MAX_FILE_LINES}，请按职责拆分")

    for i, raw in enumerate(lines, 1):
        stripped = raw.strip()
        if not stripped or stripped.startswith(COMMENT_PREFIXES):
            continue
        code = strip_inline_comment(raw)

        if RUN_BLOCKING_RE.search(code) and rel not in RUN_BLOCKING_ALLOWLIST:
            errors.append(f"{rel}:{i}: 禁止新增 runBlocking（如确需桥接同步锁请在门禁白名单中说明原因）")

        if GO_ASYNC_RE.search(code) and rel not in GO_ASYNC_ALLOWLIST:
            errors.append(f"{rel}:{i}: 请统一使用 BroadcastReceiver.launchAsync 替代裸 goAsync()")

        if GLOBAL_SCOPE_RE.search(code):
            errors.append(f"{rel}:{i}: 禁止使用 GlobalScope，请使用受托管的 CoroutineScope")

        if RAW_SCOPE_RE.search(code):
            if not has_exception_handler(lines, i - 1):
                errors.append(f"{rel}:{i}: CoroutineScope(...) 缺少 appCoroutineExceptionHandler / CoroutineExceptionHandler")

    return errors


def check_repo(root: Path) -> tuple[int, list[str]]:
    checked = 0
    errors: list[str] = []
    for src_dir in SRC_DIRS:
        base = root / src_dir
        if not base.exists():
            continue
        for kt in sorted(base.rglob("*.kt")):
            rel = kt.relative_to(root).as_posix()
            checked += 1
            errors.extend(scan_file(kt, rel))
    return checked, errors


def main(argv=None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=Path.cwd(), help="仓库根目录")
    parser.add_argument("--quiet", action="store_true", help="仅在失败时输出详情")
    args = parser.parse_args(argv)

    checked, errors = check_repo(args.root.resolve())
    if errors:
        print(f"[kotlin-hygiene] FAIL {len(errors)} 项问题（扫描 {checked} 个生产文件）")
        for err in errors:
            print("  " + err)
        return 1
    if not args.quiet:
        print(f"[kotlin-hygiene] PASS（扫描 {checked} 个生产文件）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
