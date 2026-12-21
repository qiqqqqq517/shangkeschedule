#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
A1 主题系统收口 · 静态校验器（P1 立规产物）

背景：走查 A1 的核心结论是「组件层不得写主题分支 —— 每个 `if (theme == X)` 都等于
缺了一个 token 或缺了一个角色」。本脚本把这条铁律变成可执行的检查，避免"感觉改好了"。

四项检查（对应方案 §6 的验收指标）：
  C1 组件层主题泄漏    —— ui/** 排除 ui/theme/** 内不得出现主题身份读取
  C2 色调映射单射性    —— 「语义角色 → 主题色调」不得折叠（同角色撞色）
  C3 token 显式覆盖    —— 每套主题的色彩 token 必须显式给 outline / outlineVariant
  C4 primary 单源      —— 不得用 ColorScheme 覆盖 token 的 primary（打补丁对齐）

用法：
  python scripts/check_theme_leak.py                       # 打印报告
  python scripts/check_theme_leak.py --md out.md            # 同时写出 Markdown 报告
  python scripts/check_theme_leak.py --baseline scripts/theme-leak-baseline.json   # 棘轮门禁：违规数不得高于基线
  python scripts/check_theme_leak.py --update-baseline scripts/theme-leak-baseline.json  # 锁定当前计数为基线
  python scripts/check_theme_leak.py --fail                 # 绝对门禁：只要非零就 exit 1

说明：本脚本是**文本级 lint**，不做完整 Kotlin 解析；注释行会被单独归类为「提示」而不计入违规。
棘轮（ratchet）语义：存量违规允许存在，但**不得增加** —— 这样规则可以立即生效而不冻结开发。
"""
import argparse
import re
import sys
from pathlib import Path

# Windows 控制台默认 GBK：报告正文含 ✅/❌ 等字符，print 会抛 UnicodeEncodeError
# 把「门禁报违规」变成「门禁自己崩」，退出码语义被污染（rc=1 与「有违规」同值）。
# 实测本仓只此脚本命中（其余 6 道 check_*.py 不在 stdout 打这些字符）。
if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
if hasattr(sys.stderr, "reconfigure"):
    sys.stderr.reconfigure(encoding="utf-8", errors="replace")

ROOT = Path(__file__).resolve().parent.parent
UI_DIR = ROOT / "shared/src/commonMain/kotlin/com/shangkeschedule/ui"
THEME_DIR = UI_DIR / "theme"

# ---------------------------------------------------------------- C1 组件层主题泄漏

# A 类：主题**分支**（真违规，验收指标要求为 0）
FORBIDDEN_BRANCH = [
    ("LocalIsSoftTheme", "柔绘专用布尔开关"),
    ("LocalIsGlobalSoftTheme", "柔绘专用布尔开关（全局）"),
    ("isClaudePreset", "书卷专用布尔分支"),
    ("isIosPreset", "通透专用布尔分支"),
    ("isSoftPreset", "柔绘专用布尔分支"),
    ("softMaterial", "把主题身份当参数往下传"),
    ("LocalThemePreset.current ==", "按主题身份做相等判断"),
    ("LocalThemePreset.current !=", "按主题身份做不等判断"),
]

# B 类：主题**身份直引**（提示项，需人工判定是"取数据"还是"漏了的 token"）
FORBIDDEN_IDENTITY = [
    ("LocalThemePreset", "读取主题预设（含 import 已排除）"),
    ("AppThemePreset.", "直接引用主题枚举成员"),
]

COMMENT_PREFIXES = ("//", "*", "/*", "*/")

# ---------------------------------------------------------------- B 类豁免登记表
#
# B 类是**提示项**（不是硬指标）：它只说明「这一行读了主题身份」，是否违规需人工判定。
# 2026-10-13 逐项判定 17 处，结论：**全部合法**，属设计文档 §4 承认的
# 「token 表达不了的架构性用法」，分四类：
#
#   1. 结构差异 —— 三主题各自**不同的 Composable 实现**（不是同一组件的参数差异），
#      token 只能表达「值」，表达不了「换一个组件」。例：加载指示器（呼吸点/墨点/分段环）、
#      今日页皮肤（SoftTodaySkin / Ios26TodaySkin / ClaudeTodaySkin）。
#   2. 取数据 —— 读 preset.labelRes 取主题**名称文案**，是数据而非外观分支。
#   3. 算法参数 —— 色块解析需 preset 决定「条带 / 实底」策略（CourseBlockColorUtil）。
#   4. 枚举遍历 / 数据模型 —— 遍历 AppThemePreset.entries 供用户**选择**主题；
#      ViewModel 的 preset 字段是 UI 状态数据；参数透传给上层皮肤与算法。
#
# 登记后，门禁把这 17 处标为「已判定」，只对**新增或超出次数**的 B 类命中告警。
# 按「文件 + 所在函数/类型 + 命中串 + 规范化语句 -> 期望匹配次数」登记：
# 移动代码行号仍可通过；新增相同用途以外的引用或重复次数增加仍需审查。
IDENTITY_REVIEWED = {
    # 1) 结构差异：三主题不同 Composable 实现
    ("shared/src/commonMain/kotlin/com/shangkeschedule/ui/components/AppBasicComponents.kt", "ThemedLoadingIndicator", "LocalThemePreset", "when (LocalThemePreset.current) {"): 1,
    ("shared/src/commonMain/kotlin/com/shangkeschedule/ui/components/AppBasicComponents.kt", "ThemedLoadingIndicator", "AppThemePreset.", "AppThemePreset.SOFT -> SoftBreathingDots(animated = animated, modifier = modifier)"): 1,
    ("shared/src/commonMain/kotlin/com/shangkeschedule/ui/components/AppBasicComponents.kt", "ThemedLoadingIndicator", "AppThemePreset.", "AppThemePreset.CLAUDE -> ClaudeInkDot(animated = animated, modifier = modifier)"): 1,
    ("shared/src/commonMain/kotlin/com/shangkeschedule/ui/today/TodayScheduleScreen.kt", "TodayContent", "AppThemePreset.", "AppThemePreset.SOFT -> SoftTodaySkin"): 1,
    ("shared/src/commonMain/kotlin/com/shangkeschedule/ui/today/TodayScheduleScreen.kt", "TodayContent", "AppThemePreset.", "AppThemePreset.IOS -> Ios26TodaySkin"): 1,
    ("shared/src/commonMain/kotlin/com/shangkeschedule/ui/today/TodayScheduleScreen.kt", "TodayContent", "AppThemePreset.", "AppThemePreset.CLAUDE -> ClaudeTodaySkin"): 1,
    # 2) 取数据：主题名称文案
    ("shared/src/commonMain/kotlin/com/shangkeschedule/ui/feedback/FeedbackScreen.kt", "FeedbackScreen", "LocalThemePreset", "val themeLabel = stringResource(LocalThemePreset.current.labelRes)"): 1,
    # 3) 算法参数：色块条带/实底策略
    ("shared/src/commonMain/kotlin/com/shangkeschedule/ui/schedule/components/CourseBlock.kt", "CourseBlock", "LocalThemePreset", "val themePreset = LocalThemePreset.current"): 1,
    ("shared/src/commonMain/kotlin/com/shangkeschedule/ui/schedule/components/CourseBlockColorUtil.kt", "resolveCourseBlockColors", "AppThemePreset.", "val isStripTheme = themePreset == AppThemePreset.IOS || themePreset == AppThemePreset.SOFT"): 1,
    # 4) 枚举遍历 / 数据模型 / 参数透传
    ("shared/src/commonMain/kotlin/com/shangkeschedule/ui/settings/appearance/AppearanceSettingsScreen.kt", "AppearancePresetSelector", "AppThemePreset.", "AppThemePreset.entries.forEach { preset ->"): 1,
    ("shared/src/commonMain/kotlin/com/shangkeschedule/ui/share/ThemeShareViewModel.kt", "ThemeShareUiState", "AppThemePreset.", "val preset: AppThemePreset = AppThemePreset.default,"): 1,
    ("shared/src/commonMain/kotlin/com/shangkeschedule/ui/share/ThemeShareViewModel.kt", "apply", "AppThemePreset.", "appSettingsRepository.updateThemePreset(AppThemePreset.fromString(content.preset))"): 1,
    ("shared/src/commonMain/kotlin/com/shangkeschedule/ui/schedule/WeeklyScheduleScreen.kt", "ScheduleListViewBlock", "LocalThemePreset", "themePreset = LocalThemePreset.current,"): 1,
    ("shared/src/commonMain/kotlin/com/shangkeschedule/ui/settings/coursemanagement/CourseInstanceListScreen.kt", "CourseInstanceCard", "LocalThemePreset", "themePreset = LocalThemePreset.current,"): 1,
    ("shared/src/commonMain/kotlin/com/shangkeschedule/ui/today/TodayScheduleScreen.kt", "TodayScheduleScreen", "LocalThemePreset", "val themePreset = LocalThemePreset.current"): 1,
    ("shared/src/commonMain/kotlin/com/shangkeschedule/ui/today/TodayScheduleScreen.kt", "TodayContent", "LocalThemePreset", "val themePreset = presetOverride ?: LocalThemePreset.current"): 1,
    ("shared/src/commonMain/kotlin/com/shangkeschedule/ui/today/TodayScheduleScreen.kt", "TodayTomorrowCard", "LocalThemePreset", "themePreset = LocalThemePreset.current"): 1,
}

_DECL_START_RE = re.compile(
    r"^(?:@[A-Za-z0-9_]+(?:\([^)]*\))?\s+)*"
    r"(?:private |internal |public |protected |open |override |abstract |suspend |inline |data |enum |sealed |actual |expect )*"
    r"(?:fun|class|object)\s+(?:<[^>]+>\s*)?(?:[A-Za-z0-9_]+\.)*([A-Za-z0-9_]+)\b"
)


def _normalize_stmt(s: str) -> str:
    return re.sub(r"\s+", " ", s.strip())


def _enclosing_scope_name(lines: list[str], line_idx: int) -> str:
    """定位第 line_idx 行所在的最近具名函数或类型（支持多行签名，忽略注释与字符串内括号）。"""
    scopes: list[tuple[int, str]] = []
    pending_name: str | None = None
    brace_depth = 0
    paren_depth = 0
    in_block_comment = False

    def scan_code(raw: str) -> str:
        nonlocal in_block_comment
        out = []
        i = 0
        n = len(raw)
        in_str = False
        while i < n:
            ch = raw[i]
            nxt = raw[i + 1] if i + 1 < n else ""
            if in_block_comment:
                if ch == "*" and nxt == "/":
                    in_block_comment = False
                    i += 2
                else:
                    i += 1
                continue
            if in_str:
                if ch == "\\" and i + 1 < n:
                    i += 2
                elif ch == '"':
                    in_str = False
                    i += 1
                else:
                    i += 1
                continue
            if ch == "/" and nxt == "/":
                break
            if ch == "/" and nxt == "*":
                in_block_comment = True
                i += 2
                continue
            if ch == '"':
                in_str = True
                i += 1
                continue
            out.append(ch)
            i += 1
        return "".join(out)

    for idx in range(line_idx + 1):
        code = scan_code(lines[idx])
        stripped = code.strip()
        if stripped and (not scopes or brace_depth == scopes[-1][0]) and paren_depth == 0:
            m = _DECL_START_RE.match(stripped)
            if m:
                pending_name = m.group(1)

        if idx == line_idx and pending_name is not None:
            # 行本身处在主构造函数参数列表中（例如 data class Foo(val x = AppThemePreset.default)）
            return pending_name

        for ch in code:
            if ch == "(":
                paren_depth += 1
            elif ch == ")":
                paren_depth = max(0, paren_depth - 1)
            elif ch == "{":
                brace_depth += 1
                if pending_name is not None and paren_depth == 0:
                    scopes.append((brace_depth, pending_name))
                    pending_name = None
            elif ch == "}":
                if scopes and brace_depth == scopes[-1][0]:
                    scopes.pop()
                brace_depth = max(0, brace_depth - 1)
        if pending_name is not None and paren_depth == 0 and "=" in code and "{" not in code:
            # 单行表达式函数或声明已结束，但当前行若非匹配行则丢弃
            if idx < line_idx:
                pending_name = None

    return scopes[-1][1] if scopes else (pending_name or "<top>")


def iter_kt(base: Path, exclude: Path | None = None):
    for p in sorted(base.rglob("*.kt")):
        if exclude is not None and exclude in p.parents:
            continue
        yield p


def _classify(line: str):
    """返回 ('branch'|'identity'|None, 命中的串, 说明)"""
    for tok, note in FORBIDDEN_BRANCH:
        if tok in line:
            return "branch", tok, note
    for tok, note in FORBIDDEN_IDENTITY:
        if tok in line:
            return "identity", tok, note
    return None, None, None


def c1_theme_leak():
    """返回 (branch, identity, mentions, reviewed)。

    - branch   : A 类主题分支（硬指标，必须为 0）
    - identity : B 类主题身份直引中**尚未登记**的（需人工判定）
    - mentions : 注释/文档里的提及（不计）
    - reviewed : B 类中**已在 IDENTITY_REVIEWED 登记**的（已判定为合法，仅展示）
    """
    branch, identity, mentions, reviewed = [], [], [], []
    seen_counts: dict[tuple[str, str, str, str], int] = {}
    for path in iter_kt(UI_DIR, exclude=THEME_DIR):
        rel = path.relative_to(ROOT).as_posix()
        lines = path.read_text(encoding="utf-8").splitlines()
        for i, raw in enumerate(lines, 1):
            s = raw.strip()
            if not s or s.startswith("import "):
                continue
            kind, tok, note = _classify(raw)
            if kind is None:
                continue
            rec = (rel, i, tok, note, s)
            if s.startswith(COMMENT_PREFIXES):
                mentions.append(rec)
            elif kind == "branch":
                branch.append(rec)
            else:
                scope_name = _enclosing_scope_name(lines, i - 1)
                key = (rel, scope_name, tok, _normalize_stmt(s))
                count = seen_counts.get(key, 0) + 1
                seen_counts[key] = count
                expected = IDENTITY_REVIEWED.get(key, 0)
                if count <= expected:
                    reviewed.append(rec)
                else:
                    identity.append(rec)
    return branch, identity, mentions, reviewed


# ---------------------------------------------------------------- C2 色调映射单射性

# 映射函数形态（2026-10-13 修复）：代码已从「扩展函数返回色调枚举」
# （\`fun SettingsEntryTone.toClaudeTone(): ClaudeCellTone = when (this) { ... }\`）重构为
# 「按主题取色对」（\`fun claudeSettingsToneColors(tone: SettingsEntryTone): SettingsToneColors { ... }\`），
# 而旧正则仍按前者匹配 ⇒ **恒定匹配不到任何函数**，C2 表格为空却被算成「硬指标 0」，
# 属「空比较被算成通过」（项目纪律 2026-10-05 第 23 轮）。现按真实形态重写。
TONE_FN_RE = re.compile(
    r"fun\s+(?P<fn>\w*[Tt]one\w*)\s*\(\s*\w+\s*:\s*(?P<enum>\w+)\s*\)\s*:\s*\w+\s*\{",
)
WHEN_TONE_RE = re.compile(r"when\s*\(\s*tone\s*\)\s*\{")
ROLE_PAIR_RE = re.compile(
    r"(?P<enum>\w+)\.(?P<role>\w+)\s*->\s*(?P<val>[^\n]*)",
)
ROLE_ENUM_RE = re.compile(r"enum class\s+(?P<name>\w*EntryTone|\w*Role\w*)\s*(?:\([^)]*\))?\s*\{(?P<body>[^}]*)\}")


def _brace_body(text: str, open_idx: int) -> str:
    """从 '{' 位置开始做花括号配对，返回内部文本（允许嵌套）。"""
    depth, i = 0, open_idx
    while i < len(text):
        if text[i] == "{":
            depth += 1
        elif text[i] == "}":
            depth -= 1
            if depth == 0:
                return text[open_idx + 1 : i]
        i += 1
    return ""


def c2_tone_injectivity():
    """返回 [(文件, 函数[档位], 角色数, 去重外观数, [(角色, 与之撞色的角色, 共用外观)])]

    判据（2026-10-13 重写）：同一主题、同一深浅档内，**两个语义角色不得映射到完全
    相同的外观**（R3 单射性）。外观 = 映射右侧整段表达式归一化后的文本
    （如 SettingsToneColors(Color(0xFF34C759), Color.White)）；行尾注释先剥离，
    否则「同色不同注释」会被误判为不撞色。
    """
    results = []
    for path in iter_kt(UI_DIR):
        text = path.read_text(encoding="utf-8")
        rel = path.relative_to(ROOT).as_posix()
        for m in TONE_FN_RE.finditer(text):
            fn, enum = m.group("fn"), m.group("enum")
            fbody = _brace_body(text, m.end() - 1)
            if not fbody:
                continue
            for wm in WHEN_TONE_RE.finditer(fbody):
                wbody = _brace_body(fbody, wm.end() - 1)
                if not wbody:
                    continue
                # 档位标签：when (tone) 前 40 字符内出现 isDark 即深色档，否则浅色档
                head = fbody[max(0, wm.start() - 40) : wm.start()]
                mode = "dark" if "isDark" in head else "light"
                pairs = []
                for pm in ROLE_PAIR_RE.finditer(wbody):
                    if pm.group("enum") != enum:
                        continue
                    val = pm.group("val").split("//")[0]
                    val = " ".join(val.split())
                    if val:
                        pairs.append((pm.group("role"), val))
                if not pairs:
                    continue
                used, first, dup = [], {}, []
                for role, val in pairs:
                    used.append(val)
                    if val in first:
                        dup.append((role, first[val], val))
                    else:
                        first[val] = role
                results.append((rel, f"{fn}[{mode}]", len(used), len(set(used)), dup))
    return results


def role_enum_size():
    for path in iter_kt(UI_DIR):
        m = ROLE_ENUM_RE.search(path.read_text(encoding="utf-8"))
        if m:
            members = [x.strip() for x in m.group("body").replace("\n", " ").split(",") if x.strip()]
            return m.group("name"), len(members)
    return None, 0


# ---------------------------------------------------------------- C3 token 显式覆盖

TOKEN_CTOR_RE = re.compile(r"(?<![A-Za-z0-9_])AppColorTokens\s*\(")
REQUIRED_EXPLICIT = ("outline", "outlineVariant")


def _call_args(text: str, open_paren_idx: int) -> str:
    """从 '(' 位置开始做括号配对，返回参数文本。"""
    depth, i = 0, open_paren_idx
    while i < len(text):
        if text[i] == "(":
            depth += 1
        elif text[i] == ")":
            depth -= 1
            if depth == 0:
                return text[open_paren_idx + 1 : i]
        i += 1
    return ""


def _enclosing_fn(text: str, idx: int) -> str:
    head = text[:idx]
    ms = list(re.finditer(r"fun\s+(\w+)\s*\(", head))
    return ms[-1].group(1) if ms else "<unknown>"


def c3_token_explicit():
    """只检查"某主题的完整色彩 token 构造器"，返回 [(文件, 构造函数, 缺失的显式字段)]。

    限定在形如 `iosLightAppColorTokens` / `claudeDarkAppColorTokens` 的函数体内，
    避免把 `data class AppColorTokens(...)` 声明、`copy(...)` 等误判为构造点。
    """
    target = re.compile(r"fun\s+((?:ios|claude|soft)?(?:Light|Dark)?AppColorTokens)\s*\(")
    next_fn = re.compile(r"\n(?:@\w+(?:\([^)]*\))?\s*\n)?(?:internal |private |public )?fun ")
    out, seen = [], set()
    for path in iter_kt(UI_DIR):
        text = path.read_text(encoding="utf-8")
        rel = path.relative_to(ROOT).as_posix()
        for fm in target.finditer(text):
            fn = fm.group(1)
            # 函数体边界：到下一个顶层 fun 声明为止（避免窗口内串到别的构造函数）
            nxt = next_fn.search(text, fm.end())
            body = text[fm.start() : nxt.start() if nxt else len(text)]
            cm = TOKEN_CTOR_RE.search(body)
            if cm is None:
                continue  # 纯分发函数（只转调 light/dark），不含 token 字面量
            args = _call_args(body, cm.end() - 1)
            missing = [f for f in REQUIRED_EXPLICIT if not re.search(rf"\b{f}\s*=", args)]
            if missing and (rel, fn) not in seen:
                seen.add((rel, fn))
                out.append((rel, fn, missing))
    return out


# ---------------------------------------------------------------- C4 primary 单源

PRIMARY_PATCH_RE = re.compile(r"primary\s*=\s*(?:\w+\.)?colorScheme\.primary")


def c4_primary_patch():
    out = []
    for path in iter_kt(UI_DIR):
        text = path.read_text(encoding="utf-8")
        rel = path.relative_to(ROOT).as_posix()
        for i, line in enumerate(text.splitlines(), 1):
            if PRIMARY_PATCH_RE.search(line) and not line.strip().startswith(COMMENT_PREFIXES):
                out.append((rel, i, line.strip()))
    return out


# ---------------------------------------------------------------- 指标与基线（棘轮）

def count_scanned_kt() -> int:
    """统计本次实际扫过的 .kt 文件数（UI_DIR 下，排除主题目录）。

    作用：门禁用「扫到几个文件」判定自己是否真的跑起来了。空扫（UI_DIR 不存在 /
    路径写错 / 检出不全）时四项硬指标恰好全为 0，输出与「真的扫干净了」逐字节相同，
    会被读成绿灯 —— 本仓付过学费的一类事故，故必须显式 fail-closed。
    """
    return sum(1 for _ in iter_kt(UI_DIR, exclude=THEME_DIR))


def compute_metrics():
    branch, identity, mentions, reviewed = c1_theme_leak()
    tone = c2_tone_injectivity()
    role_name, role_n = role_enum_size()
    outline = c3_token_explicit()
    patch = c4_primary_patch()
    tone_bad = [t for t in tone if t[3] < t[2]]
    m = {
        # 硬指标（参与棘轮门禁）
        "c1_branch": len(branch),
        "c2_collapse": len(tone_bad),
        "c3_missing": len(outline),
        "c4_patch": len(patch),
        # 提示项（不参与门禁）
        "c1_identity": len(identity),
        "c1_comment": len(mentions),
        # 已登记并判定为合法的 B 类（仅展示，不参与任何门禁）
        "c1_identity_reviewed": len(reviewed),
    }
    m["total"] = m["c1_branch"] + m["c2_collapse"] + m["c3_missing"] + m["c4_patch"]
    m["scanned"] = count_scanned_kt()
    data = {
        "branch": branch, "identity": identity, "mentions": mentions,
        "reviewed": reviewed,
        "tone": tone, "role_name": role_name, "role_n": role_n,
        "outline": outline, "patch": patch,
    }
    return m, data


GATED_KEYS = ("c1_branch", "c2_collapse", "c3_missing", "c4_patch", "total")

# 棘轮比对键 = 硬指标 + c1_identity。
#
# 缺口背景：save_baseline 一直把 c1_identity 写进基线（见下方 payload），
# 而 check_baseline 只遍历 GATED_KEYS ⇒ **写入基线却从不比对**。
# 实测后果：基线记 14、当前 17，漂移 +3 却始终 exit 0。
#
# 为何不把 c1_identity 直接塞进 GATED_KEYS：
#   GATED_KEYS 的语义是「硬指标」，部分调用方/文档按「目标归零」理解它；
#   c1_identity 是**提示项**（需人工判定 —— 其中含按主题选不同 Composable 实现
#   这类 token 表达不了的架构性合法用法），**不宜要求归零**（会误报）。
# 但它必须是**棘轮项**：只允许下降，不得上升。
RATCHET_KEYS = GATED_KEYS + ("c1_identity",)


def load_baseline(path: str):
    """读取基线。返回 (baseline | None, error | None)。

    - 文件不存在 → (None, None)：调用方 **fail-closed**（return 1）。
      曾为 fail-open（静默跳过门禁），与 check_a11y.py 行为相反，已统一为
      fail-closed：门禁悄悄失效比吵一次危险得多。
    - 文件存在但读不出/解析失败 → (None, "原因")：调用方 **fail-closed**，
      因为"门禁悄悄失效"比"门禁吵一次"危险得多（已踩：Windows 编辑器写入 UTF-8 BOM
      会让 json.loads 直接抛错，若当作"缺失"就会被静默跳过）。
    """
    import json
    p = Path(path)
    if not p.exists():
        return None, None
    try:
        # utf-8-sig：容忍 Windows 侧（记事本 / PowerShell）写入的 BOM
        return json.loads(p.read_text(encoding="utf-8-sig")), None
    except Exception as e:  # noqa: BLE001
        return None, str(e)


def save_baseline(path: str, metrics: dict) -> None:
    import json
    from datetime import date
    p = Path(path)
    p.parent.mkdir(parents=True, exist_ok=True)
    payload = {
        "_comment": "A1 主题系统收口 · 棘轮基线。只允许下降；上升即为回归，pre-commit 会拦截。",
        "updated": date.today().isoformat(),
        "counts": {k: metrics[k] for k in RATCHET_KEYS},
    }
    p.write_text(json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"[baseline] 已写入 {p}", file=sys.stderr)


def check_baseline(metrics: dict, baseline: dict) -> list[str]:
    """返回回归项描述；空列表 = 通过。"""
    base = (baseline or {}).get("counts") or {}
    regressions = []
    for k in RATCHET_KEYS:
        if k not in base:
            continue
        if metrics[k] > base[k]:
            regressions.append(f"{k}: {base[k]} → {metrics[k]}（+{metrics[k] - base[k]}）")
    return regressions


# ---------------------------------------------------------------- 报告

def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--md", help="额外写出 Markdown 报告到该路径")
    ap.add_argument("--fail", action="store_true", help="有违规时以退出码 1 结束（绝对门禁）")
    ap.add_argument("--baseline", help="棘轮基线 JSON；违规数高于基线则 exit 1")
    ap.add_argument("--update-baseline", metavar="PATH", help="把当前计数写为基线并退出")
    ap.add_argument("--quiet", action="store_true", help="只输出摘要/回归信息（门禁用）")
    args = ap.parse_args()

    metrics, d = compute_metrics()

    # 空扫即失败（fail-closed）：与 check_a11y.py 同一条纪律。
    # UI_DIR 不存在 / 路径错 / 检出不全时，四项硬指标恰好全为 0，
    # 输出与「真扫干净」逐字节相同 ⇒ 必须显式判死，不得被读成绿灯。
    # 注意：scanned 只是健康信号，**不进 RATCHET_KEYS**（它不是违规计数）。
    if metrics["scanned"] == 0:
        print("[theme-leak] ❌ 未扫描到任何 .kt 文件，门禁未生效，不得视为通过", file=sys.stderr)
        print(f"    UI_DIR = {UI_DIR}", file=sys.stderr)
        print("    请确认在仓库内运行、且该目录存在且非空", file=sys.stderr)
        return 2

    if args.update_baseline:
        save_baseline(args.update_baseline, metrics)
        return 0

    # 棘轮判定（优先于 --fail：门禁语义是"不得变差"，不是"必须为零"）
    if args.baseline:
        baseline, err = load_baseline(args.baseline)
        if err is not None:
            print(f"[theme-leak] ❌ 基线文件存在但无法解析：{args.baseline}", file=sys.stderr)
            print(f"    原因：{err}", file=sys.stderr)
            print("    修复：python scripts/check_theme_leak.py --update-baseline scripts/theme-leak-baseline.json", file=sys.stderr)
            return 1  # fail-closed：门禁不可静默失效
        if baseline is None:
            # fail-closed（与 check_a11y.py 一致）：基线缺失 = 门禁无基准可依，
            # 曾静默 return 0，等于「没基线就永远绿灯」。开发机首次生成基线请显式
            # 走 --update-baseline。
            print(f"[theme-leak] ❌ 基线文件不存在：{args.baseline}", file=sys.stderr)
            print("    门禁无基准可依，不得视为通过。", file=sys.stderr)
            print("    生成基线：python scripts/check_theme_leak.py --update-baseline scripts/theme-leak-baseline.json", file=sys.stderr)
            return 1
        if not isinstance(baseline.get("counts"), dict):
            print(f"[theme-leak] ❌ 基线文件缺少 counts 字段：{args.baseline}", file=sys.stderr)
            return 1
        regressions = check_baseline(metrics, baseline)
        if regressions:
            print("[theme-leak] ❌ 主题系统违规数较基线增加：", file=sys.stderr)
            for r in regressions:
                print(f"    - {r}", file=sys.stderr)
            print("    查看详情：python scripts/check_theme_leak.py", file=sys.stderr)
            print("    确属预期：python scripts/check_theme_leak.py --update-baseline scripts/theme-leak-baseline.json", file=sys.stderr)
            return 1
        improved = [
            f"{k}: {baseline['counts'][k]} → {metrics[k]}"
            for k in RATCHET_KEYS
            if k in baseline.get("counts", {}) and metrics[k] < baseline["counts"][k]
        ]
        if args.quiet:
            msg = f"[theme-leak] ✅ 通过（硬指标 {metrics['total']}，基线 {baseline['counts'].get('total')}）"
            if improved:
                msg += "；已下降：" + "，".join(improved) + " —— 建议更新基线锁定收益"
            print(msg, file=sys.stderr)
            return 0

    if args.quiet and not args.md:
        print(f"[theme-leak] 硬指标 {metrics['total']}", file=sys.stderr)
        return 0

    branch = d["branch"]; identity = d["identity"]; mentions = d["mentions"]
    tone = d["tone"]; role_name = d["role_name"]; role_n = d["role_n"]
    outline = d["outline"]; patch = d["patch"]

    by_file: dict[str, int] = {}
    for rel, *_ in branch:
        by_file[rel] = by_file.get(rel, 0) + 1

    tone_bad = [t for t in tone if t[3] < t[2]]
    total_bad = metrics["total"]

    L: list[str] = []
    p = L.append
    p("# A1 主题系统收口 · 静态校验报告")
    p("")
    p(f"- 扫描根：`{UI_DIR.relative_to(ROOT).as_posix()}`（C1 排除 `ui/theme/**`，已排除 import 行）")
    p(f"- **硬指标违规合计：{total_bad}**（C1 分支 + C2 折叠 + C3 缺失 + C4 补丁）")
    p("")

    p("## C1 组件层主题泄漏")
    p("")
    p(f"**A 类 · 主题分支（硬指标，目标 0）：{len(branch)} 处 / {len(by_file)} 个文件**")
    p("")
    if by_file:
        p("| 文件 | 处数 |")
        p("| --- | --- |")
        for rel, n in sorted(by_file.items(), key=lambda kv: -kv[1]):
            p(f"| `{rel}` | {n} |")
        p("")
        p("| 文件:行 | 命中 | 说明 | 代码 |")
        p("| --- | --- | --- | --- |")
        for rel, line, tok, note, src in branch:
            safe = src.replace("|", "\\|")
            p(f"| `{rel}:{line}` | `{tok}` | {note} | `{safe[:70]}` |")
    else:
        p("✅ 无违规。")
    p("")
    reviewed = d["reviewed"]
    p(f"**B 类 · 主题身份直引（提示项）：待判定 {len(identity)} 处 / 已判定登记 {len(reviewed)} 处**")
    p("")
    if identity:
        p("⚠️ 以下为**尚未判定**的命中 —— 逐条确认是「取数据 / 算法参数 / 结构差异」（合法）"
          "还是「漏了 token」（违规）；判定为合法后登记进 `IDENTITY_REVIEWED`：")
        p("")
        p("| 文件:行 | 命中 | 代码 |")
        p("| --- | --- | --- |")
        for rel, line, tok, _note, src in identity:
            safe = src.replace("|", "\\|")
            p(f"| `{rel}:{line}` | `{tok}` | `{safe[:70]}` |")
    else:
        p("✅ 无待判定项。")
    p("")
    if reviewed:
        p(f"已登记（判定为合法的架构性用法，不参与门禁）：{len(reviewed)} 处")
        p("")
        p("| 文件:行 | 命中 | 代码 |")
        p("| --- | --- | --- |")
        for rel, line, tok, _note, src in reviewed:
            safe = src.replace("|", "\\|")
            p(f"| `{rel}:{line}` | `{tok}` | `{safe[:70]}` |")
        p("")
    if mentions:
        p(f"（另有注释/文档提及 {len(mentions)} 处，不计入。）")
        p("")

    p("## C2 色调映射单射性（角色 → 色调不得折叠）")
    p("")
    p(f"语义角色枚举：`{role_name}`（{role_n} 个角色）")
    p("")
    p("| 文件 | 映射函数 | 角色数 | 去重后色调数 | 撞色 |")
    p("| --- | --- | --- | --- | --- |")
    for rel, fn, total, uniq, dup in tone:
        flag = "❌" if uniq < total else "✅"
        if dup:
            dup_txt = "、".join(f"`{r}` 与 `{first}` 同为 `{mbr}`" for r, first, mbr in dup)
        else:
            dup_txt = "—"
        p(f"| `{rel}` | `{fn}` | {total} | {uniq} {flag} | {dup_txt} |")
    p("")

    p("## C3 token 显式覆盖（不得依赖 data class 默认值）")
    p("")
    if outline:
        p("| 文件 | 构造函数 | 缺失显式字段 |")
        p("| --- | --- | --- |")
        for rel, fn, missing in outline:
            p(f"| `{rel}` | `{fn}` | {', '.join('`'+m+'`' for m in missing)} |")
    else:
        p("✅ 全部显式覆盖。")
    p("")

    p("## C4 `primary` 单源（不得用 ColorScheme 覆盖 token）")
    p("")
    if patch:
        for rel, line, src in patch:
            p(f"- ❌ `{rel}:{line}` — `{src}`")
    else:
        p("✅ 无补丁。")
    p("")

    text = "\n".join(L)
    print(text)

    if args.md:
        out = Path(args.md)
        out.parent.mkdir(parents=True, exist_ok=True)
        out.write_text(text + "\n", encoding="utf-8")
        print(f"\n[saved] {out}", file=sys.stderr)

    if args.fail and total_bad:
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
