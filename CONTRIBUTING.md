# 参与贡献（Contributing）

感谢你关注「上课 · ShangKeSchedule」。本文档说明本地环境初始化、目录边界、验证命令与提交流程。完整协作细则与 AI 协同规范请参见 [AGENTS.md](AGENTS.md)。

## 1. 环境初始化

项目基于 **Kotlin Multiplatform / Compose Multiplatform**（JDK 21），支持 Android、Desktop (JVM) 与 iOS。

克隆仓库后，请先执行一次开发环境初始化（自动激活 `.githooks/pre-commit` 并体检 JDK / Python / Node / Android SDK）：

```powershell
python scripts/setup_dev.py
```

如需只读检查环境而不修改 Git 配置：

```powershell
python scripts/setup_dev.py --check
```

## 2. 模块与目录边界

详细结构见 [仓库结构与构建产物](docs/repository-layout.md)：

- `shared/`：跨平台核心业务与 Compose Multiplatform UI（`commonMain`、`jvmCommonMain`、`androidMain`、`jvmMain`、`iosMain`）
- `androidApp/`：Android 入口、小组件、闹钟/通知与平台服务
- `desktopApp/`：桌面端入口（`main`）与主题预览/诊断工具（`preview`）
- `iosApp/`：iOS 工程壳（需 macOS/Xcode 验证）
- `scripts/`：静态质量门禁、发布校验与维护脚本（对应测试在 `scripts/tests/`）
- `website/`：官网静态页与版本元数据

## 3. 本地验证矩阵

### 静态门禁（提交前自动触发）

```powershell
# 检查当前已跟踪改动
python scripts/project_checks.py --changed

# 运行全量静态门禁（安全红线、主题泄漏、无障碍、字号缩放、小组件对比度、适配、版本同步、Kotlin 卫生）
python scripts/project_checks.py --full

# 运行脚本单元测试
python -m unittest discover -s scripts/tests -v
node --test scripts/tests/*.test.cjs
```

### 编译、Detekt 静态分析与单元测试

```powershell
# Detekt 静态代码分析（基于各模块 detekt-baseline.xml，仅拦截新增问题）
.\gradlew.bat detektAll

# 首次接入或批量偿还历史技术债后刷新存量基线
.\gradlew.bat detektBaselineAll

# 三端编译验证
.\gradlew.bat :shared:compileKotlinJvm :desktopApp:compileKotlin :androidApp:assembleDebug

# 单元测试
.\gradlew.bat :shared:jvmTest :shared:testAndroidHostTest :androidApp:testDebugUnitTest :desktopApp:test
```

> Windows 下如默认 `java` 非 JDK 21，可临时指定 Android Studio 内置 JBR：
> `$env:JAVA_HOME='C:\Program Files\Android\Android Studio\jbr'`

## 4. 代码风格与提交规范

- **统一风格**：项目通过根目录 [.editorconfig](.editorconfig) 与 `kotlin.code.style=official` 约定格式；所有依赖统一收归 [gradle/libs.versions.toml](gradle/libs.versions.toml)，禁止在模块构建脚本中硬编码版本号。
- **分支策略**：`main` 为常驻主干，多步功能或重构请使用短生命周期分支（如 `feat/<topic>`、`fix/<topic>`）。
- **提交与 DCO**：推荐使用 `git commit -s` 追加 `Signed-off-by` 签名（见 [DCO.txt](DCO.txt)）；暂存文件请显式指定路径（`git add -- <files>`），禁止提交密钥、本地配置与 `build_qa/` 等临时产物。
- **CI 门禁**：推送至 `main` 或发起 PR 后，GitHub Actions（`CI Quality Gate` 与 `PR Guard`）会自动执行全量静态门禁、脚本单测及三端编译与单元测试。
