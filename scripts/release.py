#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""上课 · ShangKeSchedule 统一分阶段发版 CLI（幂等、可断点续跑、带环境体检）。

将 docs/agents/release-runbook.md 中的人工多步命令收敛为独立可重入子命令：
  doctor      发版前一次性检查全部必需与可选工具链/授权状态
  preflight   检查版本、CHANGELOG、静态门禁及 tag/Release 占用情况
  build       本地签名构建（强制 -PrequireAdapterRemoteConfig=true）或 CI 构建下载
  verify      三包逐项核验（单 ABI / 版本 / V2 签名 / 生产证书 / SHA-256）并落盘报告
  github      抽取 UTF-8 发布说明、创建/续传 Draft Release、核验正文与资产，显式 --publish 才转正式
  archive     复制并复验 arm64 正式包到 releases/arm64/，幂等更新归档 README.md
  distribute  独立分发到百度网盘与夸克网盘（单渠道失败不阻断另一渠道，支持断点重跑）
  website     带网盘就绪守门的官网同步、单独提交、Cloudflare Pages 部署（本地或 CI）与线上核验
  sync-git    双端同步分支与发布 tag（origin / gitee），自动处理 schannel 重试与 wincred 回退
  finalize    全链路终态回查，生成发布纪要并可选追加工作日志
"""
from __future__ import annotations

import argparse
import datetime
import json
import os
import re
import shutil
import subprocess
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import release_common as rc
import sync_website as sw

ROOT = rc.REPO_ROOT
SCHANNEL_PATTERNS = ("schannel: failed to receive handshake", "failed to receive handshake")
CREDENTIAL_PATTERNS = (
    "could not read password",
    "could not read username",
    "terminal prompts disabled",
    "authentication failed",
)


def release_work_dir(version: str, repo_root: Path = ROOT) -> Path:
    d = repo_root / "build_qa" / f"release-{version}"
    d.mkdir(parents=True, exist_ok=True)
    return d


def load_state(version: str, repo_root: Path = ROOT) -> dict:
    p = release_work_dir(version, repo_root) / "state.json"
    if p.is_file():
        try:
            data = json.loads(p.read_text(encoding="utf-8"))
            if isinstance(data, dict):
                return data
        except ValueError:
            pass
    return {"version": version, "updatedAt": "", "stages": {}}


def save_state(version: str, state: dict, repo_root: Path = ROOT) -> Path:
    state["version"] = version
    state["updatedAt"] = datetime.datetime.now().isoformat(timespec="seconds")
    p = release_work_dir(version, repo_root) / "state.json"
    p.write_text(json.dumps(state, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    return p


def resolve_version_and_code(
    version: str | None = None,
    code: int | None = None,
    repo_root: Path = ROOT,
) -> tuple[str, int]:
    g_ver, g_code = rc.read_gradle_version(repo_root / "androidApp" / "build.gradle.kts")
    ver = version or g_ver
    if not re.fullmatch(r"\d+\.\d+\.\d+", ver):
        raise RuntimeError(f"版本格式必须为 X.Y.Z：{ver}")
    return ver, (code if code is not None else g_code)


def resolve_apk_dir(version: str, explicit: Path | None = None, repo_root: Path = ROOT) -> Path:
    if explicit is not None:
        return explicit.resolve()
    ci_dir = repo_root / "build_qa" / f"release-{version}" / "ci-apks"
    if ci_dir.is_dir() and list(ci_dir.glob(f"shangke-v{version}-*-release.apk")):
        return ci_dir
    return repo_root / "androidApp" / "build" / "outputs" / "apk" / "release"


def run_cmd(
    cmd: list[str],
    cwd: Path = ROOT,
    env: dict[str, str] | None = None,
    timeout: int = 300,
) -> subprocess.CompletedProcess[str]:
    return subprocess.run(
        cmd,
        cwd=str(cwd),
        env=env,
        capture_output=True,
        text=True,
        encoding="utf-8",
        errors="replace",
        timeout=timeout,
    )


def git_head_sha(repo_root: Path = ROOT) -> str:
    r = run_cmd(["git", "rev-parse", "HEAD"], cwd=repo_root, timeout=30)
    if r.returncode != 0:
        raise RuntimeError(f"无法读取 HEAD SHA：{r.stderr.strip()}")
    sha = r.stdout.strip()
    if not re.fullmatch(r"[0-9a-f]{40}", sha):
        raise RuntimeError(f"非法 HEAD SHA：{sha}")
    return sha


def git_current_branch(repo_root: Path = ROOT) -> str:
    r = run_cmd(["git", "branch", "--show-current"], cwd=repo_root, timeout=30)
    return r.stdout.strip() if r.returncode == 0 else ""


def query_gh_release(tag: str, repo_root: Path = ROOT) -> tuple[str, dict | None, str]:
    """查询 GitHub Release 状态，返回 ('none'|'draft'|'published'|'error', data, message)。"""
    gh = rc.find_executable(["gh.exe", "gh"])
    if not gh:
        return "error", None, "未找到 gh CLI"
    r = run_cmd(
        [gh, "release", "view", tag, "--json", "tagName,isDraft,isPrerelease,assets,url,targetCommitish"],
        cwd=repo_root,
        timeout=60,
    )
    if r.returncode == 0:
        try:
            data = json.loads(r.stdout)
        except ValueError as exc:
            return "error", None, f"无法解析 gh release view 输出：{exc}"
        state = "draft" if data.get("isDraft") else "published"
        return state, data, ""
    err = (r.stderr or r.stdout or "").strip()
    if re.search(r"release not found|not found|HTTP 404", err, re.I):
        return "none", None, ""
    return "error", None, err or f"gh release view 返回 {r.returncode}"


def query_remote_tag(remote: str, tag: str, repo_root: Path = ROOT) -> tuple[str, str]:
    """查询远端 tag 状态，返回 ('free'|'occupied'|'error', sha_or_error)。"""
    r = run_cmd(
        ["git", "ls-remote", "--tags", remote, f"refs/tags/{tag}", f"refs/tags/{tag}^{{}}"],
        cwd=repo_root,
        timeout=60,
    )
    if r.returncode != 0:
        return "error", (r.stderr or r.stdout or f"rc={r.returncode}").strip()
    lines = [ln.strip() for ln in r.stdout.splitlines() if ln.strip()]
    if not lines:
        return "free", ""
    # annotated tag 优先取解引用 commit SHA (^{})
    for ln in lines:
        if ln.endswith("^{}"):
            return "occupied", ln.split()[0]
    return "occupied", lines[0].split()[0]


def _check_keystore_config(repo_root: Path) -> tuple[bool, str]:
    props = repo_root / "androidApp" / "keystore.properties"
    if not props.is_file():
        return False, "缺少 androidApp/keystore.properties"
    store_file = ""
    for line in props.read_text(encoding="utf-8", errors="replace").splitlines():
        line = line.strip()
        if line.startswith("storeFile="):
            store_file = line.split("=", 1)[1].strip()
            break
    if not store_file:
        return False, "androidApp/keystore.properties 缺少 storeFile 配置"
    cand = Path(store_file)
    if not cand.is_absolute():
        cand = (props.parent / cand).resolve()
    if not cand.is_file():
        return False, f"keystore 文件不存在：{cand.name}"
    return True, f"keystore.properties 与 {cand.name} 就绪"


def _check_adapter_remote_config(repo_root: Path) -> tuple[bool, str]:
    env_url = os.environ.get("SHANGKE_ADAPTER_WORKER_URL", "").strip()
    env_secret = os.environ.get("SHANGKE_ADAPTER_APP_SECRET", "").strip()
    if env_url and env_secret:
        return True, "环境变量 SHANGKE_ADAPTER_WORKER_URL / SHANGKE_ADAPTER_APP_SECRET 已配置"
    props = repo_root / "adapter_secrets.properties"
    if not props.is_file():
        return False, "缺少 adapter_secrets.properties（且未设置远程适配环境变量）"
    keys: set[str] = set()
    for line in props.read_text(encoding="utf-8", errors="replace").splitlines():
        line = line.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        k, v = line.split("=", 1)
        if v.strip():
            keys.add(k.strip())
    needed = {"adapterWorkerUrl", "adapterAppSecret"}
    alt = {"SHANGKE_ADAPTER_WORKER_URL", "SHANGKE_ADAPTER_APP_SECRET"}
    if needed.issubset(keys) or alt.issubset(keys) or len(keys) >= 2:
        return True, "adapter_secrets.properties 已就绪"
    return False, "adapter_secrets.properties 缺少有效非空配置项"


# ------------------------------------------------------------------ doctor
def cmd_doctor(args: argparse.Namespace) -> int:
    repo_root = ROOT
    ver, code = resolve_version_and_code(args.version, repo_root=repo_root)
    checks: list[dict] = []

    def add(group: str, name: str, status: str, detail: str) -> None:
        checks.append({"group": group, "name": name, "status": status, "detail": detail})

    branch = git_current_branch(repo_root)
    st = run_cmd(["git", "status", "--short"], cwd=repo_root, timeout=30)
    dirty_cnt = len([ln for ln in st.stdout.splitlines() if ln.strip()]) if st.returncode == 0 else -1
    add("REQUIRED", "git-workspace", "OK" if dirty_cnt == 0 else "WARN",
        f"分支={branch or '(detached)'}，未提交项={dirty_cnt}")

    cl_text = (repo_root / "CHANGELOG.md").read_text(encoding="utf-8") if (repo_root / "CHANGELOG.md").is_file() else ""
    sec = rc.extract_changelog_section(cl_text, ver)
    add("REQUIRED", "changelog", "OK" if sec else "WARN",
        f"v{ver} 段落 {len(sec)} 字" if sec else f"CHANGELOG.md 尚无 v{ver} 段落")

    java_home = rc.find_java_home(repo_root)
    add("REQUIRED", "java", "OK" if java_home else "FAIL", str(java_home) if java_home else "未检测到可用 JBR/JDK")

    aapt2 = rc.find_build_tool("aapt2", repo_root)
    apksigner = rc.find_build_tool("apksigner", repo_root)
    add("REQUIRED", "aapt2", "OK" if aapt2 else "FAIL", str(aapt2) if aapt2 else "未找到 aapt2")
    add("REQUIRED", "apksigner", "OK" if apksigner else "FAIL", str(apksigner) if apksigner else "未找到 apksigner")

    ks_ok, ks_msg = _check_keystore_config(repo_root)
    add("REQUIRED", "keystore", "OK" if ks_ok else "WARN", ks_msg)

    ad_ok, ad_msg = _check_adapter_remote_config(repo_root)
    add("REQUIRED", "adapter-remote-config", "OK" if ad_ok else "WARN", ad_msg)

    archive_dir = rc.resolve_archive_dir(repo_root)
    add("REQUIRED", "archive-dir", "OK" if archive_dir.is_dir() else "WARN",
        f"{archive_dir} ({'存在' if archive_dir.is_dir() else '将在归档时创建'})")

    gh = rc.find_executable(["gh.exe", "gh"])
    if not gh:
        add("REQUIRED", "gh-cli", "FAIL", "未安装 gh CLI")
    elif args.skip_network:
        add("REQUIRED", "gh-cli", "OK", f"{gh}（已跳过联网鉴权检查）")
    else:
        auth = run_cmd([gh, "auth", "status"], cwd=repo_root, timeout=30)
        add("REQUIRED", "gh-cli", "OK" if auth.returncode == 0 else "FAIL",
            "gh 已登录" if auth.returncode == 0 else "gh 未登录或令牌失效")

    # 百度网盘检查
    import baidu_publish_apk as baidu
    bdpan = baidu.find_bdpan()
    if not bdpan:
        add("DIST", "bdpan", "WARN", "未找到 bdpan CLI")
    elif args.skip_network:
        add("DIST", "bdpan", "OK", f"{bdpan}（已跳过联网授权检查）")
    else:
        r = run_cmd([bdpan, "whoami", "--json", "--no-check-update"], cwd=repo_root, timeout=30)
        try:
            info = json.loads(r.stdout) if r.returncode == 0 else {}
        except ValueError:
            info = {}
        if info.get("authenticated") is True and info.get("has_valid_token") is True:
            add("DIST", "bdpan", "OK", "百度网盘已授权且令牌有效")
        else:
            add("DIST", "bdpan", "WARN", "百度网盘未授权或令牌已过期（需重新授权 bdpan）")

    # 夸克网盘检查
    quark_script = repo_root / "scripts" / "quark_publish_apk.py"
    if not quark_script.is_file():
        add("DIST", "quark", "WARN", "缺少 scripts/quark_publish_apk.py")
    elif args.skip_network:
        import quark_publish_apk as quark
        add("DIST", "quark", "OK" if quark.CLI.is_file() else "WARN",
            f"{quark.CLI}（已跳过联网登录检查）" if quark.CLI.is_file() else "未安装夸克 Skill CLI")
    else:
        qr = run_cmd([sys.executable, str(quark_script), "--check-auth"], cwd=repo_root, timeout=45)
        raw_msg = (qr.stdout.strip().splitlines() or [qr.stderr.strip() or "检查失败"])[-1]
        msg = re.sub(r"^\[(OK|FAIL|WARN)\]\s*", "", raw_msg)
        add("DIST", "quark", "OK" if qr.returncode == 0 else "WARN", msg)

    # 官网部署检查
    wrangler_cmd = rc.find_wrangler_command()
    if wrangler_cmd:
        add("WEBSITE", "wrangler", "OK", "可用命令：" + " ".join(wrangler_cmd))
    else:
        add("WEBSITE", "wrangler", "WARN", "本机缺少可用 wrangler / npx.cmd；可改用 GitHub Actions website-deploy.yml 部署")

    has_req_fail = any(c["group"] == "REQUIRED" and c["status"] == "FAIL" for c in checks)
    has_any_warn = any(c["status"] in ("WARN", "FAIL") for c in checks)

    if args.json:
        print(json.dumps({"version": ver, "versionCode": code, "checks": checks, "ok": not has_req_fail}, ensure_ascii=False, indent=2))
    else:
        print(f"=== 发版环境体检 · v{ver} (code {code}) ===")
        for group in ("REQUIRED", "DIST", "WEBSITE"):
            print(f"\n[{group}]")
            for item in [c for c in checks if c["group"] == group]:
                print(f"  [{item['status']:4}] {item['name']:22} {item['detail']}")

    if has_req_fail or (args.strict and has_any_warn):
        return 1
    return 0


# ---------------------------------------------------------------- preflight
def cmd_preflight(args: argparse.Namespace) -> int:
    ver, code = resolve_version_and_code(args.version, repo_root=ROOT)
    tag = f"v{ver}"
    problems: list[str] = []
    notes: list[str] = []

    cl_text = (ROOT / "CHANGELOG.md").read_text(encoding="utf-8")
    section = rc.extract_changelog_section(cl_text, ver)
    if not section:
        problems.append(f"CHANGELOG.md 中未找到 ### v{ver} 发布说明，必须先写声明再发布")
    else:
        notes.append(f"CHANGELOG.md 已含 v{ver} 段落（{len(section)} 字）")
        if str(code) not in section:
            problems.append(f"CHANGELOG.md 的 v{ver} 段落未提及当前 versionCode {code}")
        for abi in rc.EXPECTED_ABIS:
            if abi not in section:
                notes.append(f"[WARN] CHANGELOG.md 的 v{ver} 段落未提及 ABI {abi}")

    # 静态全量门禁
    if not args.skip_checks:
        cmd = [sys.executable, str(ROOT / "scripts" / "project_checks.py"), "--full"]
        if args.require_private:
            cmd.append("--require-private")
        r = run_cmd(cmd, cwd=ROOT, timeout=300)
        if r.returncode != 0:
            problems.append("project_checks.py --full 未通过：\n" + (r.stdout + r.stderr).strip())
        else:
            notes.append((r.stdout.strip().splitlines() or ["project_checks.py --full 通过"])[-1])

    # 检查 tag 占用与 GitHub Release 状态
    if not args.skip_network:
        for remote in [x.strip() for x in args.remotes.split(",") if x.strip()]:
            st, info = query_remote_tag(remote, tag, ROOT)
            if st == "error":
                problems.append(f"无法查询 {remote} tag {tag}（不得视作未占用）：{info}")
            elif st == "occupied":
                notes.append(f"[INFO] {remote} 已存在 tag {tag} -> {info[:12]}（如为断点续跑可继续后续阶段）")
            else:
                notes.append(f"{remote} tag {tag} 空闲")

        rel_state, rel_data, rel_err = query_gh_release(tag, ROOT)
        if rel_state == "error":
            problems.append(f"无法查询 GitHub Release {tag}（不得视作未占用）：{rel_err}")
        elif rel_state == "none":
            notes.append(f"GitHub Release {tag} 尚不存在（可新建草稿）")
        elif rel_state == "draft":
            assets = [a.get("name") for a in (rel_data or {}).get("assets", [])]
            notes.append(f"[INFO] GitHub Release {tag} 已有草稿，当前资产：{assets}")
        else:
            notes.append(f"[INFO] GitHub Release {tag} 已正式发布，禁止重复创建；可续做分发/官网/归档")

    print(f"=== 发布前对表 · v{ver} (code {code}) ===")
    for n in notes:
        print(f"  [OK] {n}")
    for p in problems:
        print(f"  [FAIL] {p}")
    return 1 if problems else 0


# -------------------------------------------------------------------- build
def cmd_build(args: argparse.Namespace) -> int:
    ver, code = resolve_version_and_code(args.version, repo_root=ROOT)
    sha = git_head_sha(ROOT)

    if args.mode == "local":
        java_home = rc.find_java_home(ROOT)
        if not java_home:
            print("[FAIL] 未找到可用的 JBR/JDK，请设置 JAVA_HOME", file=sys.stderr)
            return 1
        ks_ok, ks_msg = _check_keystore_config(ROOT)
        if not ks_ok:
            print(f"[FAIL] {ks_msg}", file=sys.stderr)
            return 1
        ad_ok, ad_msg = _check_adapter_remote_config(ROOT)
        if not ad_ok:
            print(f"[FAIL] {ad_msg}", file=sys.stderr)
            return 1

        gradlew = str(ROOT / ("gradlew.bat" if os.name == "nt" else "gradlew"))
        cmd = [gradlew, ":androidApp:assembleRelease", "--console=plain", "-PrequireAdapterRemoteConfig=true"]
        if args.rerun_tasks:
            cmd.append("--rerun-tasks")
        if args.dry_run:
            print(f"[dry-run] JAVA_HOME={java_home}")
            print("[dry-run]", " ".join(cmd))
            return 0

        env = dict(os.environ)
        env["JAVA_HOME"] = str(java_home)
        sdk = rc.find_android_sdk(ROOT)
        if sdk:
            env["ANDROID_HOME"] = str(sdk)
        print(f">>> 本地签名构建 v{ver} (code {code}) @ {sha[:12]}")
        proc = subprocess.run(cmd, cwd=str(ROOT), env=env)
        if proc.returncode != 0:
            print(f"[FAIL] assembleRelease 失败（rc={proc.returncode}）", file=sys.stderr)
            return proc.returncode

        apk_dir = ROOT / "androidApp" / "build" / "outputs" / "apk" / "release"
        commit_ts_r = run_cmd(["git", "show", "-s", "--format=%ct", sha], cwd=ROOT, timeout=30)
        commit_ts = int(commit_ts_r.stdout.strip()) if commit_ts_r.returncode == 0 and commit_ts_r.stdout.strip().isdigit() else 0
        for apk in sorted(apk_dir.glob(f"shangke-v{ver}-*-release.apk")):
            if commit_ts and apk.stat().st_mtime < commit_ts:
                print(f"[WARN] {apk.name} 修改时间早于提交 {sha[:12]}，请确认未命中陈旧 UP-TO-DATE 缓存（必要时加 --rerun-tasks）")
        print(f"[OK] 本地构建完成，产物目录：{apk_dir}")
        return 0

    # CI 构建模式
    gh = rc.find_executable(["gh.exe", "gh"])
    if not gh:
        print("[FAIL] 未找到 gh CLI，无法执行 CI 构建", file=sys.stderr)
        return 1
    branch = args.ref or git_current_branch(ROOT) or "main"
    ci_dir = release_work_dir(ver, ROOT) / "ci-apks"
    if args.dry_run:
        print(f"[dry-run] gh workflow run android-build.yml --ref {branch} (target sha={sha})")
        print(f"[dry-run] 下载 artifact app-release-apk -> {ci_dir}")
        return 0

    run_id = args.run_id
    if not run_id:
        trig = run_cmd([gh, "workflow", "run", "android-build.yml", "--ref", branch], cwd=ROOT, timeout=60)
        if trig.returncode != 0:
            print(f"[FAIL] 触发 android-build.yml 失败：{trig.stderr.strip()}", file=sys.stderr)
            return 1
        print(f">>> 已触发 android-build.yml (ref={branch})，正在定位 headSha={sha[:12]} 的运行…")
        for _ in range(18):
            time.sleep(5)
            lst = run_cmd(
                [gh, "run", "list", "--workflow", "android-build.yml", "--limit", "10", "--json", "databaseId,headSha,status,conclusion"],
                cwd=ROOT,
                timeout=60,
            )
            if lst.returncode != 0:
                continue
            try:
                runs = json.loads(lst.stdout)
            except ValueError:
                continue
            matched = [r for r in runs if r.get("headSha") == sha]
            if matched:
                run_id = str(matched[0]["databaseId"])
                break
        if not run_id:
            print(f"[FAIL] 未找到 headSha={sha} 的 android-build.yml 运行记录", file=sys.stderr)
            return 1

    print(f">>> 监视 CI 运行 run_id={run_id} …")
    watch = subprocess.run([gh, "run", "watch", str(run_id), "--exit-status"], cwd=str(ROOT))
    if watch.returncode != 0:
        print(f"[FAIL] CI 构建 run_id={run_id} 未成功", file=sys.stderr)
        return 1
    if ci_dir.exists():
        shutil.rmtree(ci_dir)
    ci_dir.mkdir(parents=True, exist_ok=True)
    dl = run_cmd([gh, "run", "download", str(run_id), "-n", "app-release-apk", "-D", str(ci_dir)], cwd=ROOT, timeout=300)
    if dl.returncode != 0:
        print(f"[FAIL] 下载 CI artifact 失败：{dl.stderr.strip()}", file=sys.stderr)
        return 1
    print(f"[OK] CI 产物已下载到：{ci_dir}")
    return 0


# ------------------------------------------------------------------- verify
def verify_and_record(
    version: str,
    code: int,
    apk_dir: Path,
    repo_root: Path = ROOT,
    aapt2: Path | str | None = None,
    apksigner: Path | str | None = None,
    expected_cert: str = rc.PROD_CERT_SHA256,
) -> tuple[list[rc.ApkCheckResult], list[str]]:
    tool_aapt2 = aapt2 or rc.find_build_tool("aapt2", repo_root)
    tool_signer = apksigner or rc.find_build_tool("apksigner", repo_root)
    if not tool_aapt2 or not tool_signer:
        return [], ["缺少 Android build-tools（aapt2 / apksigner），无法执行三包校验"]
    results, errors = rc.verify_apk_set(
        apk_dir=apk_dir,
        expected_version=version,
        expected_code=code,
        aapt2=tool_aapt2,
        apksigner=tool_signer,
        expected_cert=expected_cert,
    )
    report = {
        "version": version,
        "versionCode": code,
        "apkDir": str(apk_dir),
        "verifiedAt": datetime.datetime.now().isoformat(timespec="seconds"),
        "ok": not errors,
        "errors": errors,
        "apks": [item.to_dict() for item in results],
    }
    report_path = release_work_dir(version, repo_root) / "verify-report.json"
    report_path.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

    state = load_state(version, repo_root)
    state["stages"]["verify"] = {
        "ok": not errors,
        "apkDir": str(apk_dir),
        "apks": {item.name: {"size": item.size, "sha256": item.sha256, "abi": item.filename_abi} for item in results},
    }
    save_state(version, state, repo_root)
    return results, errors


def cmd_verify(args: argparse.Namespace) -> int:
    ver, code = resolve_version_and_code(args.version, repo_root=ROOT)
    apk_dir = resolve_apk_dir(ver, args.apk_dir, ROOT)
    expected_cert = rc.PROD_CERT_SHA256 if args.expected_cert is None else args.expected_cert
    results, errors = verify_and_record(ver, code, apk_dir, ROOT, expected_cert=expected_cert)

    print(f"=== 三包逐项校验 · v{ver} (code {code}) · {apk_dir} ===")
    for item in results:
        mark = "OK  " if item.ok else "FAIL"
        print(f"  [{mark}] {item.name}  {item.size:,} B  abi={item.native_codes}  v2={item.v2_verified}")
        print(f"         sha256={item.sha256}")
        for err in item.errors:
            print(f"         ! {err}")
    for err in errors:
        if not any(err.startswith(item.name + ":") for item in results):
            print(f"  [FAIL] {err}")

    if args.write_sha256sums and not errors:
        sums_path = args.write_sha256sums.resolve()
        sums_lines = [f"{item.sha256}  {item.name}" for item in results]
        sums_path.write_text("\n".join(sums_lines) + "\n", encoding="utf-8", newline="\n")
        print(f"[OK] 已生成校验清单：{sums_path}")

    if args.github_summary:
        summary_file = os.environ.get("GITHUB_STEP_SUMMARY", "").strip()
        if summary_file:
            md_lines = [
                f"### Android Release 产物校验 · v{ver} (code {code})",
                "",
                "| 文件名 | ABI | 体积 (B) | V2 签名 | SHA-256 | 结果 |",
                "| --- | --- | ---: | :---: | --- | :---: |",
            ]
            for item in results:
                abis = ", ".join(item.native_codes) or "-"
                md_lines.append(
                    f"| `{item.name}` | `{abis}` | {item.size:,} | "
                    f"{'PASS' if item.v2_verified else 'FAIL'} | `{item.sha256}` | "
                    f"{'PASS' if item.ok else 'FAIL'} |"
                )
            if errors:
                md_lines.append("")
                md_lines.append("#### 校验失败明细")
                for err in errors:
                    md_lines.append(f"- {err}")
            with open(summary_file, "a", encoding="utf-8") as fh:
                fh.write("\n".join(md_lines) + "\n")

    if errors:
        return 1
    print(f"[OK] 三包全部通过校验（报告已写入 build_qa/release-{ver}/verify-report.json）")
    return 0


# ------------------------------------------------------------------- github
def _verify_remote_assets(local_results: list[rc.ApkCheckResult], release_data: dict) -> list[str]:
    problems: list[str] = []
    remote_assets = {a.get("name"): a for a in release_data.get("assets", [])}
    if len(remote_assets) != len(local_results):
        problems.append(
            f"远端 Release 资产数量为 {len(remote_assets)}，期望 {len(local_results)}：{sorted(remote_assets)}"
        )
    for item in local_results:
        ra = remote_assets.get(item.name)
        if not ra:
            problems.append(f"远端缺少资产：{item.name}")
            continue
        if ra.get("size") != item.size:
            problems.append(f"{item.name} 体积不一致：本地={item.size}，远端={ra.get('size')}")
        remote_digest = ra.get("digest")
        expected_digest = f"sha256:{item.sha256}"
        if remote_digest and remote_digest != expected_digest:
            problems.append(f"{item.name} SHA-256 不一致：本地={expected_digest}，远端={remote_digest}")
    return problems


def cmd_github(args: argparse.Namespace) -> int:
    ver, code = resolve_version_and_code(args.version, repo_root=ROOT)
    tag = f"v{ver}"
    apk_dir = resolve_apk_dir(ver, args.apk_dir, ROOT)
    release_sha = args.target or git_head_sha(ROOT)

    results, errors = verify_and_record(ver, code, apk_dir, ROOT)
    if errors:
        print("[FAIL] 本地三包未通过校验，停止创建/发布 Release：", file=sys.stderr)
        for err in errors:
            print(f"  - {err}", file=sys.stderr)
        return 1

    cl_text = (ROOT / "CHANGELOG.md").read_text(encoding="utf-8")
    body = rc.extract_changelog_section(cl_text, ver)
    if not body:
        print(f"[FAIL] CHANGELOG.md 中未找到 v{ver} 发布说明", file=sys.stderr)
        return 1
    notes_path = release_work_dir(ver, ROOT) / "release-notes.md"
    notes_path.write_text(body, encoding="utf-8", newline="\n")

    gh = rc.find_executable(["gh.exe", "gh"])
    if not gh:
        print("[FAIL] 未找到 gh CLI", file=sys.stderr)
        return 1

    rel_state, rel_data, rel_err = query_gh_release(tag, ROOT)
    if rel_state == "error":
        print(f"[FAIL] 无法查询 GitHub Release {tag}：{rel_err}", file=sys.stderr)
        return 1

    apk_paths = [item.path for item in results]
    if args.dry_run:
        print(f"[dry-run] Release {tag} 当前状态={rel_state}，target={release_sha}")
        print(f"[dry-run] notes={notes_path}（{len(body)} 字），资产={len(apk_paths)} 个")
        print(f"[dry-run] 是否转正式：{'是' if args.publish else '否（停在草稿）'}")
        return 0

    if rel_state == "none":
        print(f">>> 创建草稿 Release {tag} (target={release_sha[:12]}) …")
        create = run_cmd(
            [
                gh, "release", "create", tag,
                "--draft",
                "--target", release_sha,
                "--title", f"{tag} · 发布说明",
                "--notes-file", str(notes_path),
                *apk_paths,
            ],
            cwd=ROOT,
            timeout=900,
        )
        if create.returncode != 0:
            print(f"[FAIL] 创建草稿 Release 失败：{create.stderr.strip()}", file=sys.stderr)
            return 1
    elif rel_state == "draft":
        print(f">>> 检测到已有草稿 Release {tag}，核验并续传缺失资产…")
        existing_assets = {a.get("name"): a for a in (rel_data or {}).get("assets", [])}
        missing_paths = [
            item.path for item in results
            if item.name not in existing_assets or existing_assets[item.name].get("size") != item.size
        ]
        if missing_paths:
            up = run_cmd([gh, "release", "upload", tag, "--clobber", *missing_paths], cwd=ROOT, timeout=900)
            if up.returncode != 0:
                print(f"[FAIL] 续传缺失资产失败：{up.stderr.strip()}", file=sys.stderr)
                return 1
        # 确保草稿正文与当前 CHANGELOG 一致
        upd = run_cmd(
            [gh, "release", "edit", tag, "--title", f"{tag} · 发布说明", "--notes-file", str(notes_path)],
            cwd=ROOT,
            timeout=120,
        )
        if upd.returncode != 0:
            print(f"[FAIL] 更新草稿 Release 正文失败：{upd.stderr.strip()}", file=sys.stderr)
            return 1
    else:
        print(f"[INFO] Release {tag} 已是正式发布状态，跳过新建，仅复核正文与资产。")

    # 正文防乱码门禁（支持 Draft 与 Published）
    body_check = run_cmd(
        [sys.executable, str(ROOT / "scripts" / "check_release_body.py"), tag],
        cwd=ROOT,
        timeout=90,
    )
    print((body_check.stdout or "").strip())
    if body_check.returncode != 0:
        print((body_check.stderr or "").strip(), file=sys.stderr)
        return 1

    # 资产三项一致性复核
    rel_state, rel_data, rel_err = query_gh_release(tag, ROOT)
    if rel_state not in ("draft", "published") or rel_data is None:
        print(f"[FAIL] 复核 Release 状态失败：{rel_err}", file=sys.stderr)
        return 1
    asset_problems = _verify_remote_assets(results, rel_data)
    if asset_problems:
        print("[FAIL] 远端资产核验失败：", file=sys.stderr)
        for prob in asset_problems:
            print(f"  - {prob}", file=sys.stderr)
        return 1
    print(f"[OK] Release {tag} 三资产与正文门禁全部核验通过")

    if not args.publish:
        print(f"[DONE] Release {tag} 已停留在草稿状态待复核；确认无误后执行：")
        print(f"       python scripts/release.py github --version {ver} --publish")
        state = load_state(ver, ROOT)
        state["stages"]["github"] = {
            "status": "draft",
            "tag": tag,
            "targetSha": release_sha,
            "url": rel_data.get("url", ""),
        }
        save_state(ver, state, ROOT)
        return 0

    if rel_state == "draft":
        pub = run_cmd([gh, "release", "edit", tag, "--draft=false"], cwd=ROOT, timeout=120)
        if pub.returncode != 0:
            print(f"[FAIL] Release 转正式失败：{pub.stderr.strip()}", file=sys.stderr)
            return 1
        rel_state, rel_data, rel_err = query_gh_release(tag, ROOT)
        if rel_state != "published" or not rel_data or rel_data.get("isPrerelease") is not False:
            print(f"[FAIL] 转正式后复核异常：{rel_err or rel_state}", file=sys.stderr)
            return 1
        print(f"[OK] GitHub Release {tag} 已正式发布：{rel_data.get('url', '')}")

    state = load_state(ver, ROOT)
    state["stages"]["github"] = {
        "status": "published",
        "tag": tag,
        "targetSha": release_sha,
        "url": rel_data.get("url", ""),
    }
    save_state(ver, state, ROOT)

    if args.with_baidu:
        arm64 = [item for item in results if item.filename_abi == "arm64-v8a"]
        if len(arm64) != 1:
            print("[FAIL] 未找到唯一 arm64 包用于百度同步", file=sys.stderr)
            return 1
        sync = subprocess.run(
            [sys.executable, str(ROOT / "scripts" / "baidu_publish_apk.py"), "--version", ver, "--apk", arm64[0].path, "--keep-share"],
            cwd=str(ROOT),
        )
        if sync.returncode != 0:
            print("[WARN] GitHub Release 已正式发布，但百度同步失败；修复授权后请单独执行：", file=sys.stderr)
            print(f"       python scripts/release.py distribute --version {ver} --channels baidu", file=sys.stderr)
            return 1
    return 0


# ------------------------------------------------------------------ archive
def update_archive_readme(
    readme_path: Path,
    apk_name: str,
    size: int,
    version: str,
    version_code: int,
    sha256: str,
    date_str: str | None = None,
) -> bool:
    """幂等更新外层归档目录 README.md 的「当前内容」列表与路径说明。"""
    today = date_str or datetime.date.today().isoformat()
    entry = (
        f"- `{apk_name}`（{size:,} B，versionCode {version_code}，"
        f"sha256 `{sha256}`，上游 Release：https://github.com/{rc.GITHUB_REPO}/releases/tag/v{version}，{today}）"
    )
    if not readme_path.is_file():
        content = (
            "# releases/arm64 归档目录使用规则\n\n"
            f"位置：`{readme_path.parent}`（仓库外，不入库、不提交）。\n\n"
            "## 当前内容\n\n"
            f"{entry}\n"
        )
        readme_path.write_text(content, encoding="utf-8", newline="\n")
        return True

    orig = readme_path.read_bytes().decode("utf-8")
    if f"`{apk_name}`" in orig:
        return False
    nl = "\r\n" if "\r\n" in orig else "\n"
    marker = f"## 当前内容{nl}{nl}"
    if marker in orig:
        updated = orig.replace(marker, f"{marker}{entry}{nl}{nl}", 1)
    else:
        updated = orig.rstrip() + f"{nl}{nl}## 当前内容{nl}{nl}{entry}{nl}"
    readme_path.write_text(updated, encoding="utf-8", newline="")
    return True


def cmd_archive(args: argparse.Namespace) -> int:
    ver, code = resolve_version_and_code(args.version, repo_root=ROOT)
    apk_dir = resolve_apk_dir(ver, args.apk_dir, ROOT)
    src = apk_dir / f"shangke-v{ver}-arm64-v8a-release.apk"
    if not src.is_file():
        print(f"[FAIL] 未找到源 arm64 正式包：{src}", file=sys.stderr)
        return 1

    archive_dir = args.archive_dir.resolve() if args.archive_dir else rc.resolve_archive_dir(ROOT)
    dst = archive_dir / src.name
    if args.dry_run:
        print(f"[dry-run] 复制 {src} -> {dst} 并复验 SHA-256 / badging / V2 证书，再更新 README.md")
        return 0

    archive_dir.mkdir(parents=True, exist_ok=True)
    src_hash = rc.sha256_file(src)
    if dst.is_file() and rc.sha256_file(dst) == src_hash:
        print(f"[SKIP] 归档目录已存在同哈希文件：{dst}")
    else:
        shutil.copy2(src, dst)
        dst_hash = rc.sha256_file(dst)
        if dst_hash != src_hash:
            dst.unlink(missing_ok=True)
            print("[FAIL] 归档复制后 SHA-256 不一致，已删除损坏副本", file=sys.stderr)
            return 1
        print(f"[OK] 已复制到归档目录并完成逐字节 SHA-256 核验：{dst}")

    aapt2 = rc.find_build_tool("aapt2", ROOT)
    apksigner = rc.find_build_tool("apksigner", ROOT)
    if not aapt2 or not apksigner:
        print("[FAIL] 缺少 aapt2 / apksigner，无法对归档副本复验", file=sys.stderr)
        return 1
    check = rc.verify_single_apk(dst, ver, code, aapt2, apksigner)
    if not check.ok:
        dst.unlink(missing_ok=True)
        print("[FAIL] 归档副本复验不通过，已删除：", file=sys.stderr)
        for err in check.errors:
            print(f"  - {err}", file=sys.stderr)
        return 1

    readme_updated = update_archive_readme(
        archive_dir / "README.md",
        apk_name=dst.name,
        size=check.size,
        version=ver,
        version_code=code,
        sha256=check.sha256,
    )
    print(f"[OK] 归档副本复验通过（{check.size:,} B，sha256={check.sha256}）；README {'已登记' if readme_updated else '已含本版记录'}")

    state = load_state(ver, ROOT)
    state["stages"]["archive"] = {
        "ok": True,
        "path": str(dst),
        "size": check.size,
        "sha256": check.sha256,
    }
    save_state(ver, state, ROOT)
    return 0


# --------------------------------------------------------------- distribute
def _locate_arm64_apk(version: str, explicit: Path | None, repo_root: Path = ROOT) -> Path:
    if explicit is not None:
        if not explicit.is_file():
            raise RuntimeError(f"指定 APK 不存在：{explicit}")
        return explicit.resolve()
    name = f"shangke-v{version}-arm64-v8a-release.apk"
    for folder in (
        repo_root / "build_qa" / f"release-{version}" / "ci-apks",
        repo_root / "androidApp" / "build" / "outputs" / "apk" / "release",
        rc.resolve_archive_dir(repo_root),
    ):
        cand = folder / name
        if cand.is_file():
            return cand.resolve()
    raise RuntimeError(f"未在构建目录或归档目录找到 {name}")


def cmd_distribute(args: argparse.Namespace) -> int:
    ver, _ = resolve_version_and_code(args.version, repo_root=ROOT)
    try:
        arm64 = _locate_arm64_apk(ver, args.apk, ROOT)
    except RuntimeError as exc:
        print(f"[FAIL] {exc}", file=sys.stderr)
        return 1

    channels = [c.strip().lower() for c in args.channels.split(",") if c.strip()]
    invalid = [c for c in channels if c not in ("baidu", "quark")]
    if invalid:
        print(f"[FAIL] 未知分发渠道：{invalid}（仅支持 baidu, quark）", file=sys.stderr)
        return 1

    state = load_state(ver, ROOT)
    dist_state = state["stages"].setdefault("distribute", {})
    any_fail = False

    for ch in channels:
        if ch == "baidu":
            cmd = [
                sys.executable,
                str(ROOT / "scripts" / "baidu_publish_apk.py"),
                "--version", ver,
                "--apk", str(arm64),
                "--keep-share",
            ]
            if args.dry_run:
                cmd.append("--dry-run")
        else:
            cmd = [
                sys.executable,
                str(ROOT / "scripts" / "quark_publish_apk.py"),
                "--apk", str(arm64),
            ]
            if args.dry_run:
                cmd.append("--dry-run")

        print(f"\n>>> 分发渠道 [{ch}] …")
        r = run_cmd(cmd, cwd=ROOT, timeout=1800)
        if r.stdout.strip():
            print(r.stdout.strip())
        if r.returncode != 0:
            any_fail = True
            err_tail = (r.stderr or r.stdout or f"rc={r.returncode}").strip().splitlines()[-3:]
            print(f"[FAIL] 渠道 [{ch}] 失败：" + " | ".join(err_tail), file=sys.stderr)
            if not args.dry_run:
                dist_state[ch] = {"ok": False, "error": " | ".join(err_tail)}
        else:
            print(f"[OK] 渠道 [{ch}] 完成")
            if not args.dry_run:
                dist_state[ch] = {"ok": True, "apk": arm64.name}

    if not args.dry_run:
        save_state(ver, state, ROOT)

    if any_fail:
        print("\n[WARN] 部分分发渠道未完成；修复授权/网络后可针对失败渠道重跑：", file=sys.stderr)
        print(f"       python scripts/release.py distribute --version {ver} --channels <baidu|quark>", file=sys.stderr)
        return 1
    return 0


# ------------------------------------------------------------------ website
def check_distribution_guard(version: str, repo_root: Path = ROOT) -> tuple[bool, list[str]]:
    """检查分发状态是否允许安全推进官网更新与部署（防止 App 弹窗早于网盘可用）。"""
    state = load_state(version, repo_root)
    dist = state.get("stages", {}).get("distribute", {})
    if not dist:
        return False, ["尚无本版本的网盘分发成功记录（请先运行 release.py distribute，或显式 --allow-partial-dist）"]
    ok_channels = [k for k, v in dist.items() if isinstance(v, dict) and v.get("ok") is True]
    failed_channels = [k for k, v in dist.items() if isinstance(v, dict) and v.get("ok") is False]
    if not ok_channels:
        return False, [f"全部已尝试网盘渠道均失败：{failed_channels}；先完成至少一个主分发渠道上传再更新官网"]
    warnings = [f"以下分发渠道尚未成功：{failed_channels}"] if failed_channels else []
    return True, warnings


def cmd_website(args: argparse.Namespace) -> int:
    ver, code = resolve_version_and_code(args.version, repo_root=ROOT)
    tag = f"v{ver}"

    if not args.allow_unreleased and not args.dry_run:
        rel_state, _, rel_err = query_gh_release(tag, ROOT)
        if rel_state != "published":
            print(
                f"[FAIL] GitHub Release {tag} 尚未正式发布（当前={rel_state} {rel_err}），"
                f"拒绝推进官网正式版本同步（确需跳过请传 --allow-unreleased）",
                file=sys.stderr,
            )
            return 1

    if args.deploy and not args.allow_partial_dist and not args.dry_run:
        ok_dist, dist_msgs = check_distribution_guard(ver, ROOT)
        if not ok_dist:
            for msg in dist_msgs:
                print(f"[FAIL] 官网部署守门拦截：{msg}", file=sys.stderr)
            return 1
        for msg in dist_msgs:
            print(f"[WARN] {msg}")

    try:
        res = sw.sync_website(
            version=ver,
            version_code=code,
            dry_run=args.dry_run,
            no_deploy=True,
            repair_changelog=args.repair_changelog,
            update_version_json=not args.no_version_json,
            allow_unreleased=args.allow_unreleased,
            verify_live=False,
            repo_root=ROOT,
        )
    except (RuntimeError, ValueError, OSError) as exc:
        print(f"[FAIL] 官网文件同步失败：{exc}", file=sys.stderr)
        return 1

    if args.dry_run:
        return 0

    chk = run_cmd([sys.executable, str(ROOT / "scripts" / "check_version_sync.py")], cwd=ROOT, timeout=90)
    if chk.stdout.strip():
        print(chk.stdout.strip())
    if chk.returncode != 0:
        print("[FAIL] check_version_sync.py 未通过，已中止后续官网提交与部署", file=sys.stderr)
        return 1

    if args.commit:
        diff = run_cmd(["git", "diff", "--name-only", "--", "website"], cwd=ROOT, timeout=30)
        changed = [ln.strip() for ln in diff.stdout.splitlines() if ln.strip()]
        if changed:
            add = run_cmd(["git", "add", "--", *changed], cwd=ROOT, timeout=30)
            if add.returncode != 0:
                print(f"[FAIL] 暂存官网文件失败：{add.stderr.strip()}", file=sys.stderr)
                return 1
            msg = f"docs(website): 同步 v{ver} 更新日志 v{ver}"
            cm = run_cmd(["git", "commit", "-m", msg], cwd=ROOT, timeout=120)
            if cm.returncode != 0:
                print(f"[FAIL] 提交官网改动失败：{(cm.stdout + cm.stderr).strip()}", file=sys.stderr)
                return 1
            print(f"[OK] 已单独提交官网改动（{len(changed)} 个文件）：{msg}")
        else:
            print("[SKIP] website/ 无新增改动，跳过单独提交")

    preview_url = None
    deployed = False
    if args.deploy:
        if args.deploy_mode == "ci":
            gh = rc.find_executable(["gh.exe", "gh"])
            if not gh:
                print("[FAIL] 未找到 gh CLI，无法触发 website-deploy.yml", file=sys.stderr)
                return 1
            branch = git_current_branch(ROOT) or "main"
            trig = run_cmd([gh, "workflow", "run", "website-deploy.yml", "--ref", branch], cwd=ROOT, timeout=60)
            if trig.returncode != 0:
                print(f"[FAIL] 触发 website-deploy.yml 失败：{trig.stderr.strip()}", file=sys.stderr)
                return 1
            print("[OK] 已触发 GitHub Actions website-deploy.yml，请在 Actions 查看部署日志")
            deployed = True
        else:
            try:
                preview_url = sw.deploy_pages(website_dir=ROOT / "website", repo_root=ROOT, dry_run=False)
                deployed = True
            except RuntimeError as exc:
                print(f"[FAIL] {exc}", file=sys.stderr)
                return 1

    live_problems: list[str] = []
    if args.verify_live or (deployed and args.deploy_mode == "local"):
        live_problems = sw.verify_live_site(ver, code, preview_url=preview_url)
        for prob in live_problems:
            print(f"[WARN] {prob}")

    state = load_state(ver, ROOT)
    state["stages"]["website"] = {
        "ok": not live_problems,
        "changedFiles": res.get("changedFiles", []),
        "deployed": deployed,
        "deployMode": args.deploy_mode if deployed else None,
        "previewUrl": preview_url,
        "liveProblems": live_problems,
    }
    save_state(ver, state, ROOT)
    return 1 if (args.verify_live and live_problems) else 0


# ----------------------------------------------------------------- sync-git
def _push_ref_bounded(
    remote: str,
    ref: str,
    repo_root: Path,
    is_tag: bool = False,
    direct: bool = False,
    attempts: int = 3,
    backoff_sec: int = 20,
) -> tuple[bool, str]:
    """按 workflow.md 有界重试推送：遇 schannel 抖动等待探活重试，遇凭据故障回退 push_via_wincred.py。"""
    for attempt in range(1, attempts + 1):
        cmd = ["git"]
        if direct:
            cmd += ["-c", "http.proxy=", "-c", "https.proxy="]
        cmd += ["push", remote, ref]
        r = run_cmd(cmd, cwd=repo_root, timeout=180)
        if r.returncode == 0:
            return True, f"git push {remote} {ref} 成功"
        combined = (r.stdout + "\n" + r.stderr).lower()
        if any(pat in combined for pat in CREDENTIAL_PATTERNS):
            helper_cmd = [sys.executable, str(repo_root / "scripts" / "push_via_wincred.py"), "--remote", remote]
            if is_tag:
                helper_cmd += ["--tag", ref]
            else:
                helper_cmd += ["--branch", ref]
            if direct:
                helper_cmd.append("--direct")
            fb = run_cmd(helper_cmd, cwd=repo_root, timeout=180)
            if fb.returncode == 0:
                return True, f"通过 push_via_wincred.py 推送 {remote} {ref} 成功"
            return False, f"wincred 备用推送失败：{(fb.stdout + fb.stderr).strip()[-300:]}"
        if any(pat in combined for pat in SCHANNEL_PATTERNS) and attempt < attempts:
            print(f"[WARN] {remote} {ref} 遇到 schannel 握手抖动（第 {attempt}/{attempts} 次），等待 {backoff_sec}s 后探活重推…")
            time.sleep(backoff_sec)
            run_cmd(["git", "ls-remote", "--heads", remote, "main"], cwd=repo_root, timeout=30)
            continue
        return False, (r.stderr or r.stdout or f"rc={r.returncode}").strip()[-300:]
    return False, "超过最大重试次数"


def cmd_sync_git(args: argparse.Namespace) -> int:
    ver, _ = resolve_version_and_code(args.version, repo_root=ROOT)
    tag = f"v{ver}"
    branch = args.branch or git_current_branch(ROOT) or "main"
    remotes = [r.strip() for r in args.remotes.split(",") if r.strip()]

    if args.dry_run:
        print(f"[dry-run] 将同步分支 {branch} 与标签 {tag} 到远端：{remotes}")
        return 0

    # 如果本地还没有该 tag，但 origin 已有，先 fetch 下来
    has_local_tag = run_cmd(["git", "rev-parse", "--verify", f"refs/tags/{tag}"], cwd=ROOT, timeout=30).returncode == 0
    if not has_local_tag:
        run_cmd(["git", "fetch", "origin", "tag", tag], cwd=ROOT, timeout=60)
        has_local_tag = run_cmd(["git", "rev-parse", "--verify", f"refs/tags/{tag}"], cwd=ROOT, timeout=30).returncode == 0

    any_fail = False
    sync_summary: dict[str, dict] = {}
    for remote in remotes:
        ok_b, msg_b = _push_ref_bounded(remote, branch, ROOT, is_tag=False, direct=args.direct)
        print(f"  [{'OK  ' if ok_b else 'FAIL'}] {remote}/{branch}: {msg_b}")
        ok_t, msg_t = (True, "未推送（本地与 origin 尚无该 tag）")
        if has_local_tag and not args.skip_tag:
            ok_t, msg_t = _push_ref_bounded(remote, tag, ROOT, is_tag=True, direct=args.direct)
            print(f"  [{'OK  ' if ok_t else 'FAIL'}] {remote} tag {tag}: {msg_t}")
        sync_summary[remote] = {"branchOk": ok_b, "tagOk": ok_t}
        if not ok_b or not ok_t:
            any_fail = True

    state = load_state(ver, ROOT)
    state["stages"]["sync_git"] = {"ok": not any_fail, "remotes": sync_summary}
    save_state(ver, state, ROOT)
    return 1 if any_fail else 0


# ----------------------------------------------------------------- finalize
def cmd_finalize(args: argparse.Namespace) -> int:
    ver, code = resolve_version_and_code(args.version, repo_root=ROOT)
    tag = f"v{ver}"
    state = load_state(ver, ROOT)
    lines: list[str] = [
        f"本轮正式发布 v{ver} / versionCode {code}。",
        "",
    ]

    verify_stage = state.get("stages", {}).get("verify", {})
    apks = verify_stage.get("apks", {})
    if apks:
        lines.append(f"三包校验（versionCode {code} / versionName {ver} / 单 ABI / V2 生产证书一致）：")
        for name, meta in sorted(apks.items()):
            lines.append(f"- {name}：{meta.get('size', 0):,} B，SHA-256 `{meta.get('sha256', '')}`")
        lines.append("")

    gh_state, gh_data, gh_err = query_gh_release(tag, ROOT)
    if gh_state == "published" and gh_data:
        lines.append(f"GitHub Release：{gh_data.get('url', '')}（draft=false，prerelease=false，资产 {len(gh_data.get('assets', []))} 个）。")
    else:
        lines.append(f"GitHub Release 状态：{gh_state}（{gh_err or '未正式发布'}）。")

    for remote in ("origin", "gitee"):
        st_t, sha_t = query_remote_tag(remote, tag, ROOT)
        lines.append(f"- {remote} tag {tag}：{sha_t[:12] if st_t == 'occupied' else st_t}")

    archive_path = rc.resolve_archive_dir(ROOT) / f"shangke-v{ver}-arm64-v8a-release.apk"
    lines.append(f"- arm64 本地归档：{'已就位 ' + str(archive_path) if archive_path.is_file() else '未归档'}")

    dist_stage = state.get("stages", {}).get("distribute", {})
    for ch in ("baidu", "quark"):
        ch_info = dist_stage.get(ch)
        if isinstance(ch_info, dict) and ch_info.get("ok"):
            lines.append(f"- {ch} 网盘分发：已完成")
        else:
            lines.append(f"- {ch} 网盘分发：未完成（{(ch_info or {}).get('error', '未执行')}）")

    web_stage = state.get("stages", {}).get("website", {})
    lines.append(f"- 官网部署：{'已完成 ' + str(web_stage.get('previewUrl') or '') if web_stage.get('deployed') else '未执行'}")
    lines.append(f"- 真机装机：{'已实测' if args.installed else '未做真机装机实测'}")

    summary_text = "\n".join(lines) + "\n"
    summary_path = release_work_dir(ver, ROOT) / "summary.md"
    summary_path.write_text(summary_text, encoding="utf-8")
    print(summary_text)
    print(f"[OK] 发布纪要已生成：{summary_path}")

    if args.write_worklog:
        wl = ROOT / "tools" / "worklog" / "worklog.py"
        if not wl.is_file():
            print(f"[WARN] 未找到 {wl}，无法自动追加工作日志（独立 worktree 需从主工作区复制或回主工作区执行）")
            return 0
        today = datetime.date.today().isoformat()
        summary_line = args.summary or f"完成 v{ver} 正式构建、发布与分发收尾"
        r = run_cmd(
            [
                sys.executable, str(wl), "append",
                "--date", today,
                "--version", ver,
                "--code", str(code),
                "--type", "BUILD",
                "--summary", summary_line,
                "--body-file", str(summary_path),
            ],
            cwd=ROOT,
            timeout=60,
        )
        if r.returncode != 0:
            print(f"[FAIL] 追加工作日志失败：{(r.stdout + r.stderr).strip()}", file=sys.stderr)
            return 1
        print("[OK] 已追加到工作日志顶部")
    return 0


# ---------------------------------------------------------------------- CLI
def build_parser() -> argparse.ArgumentParser:
    ap = argparse.ArgumentParser(prog="release.py", description="上课 · ShangKeSchedule 统一分阶段发版 CLI")
    sub = ap.add_subparsers(dest="stage", required=True)

    p_doc = sub.add_parser("doctor", help="发版前一次性检查全部本机工具链、签名与网盘/官网授权状态")
    p_doc.add_argument("--version", help="目标版本号（默认读取 build.gradle.kts）")
    p_doc.add_argument("--skip-network", action="store_true", help="离线体检，不联网检查 gh/网盘登录态")
    p_doc.add_argument("--strict", action="store_true", help="任意 WARN 也返回非 0")
    p_doc.add_argument("--json", action="store_true", help="输出机器可读 JSON")
    p_doc.set_defaults(func=cmd_doctor)

    p_pre = sub.add_parser("preflight", help="发布前对表（CHANGELOG、全量静态门禁、tag/Release 占用检查）")
    p_pre.add_argument("--version", help="目标版本号")
    p_pre.add_argument("--require-private", action="store_true", help="涉及适配脚本时强制检查私有适配仓库")
    p_pre.add_argument("--skip-checks", action="store_true", help="跳过 project_checks.py --full（仅在刚通过同输入检查时）")
    p_pre.add_argument("--skip-network", action="store_true", help="离线模式，不查远端 tag/Release")
    p_pre.add_argument("--remotes", default="origin,gitee", help="检查 tag 的远端列表（逗号分隔）")
    p_pre.set_defaults(func=cmd_preflight)

    p_bld = sub.add_parser("build", help="本地签名构建或 CI 构建并下载产物")
    p_bld.add_argument("--version", help="目标版本号")
    p_bld.add_argument("--mode", choices=["local", "ci"], default="local", help="构建方式（默认 local）")
    p_bld.add_argument("--rerun-tasks", action="store_true", help="本地构建强制 --rerun-tasks")
    p_bld.add_argument("--ref", help="CI 模式目标分支（默认当前分支）")
    p_bld.add_argument("--run-id", help="CI 模式接管指定 Run ID")
    p_bld.add_argument("--dry-run", action="store_true", help="只打印将执行的构建动作")
    p_bld.set_defaults(func=cmd_build)

    p_vfy = sub.add_parser("verify", help="三包逐项核验（版本 / 单 ABI / V2 签名 / 生产证书 / SHA-256）")
    p_vfy.add_argument("--version", help="目标版本号")
    p_vfy.add_argument("--apk-dir", type=Path, help="APK 所在目录（默认自动定位）")
    p_vfy.add_argument("--expected-cert", default=None, help="期望签名证书 SHA-256（默认使用生产证书指纹）")
    p_vfy.add_argument("--write-sha256sums", type=Path, help="校验通过后生成 SHA256SUMS 文件路径")
    p_vfy.add_argument("--github-summary", action="store_true", help="将校验汇总表追加到 GITHUB_STEP_SUMMARY")
    p_vfy.set_defaults(func=cmd_verify)

    p_gh = sub.add_parser("github", help="创建或续传 Draft Release，核验正文与资产，显式 --publish 转正式")
    p_gh.add_argument("--version", help="目标版本号")
    p_gh.add_argument("--apk-dir", type=Path, help="已校验 APK 目录")
    p_gh.add_argument("--target", help="发布提交完整 40 位 SHA（默认当前 HEAD）")
    p_gh.add_argument("--publish", action="store_true", help="核验全通过后立即转正式（默认停在草稿）")
    p_gh.add_argument("--with-baidu", action="store_true", help="转正式后顺带执行一次百度网盘同步")
    p_gh.add_argument("--dry-run", action="store_true", help="只打印将执行的动作")
    p_gh.set_defaults(func=cmd_github)

    p_arc = sub.add_parser("archive", help="归档并复验 arm64 正式包到 releases/arm64/，幂等更新 README.md")
    p_arc.add_argument("--version", help="目标版本号")
    p_arc.add_argument("--apk-dir", type=Path, help="源 APK 目录")
    p_arc.add_argument("--archive-dir", type=Path, help="显式指定归档目录（默认自动探测 releases/arm64）")
    p_arc.add_argument("--dry-run", action="store_true", help="只打印将执行的归档动作")
    p_arc.set_defaults(func=cmd_archive)

    p_dist = sub.add_parser("distribute", help="分发 arm64 正式包到百度网盘与夸克网盘（渠道解耦可断点重跑）")
    p_dist.add_argument("--version", help="目标版本号")
    p_dist.add_argument("--apk", type=Path, help="显式指定 arm64 正式包路径")
    p_dist.add_argument("--channels", default="baidu,quark", help="要分发的渠道（逗号分隔：baidu,quark）")
    p_dist.add_argument("--dry-run", action="store_true", help="仅预演检查，不上传")
    p_dist.set_defaults(func=cmd_distribute)

    p_web = sub.add_parser("website", help="同步官网配置、提交并部署到 Cloudflare Pages（带网盘就绪守门）")
    p_web.add_argument("--version", help="目标版本号")
    p_web.add_argument("--repair-changelog", action="store_true", help="顺带修复 changelog.html 历史退化标题与空壳")
    p_web.add_argument("--no-version-json", action="store_true", help="暂不更新 website/version.json")
    p_web.add_argument("--commit", action="store_true", help="单独提交本次变更的 website/* 文件")
    p_web.add_argument("--deploy", action="store_true", help="部署 website/ 到 Cloudflare Pages")
    p_web.add_argument("--deploy-mode", choices=["local", "ci"], default="local", help="部署方式：local wrangler 或 ci workflow")
    p_web.add_argument("--verify-live", action="store_true", help="核验线上 shangke.asia 与 version.json")
    p_web.add_argument("--allow-unreleased", action="store_true", help="放行尚未正式发布的 Release 状态")
    p_web.add_argument("--allow-partial-dist", action="store_true", help="网盘分发尚未就绪时仍放行部署并记待办")
    p_web.add_argument("--dry-run", action="store_true", help="只预览改动，不写盘不部署")
    p_web.set_defaults(func=cmd_website)

    p_git = sub.add_parser("sync-git", help="双端同步分支与发布 tag（origin / gitee），自动处理重试与凭据回退")
    p_git.add_argument("--version", help="目标版本号")
    p_git.add_argument("--branch", help="待推送分支（默认当前分支）")
    p_git.add_argument("--remotes", default="origin,gitee", help="远端列表（逗号分隔）")
    p_git.add_argument("--skip-tag", action="store_true", help="只推分支，不推 tag")
    p_git.add_argument("--direct", action="store_true", help="代理故障时绕过代理直连")
    p_git.add_argument("--dry-run", action="store_true", help="只打印计划，不推送")
    p_git.set_defaults(func=cmd_sync_git)

    p_fin = sub.add_parser("finalize", help="终态回查并生成发布纪要，可选自动追加工作日志")
    p_fin.add_argument("--version", help="目标版本号")
    p_fin.add_argument("--write-worklog", action="store_true", help="调用 tools/worklog/worklog.py append 追加工作日志")
    p_fin.add_argument("--summary", help="工作日志摘要行")
    p_fin.add_argument("--installed", action="store_true", help="标记已完成真机装机实测")
    p_fin.set_defaults(func=cmd_finalize)

    return ap


def main(argv: list[str] | None = None) -> int:
    rc.configure_utf8_stdio()
    parser = build_parser()
    args = parser.parse_args(argv)
    try:
        return int(args.func(args))
    except (RuntimeError, ValueError, OSError) as exc:
        print(f"[FAIL] {exc}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
