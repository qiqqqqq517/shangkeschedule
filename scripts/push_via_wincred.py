"""本机推送助手：绕开 git 凭据链，直接用 wincred helper 取令牌推送。

**为什么需要它**：本机 `git push` 的凭据链不可靠 ——
`~/.gitconfig` 里曾出现空值 `credential.helper =` 覆盖系统级 helper-selector，
之后又有写法错误的 `!\\"...\\"`（引号被转义，git 无法执行）等多行污染；
`git credential fill` 时常报
`could not read Password for 'https://qiqqqqq517@github.com': terminal prompts disabled`。
但**凭据本身一直好好的**，存在 Windows 凭据管理器里，用 wincred helper 能稳定取到。

本脚本显式定位 `git-credential-wincred.exe` 并直接调用它取凭据，再把令牌注入 URL 完成推送，
全程不依赖 git 的 helper 配置。

用法：
  python scripts/push_via_wincred.py                       # 推当前分支到 origin（默认走 git 配置的代理）
  python scripts/push_via_wincred.py --remote gitee        # 指定远端
  python scripts/push_via_wincred.py --remote gitee --tag v4.84.0  # 推送发布 tag 并独立核验
  python scripts/push_via_wincred.py --dry-run             # 只验证凭据可取，不推送
  python scripts/push_via_wincred.py --direct              # 绕过代理直连（代理故障时备用）

推送后请用 `git ls-remote --heads <remote> <branch>` 独立核验 ——
远端是否真的收到提交，只有它能确认（本项目曾出现「push 看似执行、远端未动」）。
"""
import argparse
import glob
import os
import re
import subprocess
import sys

try:
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
except Exception:
    pass

# 常见的 wincred helper 位置（含各版本 PortableGit）
CANDIDATE_PATTERNS = (
    r"C:\Program Files\Git\mingw64\bin\git-credential-wincred.exe",
    r"C:\Program Files\Git\mingw64\libexec\git-core\git-credential-wincred.exe",
    r"C:\Program Files (x86)\Git\mingw64\bin\git-credential-wincred.exe",
    os.path.expandvars(r"%USERPROFILE%\.workbuddy\binaries\PortableGit\versions\*\mingw64\bin\git-credential-wincred.exe"),
    os.path.expandvars(r"%USERPROFILE%\scoop\apps\git\current\mingw64\bin\git-credential-wincred.exe"),
)


def find_helper():
    for pat in CANDIDATE_PATTERNS:
        for hit in glob.glob(pat):
            if os.path.exists(hit):
                return hit
    # 兜底：问 git 自己的 exec-path
    try:
        r = subprocess.run(["git", "--exec-path"], capture_output=True, text=True)
        cand = os.path.join(r.stdout.strip(), "git-credential-wincred.exe")
        if os.path.exists(cand):
            return cand
    except Exception:
        pass
    return None


def run(args, **kw):
    return subprocess.run(args, capture_output=True, text=True, **kw)


def get_credential(helper, host="github.com"):
    p = run([helper, "get"], input=f"protocol=https\nhost={host}\n\n")
    if p.returncode != 0 and not p.stdout.strip():
        return None, None, p.stderr.strip()
    u = re.search(r"^username=(.*)$", p.stdout, re.M)
    t = re.search(r"^password=(.*)$", p.stdout, re.M)
    return (u.group(1).strip() if u else None), (t.group(1).strip() if t else None), None


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--remote", default="origin")
    target = ap.add_mutually_exclusive_group()
    target.add_argument("--branch", default=None, help="待推送分支（默认当前分支）")
    target.add_argument("--tag", default=None, help="待推送发布 tag，例如 v4.84.0")
    ap.add_argument("--dry-run", action="store_true")
    ap.add_argument("--direct", action="store_true",
                    help="绕过代理直连（默认走 git 配置的代理：2026-09-29 实测代理通、直连 Connection was reset）")
    args = ap.parse_args()

    helper = find_helper()
    if not helper:
        print("[push] ❌ 找不到 git-credential-wincred.exe（请手动指定路径）")
        return 1
    print(f"[push] wincred helper = {helper}")

    url = run(["git", "remote", "get-url", args.remote]).stdout.strip()
    if not url:
        print(f"[push] ❌ 取不到远端 {args.remote} 的 URL")
        return 1
    m = re.match(r"https://([^/]+)/(.+?)(?:\.git)?$", url)
    if not m:
        print(f"[push] ❌ 远端 URL 不是 https 形式，本脚本不适用：{url}")
        return 1
    host, path = m.group(1), m.group(2)

    user, tok, err = get_credential(helper, host)
    if not user or not tok:
        print(f"[push] ❌ 未取到凭据：{err or '返回为空'}")
        print("       请确认 Windows 凭据管理器里存有 git:https://%s" % host)
        return 1
    # 刻意不打印令牌的任何片段（含前缀）：stdout 会被 CI/终端历史/日志留存。
    print(f"[push] user={user} token_len={len(tok)} (令牌内容不打印)")

    if args.dry_run:
        print("[push] --dry-run：凭据可取，未执行推送")
        return 0

    if args.tag:
        ref_spec = f"refs/tags/{args.tag}"
        local_r = run(["git", "rev-parse", f"{ref_spec}^{{commit}}"])
        if local_r.returncode != 0:
            print(f"[push] ❌ 本地不存在 tag {args.tag}")
            return 1
        local = local_r.stdout.strip()
        push_ref = ref_spec
    else:
        branch = args.branch or run(["git", "rev-parse", "--abbrev-ref", "HEAD"]).stdout.strip()
        local = run(["git", "rev-parse", "HEAD"]).stdout.strip()
        push_ref = branch

    push_url = f"https://{user}:{tok}@{host}/{path}.git"
    git_args = ["git"]
    if args.direct:
        # 直连降级为备用路径：2026-09-26 时代理坏、直连通；2026-09-29 复测反转 ——
        # 代理（127.0.0.1:7897）通，清空代理直连反而报 Connection was reset。
        # 本机网络会漂移，故默认跟随 git 配置（走代理），仅代理故障时手动 --direct 一试。
        git_args += ["-c", "http.proxy=", "-c", "https.proxy="]
    git_args += ["push", push_url, push_ref]
    r = run(git_args)
    out = (r.stdout + r.stderr).replace(tok, "***")
    for line in out.splitlines():
        print("  " + line)
    print(f"[push] RC={r.returncode}")
    if r.returncode != 0:
        return r.returncode

    if args.tag:
        ls = run(["git", "ls-remote", "--tags", args.remote, f"refs/tags/{args.tag}", f"refs/tags/{args.tag}^{{}}"]).stdout
        lines = [ln.strip() for ln in ls.splitlines() if ln.strip()]
        remote_sha = ""
        for ln in lines:
            if ln.endswith("^{}"):
                remote_sha = ln.split()[0]
                break
        if not remote_sha and lines:
            remote_sha = lines[0].split()[0]
        print(f"[push] 远端 {args.remote} tag {args.tag} = {remote_sha or '(空)'}")
        print(f"[push] 本地 tag commit = {local}")
        ok = remote_sha == local
        print("[push] ✅ 一致" if ok else "[push] ⚠️ 远端与本地不一致，请检查")
        return 0 if ok else 1

    verify = run(["git", "ls-remote", "--heads", args.remote, push_ref]).stdout.strip()
    print(f"[push] 远端 {args.remote}/{push_ref} = {verify.split()[0] if verify else '(空)'}")
    print(f"[push] 本地 HEAD = {local}")
    ok = verify.startswith(local)
    print("[push] ✅ 一致" if ok else "[push] ⚠️ 远端与本地不一致，请检查")
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main())
