# 正式版构建与发布手册

> 仅在正式版构建/发布任务加载。通用开发、版本迭代、授权与凭据故障见 [开发流程](workflow.md)。
> 本文是发布细则的唯一维护位置；历史日志记录当时结果，不替代本流程。

## 0. 完成标准、总控入口与构建选择

仅请求构建时完成 §1–§3 与构建记录；用户要求发版时才执行下面的完整发布流程。

完整发版必须完成：环境体检 → CHANGELOG 与发布前对表 → 发布提交双端同步 → 构建 → 三包校验 → GitHub Release → arm64 归档 → 百度/夸克网盘分发 → 官网单独提交并部署 → 双端收尾与日志/IMA。失败或待授权的环节如实保留为未完成。

所有发版脚本均已入库 `scripts/`（跨 worktree 可用），统一入口为 `scripts/release.py`（全阶段幂等、可断点续跑、支持 `--dry-run`）：

```powershell
$env:PYTHONUTF8=1
python scripts/release.py doctor                     # 0. 发版前一次性体检（工具链、签名、gh、网盘、wrangler）
python scripts/release.py preflight                  # 1. 对表（CHANGELOG、全量静态门禁、tag/Release 占用）
python scripts/release.py build --mode local         # 2. 构建（或 --mode ci）
python scripts/release.py verify                     # 3. 三包逐项校验 + 落盘 verify-report.json
python scripts/release.py github                     # 4a. 建/续传 Draft Release + 草稿正文防乱码与三资产核验
python scripts/release.py github --publish           # 4b. 复核无误后转正式
python scripts/release.py archive                    # 5. arm64 归档到 releases/arm64/ + 复验 + 更新归档 README
python scripts/release.py distribute                 # 6. 百度 + 夸克分发（渠道解耦，单渠道失败可重跑）
python scripts/release.py website --commit --deploy  # 7. 官网同步（含 version.json/JSON-LD）、单独提交、部署与核验
python scripts/release.py sync-git                   # 8. origin / gitee 双端同步 main 与发布 tag
python scripts/release.py finalize --write-worklog   # 9. 终态回查并生成发布纪要/工作日志
```

用户明确要求不部署官网时，本轮去掉 `--deploy` 并记录该环节未完成；网盘与本地官网配置可按授权继续同步。

- **本地/CI 二选一**，两者均可用于正式发布，实际产物均须过同一套 `release.py verify` 校验。`android-build.yml` 仅手动 `workflow_dispatch`，环境为 `Release-Signing`，现已内置三包版本/单 ABI/V2 签名校验并附带 `SHA256SUMS.txt`。
- 对外发布用手动 `release.py github` / `gh release create`；`android-release.yml` 保持 disabled，不启用自动发布链路。
- 构建输入必须对应明确且已推送的发布提交；不混入其他会话改动，不重复 bump 已迭代版本。
- CI 环境保护/secret 等远端状态在选择 CI 时现场核对，不沿用历史运行 ID 或审批等待时长。签名 secret 名为 `KEYSTORE_BASE64/KEYSTORE_PASSWORD/KEY_ALIAS/KEY_PASSWORD`，官网云端部署 secret 名为 `CLOUDFLARE_API_TOKEN/CLOUDFLARE_ACCOUNT_ID`；均不输出值。有 push 权限者修改 workflow 可读取仓库 secret，相关权限策略变更需用户授权。
- 资源仓库克隆失败时 workflow 可回退内置索引/资源；确认回退完整再继续，不把历史字节数/目录数当校验依据。

| 本机依赖 | 自动探测与检查（`python scripts/release.py doctor`） |
| --- | --- |
| JBR / JDK | 自动按 `SHANGKE_JAVA_HOME` → `JAVA_HOME` → Android Studio `jbr` → `../.build/jdk` 探测 |
| SDK 工具 | 自动按 `ANDROID_HOME` / `local.properties` / `D:\Android\SDK` / `../.build/android-sdk` 探测最新 `build-tools` 中的 `aapt2` 与 `apksigner` |
| 本地签名 | `androidApp/keystore.properties` + `androidApp/shangkeschedule-release.jks`，已忽略，不提交 |
| 远程适配网关 | `adapter_secrets.properties` 或 `SHANGKE_ADAPTER_WORKER_URL` / `SHANGKE_ADAPTER_APP_SECRET` |
| GitHub | `gh auth status` 确认账号 `qiqqqqq517` 与仓库；令牌用 `gh auth token`，不回显 |
| 分发与官网 | `bdpan`（百度）、`~/.dsh/skills/quarkclouddrive/`（夸克）、本机 `wrangler`/`npx.cmd` 或云端 `website-deploy.yml` |

## 1. 环境体检与发布前对表

在改动或发版前先运行 `python scripts/release.py doctor`，一次性核实全部必需工具链以及百度/夸克/Wrangler 授权状态，避免 Release 发出后才发现网盘令牌过期或部署环境缺失。

1. `CHANGELOG.md` 顶部必须已有 `### vX.Y.Z（YYYY-MM-DD）· 发布说明`；按功能/修复/外观/构建写实际内容，包含 `versionCode`、三个 ABI。**先写声明再发布**。
2. 本批次尚未迭代时用 `python scripts/bump_version.py --bump <patch|minor|major> --bump-only` 递增一次；已有已验证版本则沿用。
3. 完成源码提交所需验证，提交并推送发布提交，记录 SHA；后续官网提交不改变这个取材 SHA。
4. 运行统一对表（内置 `project_checks.py --full`、CHANGELOG 段落核对、双端 tag 占用与 GitHub Release 状态查询；涉及适配时加 `--require-private`）：

```powershell
$env:PYTHONUTF8=1
python scripts/release.py preflight
# 涉及适配脚本/索引时：
python scripts/release.py preflight --require-private
```

「尚无 Release」是预期可继续的情况，鉴权/网络失败不能当成未占用。不要因一次查询失败再次创建 Release；已有草稿或已发布版本时优先核验并续做，不重建/重复发布。

### 1.1 涉及适配脚本/索引时

按 [适配 SOP](../adapter-sop.md) §6.4/§8.1 核对主/私双落点，私有 `.adapter_private` 必须已 commit+push、工作区干净且 `HEAD=origin/main`；再从线上核对本次脚本 sha256 与新增特征串。仅跑 `build_index.py` 不算同步，旧远端可能覆盖包内新脚本。

适配体检由上述统一预检执行（包含真实 node 语法检查与危险 API 基线）；私有仓库缺失不能静默跳过。纯 UI/逻辑改动可跳过本小节。

## 2. 构建（二选一）

### 2.A 本地

并行会话用自己的干净 worktree，构建前复制本地配置/签名（`local.properties`、`adapter_secrets.properties`、`androidApp/keystore.properties` + `.jks`），均不入库。

```powershell
python scripts/release.py build --mode local
# 无法证明 UP-TO-DATE 产物包含本次变更时才追加 --rerun-tasks：
python scripts/release.py build --mode local --rerun-tasks
```

`release.py build --mode local` 自动注入探测到的 `JAVA_HOME` 并强制携带 `-PrequireAdapterRemoteConfig=true`（缺远程适配配置时构建立即失败，防止产出「远程同步未启用」的包），构建后检查 APK mtime 是否晚于 `HEAD` 提交时间。

### 2.B CI

```powershell
python scripts/release.py build --mode ci --ref main
# 或接管已有指定 run_id（必须确认 headSha 等于发布提交 SHA）：
python scripts/release.py build --mode ci --run-id <run-id>
```

命令按 `headSha == HEAD` 精确定位本次运行（不盲取最新一条），等待 `success` 后下载 `app-release-apk` 到 `build_qa/release-X.Y.Z/ci-apks`。CI 内置校验不能替代本机下载后的 `release.py verify`。

## 3. 三包逐项校验（任一失败停止发布）

实际待上传文件必须恰好是 `shangke-vX.Y.Z-<abi>-release.apk` 三包，ABI 为 `arm64-v8a/armeabi-v7a/x86_64`，无额外混包：

```powershell
python scripts/release.py verify
```

脚本自动完成并落盘 `build_qa/release-X.Y.Z/verify-report.json`：

1. 三包数量恰好为 3、覆盖 3 个不同 ABI，且无同版本混包。
2. `aapt2 dump badging` 的 `versionCode`/`versionName` 等于源码版本，`native-code` 每包仅一项且与文件名一致。
3. `apksigner verify --verbose --print-certs` 通过 V2 签名校验，三包证书 SHA-256 均为 `4ae49d8c97d881c7c249115b833f932c70f9b429624e88e68807e8fc2232475f`。
4. 记录每包字节数与 SHA-256；后续上传、归档与核验均使用这同一份文件。不能绕过校验在网页手工上传。

## 4. GitHub Release

默认用 `release.py github`（底层调 `gh`）；确实不可用才读取 [REST 备用流程](release-rest-fallback.md)。

```powershell
# 第一步：创建或续传 Draft Release，自动跑 UTF-8 正文门禁与三资产 SHA-256 核验（默认停在草稿）
python scripts/release.py github
# 第二步：确认草稿、正文与三资产全部无误后转正式
python scripts/release.py github --publish
```

说明：
- 脚本文本抽取严格采用 UTF-8 无 BOM 写入 `build_qa/release-X.Y.Z/release-notes.md`，杜绝 PowerShell GBK 乱码。
- `scripts/check_release_body.py vX.Y.Z` 现优先调用 `gh release view`（并带 REST 草稿列表回退），**在草稿阶段即可直接核验正文逐字一致**。
- 远端草稿已存在时仅补传缺失或体积不符的资产并刷新正文，绝不重复创建。
- 转正式已与百度网盘上传解耦（单网盘令牌过期不再卡死 GitHub Release 转正式）；如需使用旧的一体化脚本，也可运行 `scripts/release_baidu_sync.py --version X.Y.Z --apk <arm64> [--skip-baidu|--baidu-only]`。

## 5. arm64 本地归档与网盘分发

### 5.1 arm64 本地归档

```powershell
python scripts/release.py archive
```

自动将已校验的当版 arm64 包复制到仓库外规范目录 `../releases/arm64/`（如 `D:\01项目\01课程表\releases\arm64\`；支持 `SHANGKE_RELEASE_ARCHIVE_DIR` 覆盖，并兼容旧目录 `正式版-arm64`），复制后逐字节比对 SHA-256 并再次执行 `aapt2` + `apksigner` 复验，随后幂等更新归档目录 `README.md`。一版一包，不入库、不提交。

### 5.2 百度与夸克网盘分发

**先完成网盘分发，再推送官网 `website/version.json` 与线上部署**，避免 App 内「发现新版本」弹窗早于网盘安装包就绪。

```powershell
# 预演检查（不上传）
python scripts/release.py distribute --dry-run
# 依次同步百度与夸克（单渠道失败不阻断另一渠道，记录到 state.json）
python scripts/release.py distribute
# 修复单个渠道授权后单独重跑该渠道：
python scripts/release.py distribute --channels baidu
python scripts/release.py distribute --channels quark
```

说明：
- 百度网盘使用官方 `bdpan` CLI 上传至「上课」目录，不覆盖同名文件并保留 `SITE.baidu` 现有分享链接；上传后仍需人工核验访客可见性与提取码可用。
- 夸克网盘使用 `~/.dsh/skills/quarkclouddrive/` 将当版 arm64 上传至「上课-课程表」，并把其余旧 `.apk` 移入「旧版本在此」。默认发版闸要求 GitHub Release 已正式发布（草稿和未发布均拦截，禁止为了通过而加 `--allow-unreleased`）。

## 6. 官网：同步、单独提交、部署与线上核验

```powershell
# 1) 仅同步本地官网文件并跑完整门禁（含 site.js、changelog.html、sitemap.xml、HTML 兜底文本、JSON-LD softwareVersion、version.json）
python scripts/release.py website
# 2) 确认 diff 后单独提交并部署到 Cloudflare Pages + 线上核验：
python scripts/release.py website --commit --deploy --verify-live
# 若本机无可用 wrangler，可改用云端 GitHub Actions 部署（先确保官网提交已推送）：
python scripts/release.py website --deploy --deploy-mode ci
```

安全约束：
- `release.py website --deploy` 默认检查 `build_qa/release-X.Y.Z/state.json` 中至少一个网盘分发渠道已成功；若网盘暂未就绪而用户明确要求先行部署官网，须显式传 `--allow-partial-dist` 并记录待办。
- `website/version.json` 必须指向最新**已发布** tag，由 `check_version_sync.py` 强制校核（同时校核 JSON-LD `softwareVersion`、`changelog.html` 标题层级 `<h2 class="tl-h">` 与零空壳条目）。
- 官网变动必须单独提交 `docs(website): 同步 vX.Y.Z 更新日志 vX.Y.Z`（精准暂存变更文件，禁止 `git add .`）。
- 线上核验使用 `curl.exe -sSL` 跟随 308 重定向；若 CDN 缓存延迟或命中 Cloudflare 挑战，等待数分钟后复查或查 `pages.dev` 预览链接，不重复部署。

## 7. 双端同步与收尾记录

```powershell
# 同步 main 与发布 tag vX.Y.Z 到 origin 与 gitee（自动处理 schannel 重试与 wincred 凭据回退）
python scripts/release.py sync-git
# 终态回查并生成 build_qa/release-X.Y.Z/summary.md（加 --write-worklog 可直接追加工作日志）
python scripts/release.py finalize --write-worklog
```

- 仅清理本次创建的临时工作区，不覆盖或清理其他会话的在途改动。
- IMA 写入「上课-共享」对应发布记录，进度留摘要；未完成步骤明确待办，不把同一全文复制到多个条目。
- 自动依赖提交等远端设置故障只在遇到时排查：`dynamic/dependency-graph/auto-submission` 与 `dependency-submission.yml` 是两条路径；不要为修前者删除后者，远端配置改动须有用户授权。
