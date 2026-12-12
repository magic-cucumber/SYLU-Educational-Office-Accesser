# Compose Multiplatform iOS 打包优化计划

> 目标项目：SYLU-EOA（Compose Multiplatform iOS target）\
> 目标工具链：Kotlin `2.5.0` / Compose Multiplatform `1.13.0` / AGP `9.5.3` / Xcode `27.2`（Swift `6.4.2`）\
> 计划范围：优化并量化对比 iOS Release 的**包体体积**（App Store / TestFlight 下载体积与安装体积、各 Target 二进制体积）与**首次全量构建耗时**。\
> 非目标：本计划**不包含运行性能对比**（不对比启动耗时、帧率、滚动、动画或运行时内存），也不把增量构建耗时、Debug 包体积或单独的 XCFramework 磁盘大小当作最终优化指标。

## 1. 目标与原则

### 1.1 优化目标

1. 建立可重复的 iOS Release **包体体积**与**首次全量构建耗时**基线。
2. 拆解 IPA 中各 Target 可执行文件、Framework 与资源的体积占比，定位核心膨胀源。
3. 验证 Kotlin `2.5.0` Native 编译配置、Framework 导出边界、多 Target / Extension 链接组织方式、依赖裁剪与 Xcode Release 配置对**构建体积**和**首次全量构建耗时**的影响。
4. 在保证 iOS 主 App 与两个 Extension 核心功能正常的前提下，降低最终下载体积与安装体积，并控制首次全量构建耗时。
5. 将有效配置固化到 Gradle / Xcode 构建流程，保留完整可复验的实测记录。

### 1.2 衡量原则与硬性构建约束

- **硬性约束一（单构建进程）**：实验期间同一时间**仅允许 1 个构建进程运行**，禁止并行启动多个构建实验或后台抢占 CPU/IO 的编译任务，以保证构建时间测量准确。
- **硬性约束二（复用系统 Gradle 缓存）**：必须直接使用系统默认 Gradle 缓存（`~/.gradle`）与系统 Kotlin/Native 工具链缓存（`~/.konan`），**严禁自行创建 `tmpdir` 或自定义 `GRADLE_USER_HOME` 隔离缓存**。
- **硬性约束三（仅测首次全量构建）**：每次实验测量的构建时间**必须是清理项目构建产物后的首次全量 Release 构建耗时**（清理 `build/` 与 Xcode DerivedData/Archive 输出目录，同时保留系统 `~/.gradle` 与 `~/.konan` 缓存），**增量构建耗时不在统计与对比范围内**。
- **仅对比构建体积与构建耗时**：每轮实验只记录并对比包体体积（Compressed / Uncompressed / 各 Target Mach-O 大小）与首次全量 Release 构建耗时，不做运行性能对比。
- **单变量对照**：以相同代码基线、依赖状态、Kotlin `2.5.0` / Compose `1.13.0` / Xcode `27.2` 版本与一致的导出配置进行对照，每轮仅变更一个主要变量。
- **以 Release 设备变体为准**：只比较 iOS Device Release 产物；优先以 Xcode 导出的 `App Thinning Size Report.txt` 中的 Compressed Size（下载体积）和 Uncompressed Size（安装体积）为主指标；`.xcarchive`、未裁剪 IPA 大小仅作辅助定位。
- **保留 dSYM**：不为追求体积而删除 dSYM 或禁用 `-Xadd-light-debug`；dSYM 用于崩溃符号化，不计入用户实际下载与安装体积。

## 2. 阶段一：建立基线（B0）

### 2.1 确认构建环境与约束前置

执行 `B0` 前确认并登记：

- 当前无其他 Gradle / `xcodebuild` / 后台编译进程运行（满足单构建进程约束）。
- 未设置自定义 `GRADLE_USER_HOME` 或临时 `tmpdir`，直接使用系统默认 `~/.gradle` 与 `~/.konan`。
- Git commit SHA 及工作区干净状态。
- 固定工具链版本：Kotlin `2.5.0`、Compose Multiplatform `1.13.0`、AGP `9.5.3`、Xcode `27.2`、Swift `6.4.2`、iOS Deployment Target `16.2`。

### 2.2 生成基线产物并计量首次全量构建耗时

1. 清理项目构建产物与 Xcode DerivedData（保留系统 `~/.gradle` 与 `~/.konan` 缓存），确保本次为首次全量构建。
2. 在单进程约束下，使用当前正式 Release 配置执行 iOS Device Archive，完整记录首次全量 Release 构建耗时（可细分 Gradle Native 链接阶段与 Xcode Archive 总耗时）。
3. 通过 Distribute App / `xcodebuild -exportArchive` 导出 Ad Hoc 或 Development 包，App Thinning 选择 `All compatible device variants`。
4. 保存导出目录中的 `App Thinning Size Report.txt`，记录同一代表设备变体的 Compressed Size 与 Uncompressed Size。
5. 归档 IPA、`.xcarchive`、构建日志与对应 dSYM，供后续复验。

### 2.3 分析 IPA 内容

解压 IPA，统计 `.app` 与 `PlugIns/` 内各可执行文件、Framework 与资源体积：

```bash
unzip -q SYLU-EOA.ipa -d /tmp/sylu_eoa_inspect
du -ah /tmp/sylu_eoa_inspect/Payload/SYLU-EOA.app | sort -h | tail -40
```

进一步对 3 个 Mach-O 二进制分别用 `size -m` / `otool -l` / `bloaty` 统计 `__TEXT`、`__DATA`、`__LINKEDIT` 分段与符号归属：

- `SYLU-EOA.app/SYLU-EOA`（主 App）
- `SYLU-EOA.app/PlugIns/ImageProcessing.appex/ImageProcessing`（Share Extension）
- `SYLU-EOA.app/PlugIns/TodayCourseWidgetExtension.appex/TodayCourseWidgetExtension`（Widget Extension）
- `SYLU-EOA.app/Frameworks/`（如切换为 Dynamic Framework）
- `compose-resources/` 与 `Assets.car`

## 3. 阶段二：Kotlin `2.5.0` Native 二进制与导出边界配置

### 3.1 启用 `smallBinary`

Kotlin `2.5.0` 原生支持 `smallBinary` 二进制选项（自 Kotlin `2.2.20` 引入，已在本地 `kotlin-native-compiler-embeddable-2.5.0.jar` 的 `BinaryOptions` 中确认存在）。启用后，Kotlin/Native 在 Release 编译阶段会将 LLVM 默认优化级别切换为 `-Oz`（体积优先）。

直接通过 `gradle.properties` 全局启用（或按需在对应 `binaries.framework` 中配置 `binaryOption("smallBinary", "true")`）：

```properties
kotlin.native.binary.smallBinary=true
```

实验要求：

1. 保持其他配置不变，仅启用 `smallBinary=true`。
2. 清理项目产物后，在单构建进程与系统默认 Gradle 缓存约束下执行首次全量 Release 构建并计时。
3. 使用相同导出流程生成 `App Thinning Size Report.txt`。
4. 对比下载体积、安装体积、3 个 Target 的二进制体积及首次全量构建耗时。

同时，Kotlin `2.5.0` 还提供 `stripDebugInfoFromNativeLibs` 二进制选项（`kotlin.native.binary.stripDebugInfoFromNativeLibs=true`），可作为独立单变量实验验证其对包体、首次构建耗时以及 dSYM 完整性的影响；`-Xadd-light-debug` 保持 Darwin Release 默认启用，不关闭。

### 3.2 收缩 Framework 导出边界

仓库静态核查已明确当前导出状态：

- 项目未开启 `transitiveExport = true`。
- `composeApp/build.gradle.kts` 显式配置了 `export(project(":composeApp-backend"))` 与 `export(project(":util"))`。
- `composeApp-backend/build.gradle.kts` 显式配置了 `export(project(":util"))`。

改造方式：

1. 在 `:composeApp`（以及 `:composeApp-backend`，若小组件仍链接 KMP）中提供极简 Swift 门面入口，仅暴露 Swift 侧真正调用的少量函数/类型。
2. 移除 `export(project(":composeApp-backend"))` 与 `export(project(":util"))`，将非对外暴露模块从 `api(...)` 收敛为 `implementation(...)`。
3. 同步删除 `composeApp/src/iosMain/kotlin/main.kt`（L140–L239）中未被 `iosApp` 调用的重复 `ImageProcessingViewController`。

## 4. 阶段三：治理多 Target / Extension 的 Framework 组织方式

仓库静态核查已明确当前 `SYLU-EOA.app` 内部同时存在 **3 个独立静态链接的 KMP Framework**（`isStatic = true`）：

- `iosApp` → 静态链接 `ComposeApp.framework`
- `ImageProcessing.appex` → 静态链接 `WidgetApp.framework`（携带第 2 份 Skiko + Compose + `material-icons-extended` + Kotlin/Native Runtime + Room + MMKV）
- `TodayCourseWidgetExtension.appex` → 静态链接 `ComposeAppBackend.framework`（携带第 3 份 Kotlin/Native Runtime + Room + MMKV + 业务模块，且因 `api(libs.compose.foundation)` 泄漏引入 Compose UI / Skiko 依赖树）

针对此结构，制定三套互斥/可对比的治理路径（详见第 8 节 `O-07A` / `O-07B` / `O-07C`）：

1. **方案 A（推荐优先）**：Extension 原生化 / 去 Compose 化，消除重复的 Skiko 与 Kotlin/Native Runtime，同时减少 Gradle 侧需链接的 iOS Framework 数量以缩短首次全量构建耗时。
2. **方案 B（备选）**：合并为单份 Dynamic Umbrella Framework（`isStatic = false`）嵌入 `SYLU-EOA.app/Frameworks/`，由主 App 与两个 Extension 复用已有 `@executable_path/../../Frameworks` 共享动态链接。
3. **方案 C（折中保底）**：维持 `isStatic = true`，但彻底移除 `util`/`composeApp-backend` 对 `compose.foundation` 的依赖，并为 Widget 拆分极简无 UI 数据模块。

## 5. 阶段四：依赖与资源体积治理

### 5.1 重型依赖裁剪

- **`material-icons-extended`**：`widgetApp` 仅用 2 个图标（`Save`、`Share`），`composeApp` 使用约 124 个不同图标。将实际用到的图标抽离为按需矢量资源或精简 `ImageVector` 集合，移除 `org.jetbrains.compose.material:material-icons-extended:1.7.3`。
- **`ai.koog:koog-agents:1.4.0`**：当前聚合包引入了 34 个子模块（含 Anthropic / Bedrock / Ollama Client、OpenTelemetry / Memory / Trace / Snapshot、RAG / Embeddings / MCP 等），而业务代码仅使用 OpenAI Client、Prompt DSL、Structured Output、Ktor HTTP Client 与 `@LLMDescription`。改为仅引入所需细粒度子模块（`prompt-executor-openai-client`、`prompt-executor-clients`/`prompt-executor-model`、`prompt-structure`、`http-client-ktor`、`agents-tools`），或改用项目已有 `ktor-client` + `kotlinx.serialization` 直接封装 OpenAI 兼容接口。
- **其他依赖审计**：结合 `bloaty`/`nm` 结果评估 `util` 中 `api(libs.ktor.client.logging)`、`commonMain` 中 `compose-ui-tooling-preview`、`richeditor` 等的实际体积占比。

### 5.2 Compose Resources 与 Xcode 资产确定性结论

- **技术事实**：Compose Multiplatform 的 `composeResources` 在 iOS 上直接以普通文件打包到 App Bundle（`compose-resources/` 目录），**不经过 `actool` 编译进 `Assets.car`**，因此**不享有** Apple Asset Catalog 的按屏幕倍率（`@2x`/`@3x`）App Thinning 裁剪能力。
- **本项目现状**：`composeApp/src/commonMain/composeResources` 总体积仅约 **192 KB**（`good.jpg` 84 KB、`icon.png` 65 KB、`privacy.md` 13 KB、`user.md` 7.5 KB、`.DS_Store` 8 KB）；`iosApp/App.icon` 约 60 KB，`Assets.xcassets` 约 16 KB。因此资源不是当前主要瓶颈，仅作托底清理（删除 `.DS_Store`，按需检查图片压缩）。
- **`Preview Assets.xcassets` 确认结果**：`iosApp` 已将 `iosApp/Preview Content` 配置在 `DEVELOPMENT_ASSET_PATHS` 中，且 Xcode `27.2` Release 配置解析后 `ENABLE_PREVIEWS = NO`，Xcode 在 Archive 时会自动排除 `DEVELOPMENT_ASSET_PATHS` 下的预览资产，无需额外担心其污染正式包。

## 6. 阶段五：Xcode `27.2` Release 配置调优

已通过 `xcodebuild -project iosApp/iosApp.xcodeproj -target <target> -configuration Release -sdk iphoneos -showBuildSettings` 实测确认 3 个 Target 当前的精确 Release 解析值：

| Build Setting | `iosApp`（当前） | `ImageProcessing`（当前） | `TodayCourseWidgetExtension`（当前） | 结论与调优项 |
| :--- | :--- | :--- | :--- | :--- |
| `DEAD_CODE_STRIPPING` | `YES` | `YES` | `YES` | 已开启，无需修改 |
| `STRIP_INSTALLED_PRODUCT` | `YES` | `YES` | `YES` | 已开启，Archive 阶段生效 |
| `STRIP_STYLE` | `all` | `non-global` | `non-global` | 主 App 已最激进；Extension 按 Apple 规范保持 `non-global`（避免剥离 Extension 入口符号） |
| `DEBUG_INFORMATION_FORMAT` | `dwarf-with-dsym` | `dwarf-with-dsym` | `dwarf-with-dsym` | 保留 dSYM，不修改 |
| `SWIFT_COMPILATION_MODE` | `wholemodule` | `wholemodule` | `wholemodule` | 已最优 |
| `SWIFT_OPTIMIZATION_LEVEL` | `-O` | `-O` | `-O` | 对比实验：改为 `-Osize` |
| `LLVM_LTO` | 未设置（默认 `NO`） | 未设置（默认 `NO`） | 未设置（默认 `NO`） | 对比实验：改为 `YES_THIN`（同时重点观察首次构建耗时变化） |
| `ENABLE_PREVIEWS` | `NO` | — | — | Release 已自动关闭 |
| `DEPLOYMENT_POSTPROCESSING` | `NO` | `NO` | `NO` | Archive 流程自动执行部署后处理，常规构建无需强改 |

## 7. 专项调研结果（Compose Multiplatform iOS 与 SYLU-EOA 现状）

### 7.1 Compose Multiplatform iOS 包体与构建耗时构成规律

1. **Skiko / Skia 渲染引擎**：C++ 静态编译产物，构成 CMP iOS 最大的固定体积基线（未压缩通常 10–25 MB），也是静态链接阶段的主要耗时来源之一。
2. **Kotlin/Native Runtime 与元数据**：随每个独立生成的 Native Framework 完整打包。
3. **多 Target 静态链接放大效应**：主 App 与每个 App Extension 若各自静态链接独立的 KMP Framework，不仅导致二进制体积成倍叠加，还会触发多次完整的 Kotlin/Native Release 链接，直接拉长首次全量构建耗时。
4. **导出边界与重型依赖**：宽 `export(...)`、UI 依赖向非 UI 模块泄漏、`material-icons-extended` 与聚合型 SDK 会同时拖累 LLVM 编译/链接时间与最终 Mach-O 体积。

### 7.2 SYLU-EOA 仓库现状汇总（基准提交 `0c0471da`）

1. **三份独立静态 KMP Framework 并存**：

| iOS Target | 产物路径 | 触发的 Gradle 任务 | 链接的 KMP Framework | 主要携带内容 |
| :--- | :--- | :--- | :--- | :--- |
| `iosApp`（主 App） | `SYLU-EOA.app/SYLU-EOA` | `:composeApp:embedAndSignAppleFrameworkForXcode` | `ComposeApp`（static） | 完整 Skiko + Compose + `material-icons-extended` + K/N Runtime + Room3 + MMKV + Ktor + Koog + RichEditor + Markdown + Backend + Util + WidgetApp + CrashApp |
| `ImageProcessing`（Share Extension） | `PlugIns/ImageProcessing.appex` | `:widgetApp:embedAndSignAppleFrameworkForXcode` | `WidgetApp`（static） | 第 2 份完整 Skiko + Compose + Material3 + `material-icons-extended` + K/N Runtime + Room3 + MMKV（实际 `ImageProcessingApp.kt` 约 220 行，仅用 2 个图标） |
| `TodayCourseWidgetExtension`（WidgetKit） | `PlugIns/TodayCourseWidgetExtension.appex` | `:composeApp-backend:embedAndSignAppleFrameworkForXcode` | `ComposeAppBackend`（static） | 第 3 份 K/N Runtime + Room3 + MMKV + 网络/业务模块 + `compose.foundation` 传递依赖（实际 `TodayCourseWidget.swift` 为纯 SwiftUI） |

2. **`compose.foundation` 向后端与小组件泄漏**：`util/build.gradle.kts`（L32）与 `composeApp-backend/build.gradle.kts`（L50）声明了 `api(libs.compose.foundation)`，仅为了 `ColorAsArgbSerializer` 和 `AppSettingsMMKV` 中使用 `androidx.compose.ui.graphics.Color`。
3. **重型依赖**：`material-icons-extended:1.7.3` 被 `composeApp` 与 `widgetApp` 同时引入；`ai.koog:koog-agents:1.4.0` 引入 34 个子模块，实际只用 OpenAI Client 与结构化输出相关 5 个子模块；`util` 以 `api` 暴露 `ktor-client-logging`。
4. **重复无用入口**：`composeApp/src/iosMain/kotlin/main.kt`（L140–L239）包含主 App 从未调用的 `ImageProcessingViewController`。
5. **打包脚本说明**：`composeApp/build.gradle.kts` 中的 `buildReleaseIpa` 为手动 Zip `.app`（未走 App Thinning），仅作辅助参考，最终体积以 `App Thinning Size Report.txt` 为准。

### 7.3 预期收益优先级排序

1. **极高收益（体积 + 首次构建耗时双降）**：消除 `ImageProcessing.appex` 与 `TodayCourseWidgetExtension.appex` 的重复静态 KMP Framework（省去 1–2 次完整 Kotlin/Native 链接与对应 Skiko/Runtime 副本）。
2. **中高收益**：启用 Kotlin `2.5.0` `smallBinary=true`、解除 `util`/`composeApp-backend` 对 `compose.foundation` 的错误依赖、收缩 `export(...)` 导出边界。
3. **中等收益**：移除 `material-icons-extended`、将 `ai.koog:koog-agents` 替换为细粒度子模块、测试 Xcode `-Osize` / `LLVM_LTO=YES_THIN`（权衡 LTO 的体积收益与首次构建耗时代价）。
4. **低收益（托底清理）**：清理 `composeResources/.DS_Store` 及基础图片检查。

## 8. 优化方案清单

> 编号与第 10 节实验对比表一一对应；所有实验严格遵守单构建进程、系统默认 Gradle 缓存、首次全量 Release 构建三项硬性约束。

勾选表示实验与归因完成，是否合入见第 10 节。

### P0：低风险配置与边界清理

- [x] **O-01 启用 Kotlin `2.5.0` `smallBinary=true`（LLVM `-Oz`）**
  - 做法：在 `gradle.properties` 中设置 `kotlin.native.binary.smallBinary=true`（仅影响 Release 二进制），实测体积变化与首次全量构建耗时变化。
- [x] **O-02 解除 `util` 与 `composeApp-backend` 对 `compose.foundation` 的依赖**
  - 做法：将 `ColorAsArgbSerializer` 与 `AppSettingsMMKV` 的颜色存储改为纯 Kotlin ARGB `Int`（UI 层再转换为 `androidx.compose.ui.graphics.Color`），从 `util` 和 `composeApp-backend` 删除 `api(libs.compose.foundation)`。
- [x] **O-03 收缩 Framework `export(...)` 导出面**
  - 做法：提供极简 Swift 门面入口，移除 `:composeApp` 中的 `export(project(":composeApp-backend"))`、`export(project(":util"))` 以及 `:composeApp-backend` 中的 `export(project(":util"))`，并将非必要 `api` 改为 `implementation`。
- [x] **O-04 清理 `composeApp` 中未使用的重复入口**
  - 做法：删除 `composeApp/src/iosMain/kotlin/main.kt` 中主 App 未使用的 `ImageProcessingViewController`。
- [x] **O-05 Xcode `27.2` Release 编译与链接优化（`-Osize` / `LLVM_LTO`）**
  - 做法：拆分为两个独立子实验——`O-05a` 将 3 个 Target 的 `SWIFT_OPTIMIZATION_LEVEL` 从 `-O` 改为 `-Osize`；`O-05b` 将 `LLVM_LTO` 设为 `YES_THIN`（重点对比体积收益与首次全量构建耗时增幅）。
- [x] **O-06（可选）验证 Kotlin `2.5.0` `stripDebugInfoFromNativeLibs=true`**
  - 做法：单独开启 `kotlin.native.binary.stripDebugInfoFromNativeLibs=true`，验证对体积、首次全量构建耗时及 dSYM 产出的影响。

### P1：多 Target / Extension 重复打包治理（三选一或组合）

- [x] **O-07A（方案 A，推荐优先）Extension 原生化 / 去 Compose 化**
  - 做法：
    1. 将 `ImageProcessing` Share Extension（约 220 行预览与保存图片逻辑）改为原生 SwiftUI/UIKit + CoreGraphics，彻底移除 `WidgetApp.framework` 与对应 Gradle 链接步骤。
    2. 对 `TodayCourseWidgetExtension`：改为主 App 同步写入 App Group JSON/SQLite 快照、WidgetKit 纯 Swift 读取，彻底移除 `ComposeAppBackend.framework` 与对应 Gradle 链接步骤。
- [x] **O-07B（方案 B，备选）改为单份 Dynamic Umbrella Framework 共享**
  - 做法：合并为单一动态 Framework（`isStatic = false`），嵌入 `SYLU-EOA.app/Frameworks/`，由主 App 与两个 Extension 复用 `@executable_path/../../Frameworks` 共同动态链接。
- [x] **O-07C（方案 C，折中保底）保留静态链接但极致瘦身 Extension 依赖**
  - 做法：在完成 `O-02` 后，为 `TodayCourseWidgetExtension` 拆分极简无 UI `widget-data` 模块（仅含 Room/MMKV 查询，剔除 `second-class`/`gym`/`network-core`/`paging`/`ktor-client-logging`/`kmp-zip`），并从 `widgetApp` 移除 `material-icons-extended` 等冗余库。

### P2：重型第三方依赖裁剪

- [x] **O-08 移除 `material-icons-extended`**
  - 做法：`widgetApp`（若保留）仅替换 `Save`/`Share` 2 个图标；`composeApp` 将实际使用的约 124 个图标抽离为按需矢量资源或精简 `ImageVector`，彻底移除 `org.jetbrains.compose.material:material-icons-extended:1.7.3`。
- [x] **O-09 收敛 `ai.koog:koog-agents:1.4.0`**
  - 做法：将 `ai.koog:koog-agents` 替换为实际使用的细粒度子模块（`prompt-executor-openai-client`、`prompt-executor-clients`/`prompt-executor-model`、`prompt-structure`、`http-client-ktor`、`agents-tools`），或改用项目现有 `ktor-client` + `kotlinx.serialization` 直接实现 OpenAI 兼容请求。
- [x] **O-10 审计其余可选/调试依赖**
  - 做法：结合 B0 的 `bloaty`/`nm` 符号分析，评估 `ktor-client-logging`（位于 `util` 的 `api`）、`compose-ui-tooling-preview`、`richeditor` 的体积与构建耗时占比并决定是否剔除或隔离。

### P3：资源清理与二进制归因

- [x] **O-11 资源清理与 Mach-O 符号归因**
  - 做法：清理 `composeResources/.DS_Store`，核验 `good.jpg`/`icon.png` 压缩空间，并用 `size -m` / `otool -l` / `bloaty` 输出 B0 与 Final 的 Mach-O 分段及 Top 体积符号对比。

## 9. 基础功能可用性与验收标准

### 9.1 基础功能可用性检查（不做运行性能对比）

准备合入的最终方案仅需验证基础功能正常且产物完整：

- App 可正常安装、进入主界面及响应 DeepLink。
- Swift / Objective-C 与 Kotlin 互操作正常（`AppDelegate` 初始化、后台轻同步、长截图代理）。
- 网络请求、认证重定向、Room3 / SQLite 与 MMKV 读写正常。
- 课程表、图标、Markdown、AI 结构化解析与隐私协议资源加载正常。
- `ImageProcessing` Share Extension 与 `TodayCourseWidgetExtension` 可正常唤起、展示与完成操作。
- 对应 `.dSYM` 完整产出且可用于崩溃符号化。

### 9.2 验收标准

一项优化只有满足以下条件才合入：

1. 在单构建进程、系统默认 Gradle 缓存、首次全量构建约束下，测得最终下载体积（Compressed Size）或安装体积（Uncompressed Size）确实下降，且能从二进制/资源拆解中解释原因。
2. 首次全量 Release 构建耗时记录完整，且未出现不可接受的构建时间恶化（或收益显著大于增加的构建时间成本）。
3. 基础功能可用性检查通过，dSYM 完整可用。
4. Gradle / Xcode 配置可复现且可在 CI 中稳定执行。

## 10. 实测记录（2026-12-12）

### 10.1 构建环境、约束确认与基线元数据

| 项目 | 实测值 |
| :--- | :--- |
| 记录日期 | 2026-12-12（上海） |
| Git Commit SHA / 分支 | `0c0471da21592c51bb323d430e903b00291b5365` / master-4.0 |
| 工作区是否干净 | 否，计划文件 AM、skills/ 未跟踪，基线源码无改动 |
| 构建约束核验（单构建进程 / 系统默认 `~/.gradle` 与 `~/.konan` 无自定义 `tmpdir` / 首次全量构建） | 是。每轮 python3 runtime/build/ios-bench/run.py 实验编号（脚本按 settings.gradle.kts 清理模块 build、根 build、buildSrc/build、iosApp/build 和 iosApp/iosApp/build，使用全新专属 DerivedData 和 Archive 路径）。Xcode -jobs 1，Gradle --no-build-cache --no-parallel --max-workers=1 --profile，默认 ~/.gradle 和 ~/.konan，无自定义 tmpdir |
| macOS / 硬件规格（CPU / 内存） | 27.3 (26C60) / Apple M4 / 24 GiB |
| Xcode / Swift 版本 | `Xcode 27.2 / Swift 6.4.2`（已复核） |
| Kotlin / Compose Multiplatform / AGP 版本 | `2.5.0 / 1.13.0 / 9.5.3`（已复核） |
| iOS Deployment Target | `16.2` |
| App Thinning 导出方式与代表设备变体 | Development (debugging) / 全部变体，iPhone 17 (iPhone18,3)，iOS 27.0，已核实 |
| 基线 Framework 形态 | `ComposeApp / WidgetApp / ComposeAppBackend 三份均为 Static` |

### 10.2 B0 基线体积与首次全量构建耗时拆解表

| 拆解项 | 路径 / 阶段说明 | 实测值（MB 或 秒） | 占比（%） | 备注 / 关键发现 |
| :--- | :--- | :--- | :--- | :--- |
| App Thinning Compressed Size（主指标） | `App Thinning Size Report.txt` | 33.7 | — | iPhone18,3 / iOS 27.0 |
| App Thinning Uncompressed Size（主指标） | `App Thinning Size Report.txt` | 98.5 | — | iPhone18,3 / iOS 27.0 |
| 未裁剪 IPA 大小（辅助） | `*.ipa` | 36.204 | — | 通用 IPA |
| 主 App 可执行文件 | `SYLU-EOA.app/SYLU-EOA` | 61.048 | 62.00% | __TEXT 49.037 / __DATA 1.311 / __LINKEDIT 1.098 |
| 主 App 内嵌动态 Frameworks | `SYLU-EOA.app/Frameworks/` | 0.000 | 0.00% | 按 Frameworks 目录实际文件统计 |
| Share Extension 二进制 | `PlugIns/ImageProcessing.appex/ImageProcessing` | 25.272 | 25.67% | __TEXT 20.595 / __DATA 0.442 / __LINKEDIT 1.622 |
| Widget Extension 二进制 | `PlugIns/TodayCourseWidgetExtension.appex/TodayCourseWidgetExtension` | 9.287 | 9.43% | __TEXT 7.225 / __DATA 0.328 / __LINKEDIT 0.229 |
| Compose Resources | `compose-resources/` | 0.173 | 0.18% | 仅主包一份 |
| Xcode Assets / 图标 | `Assets.car` / `App.icon` | 2.614 | 2.65% | Assets.car 和独立图标 |
| 其他文件（Info.plist / PrivacyInfo 等） | 其余合计 | 0.064 | 0.07% | 按 Payload 文件字节差额 |
| **首次全量 Release 构建总耗时（主指标）** | 清理产物后完整 Archive 耗时 | 603.519 | 100.00% | 计时不含导出 |
| ↳ `:composeApp` Framework 构建耗时 | Gradle Release 链接阶段 | 311.870 | 51.68% | Gradle --profile |
| ↳ `:widgetApp` Framework 构建耗时 | Gradle Release 链接阶段 | 121.720 | 20.17% | Gradle --profile |
| ↳ `:composeApp-backend` Framework 构建耗时 | Gradle Release 链接阶段 | 92.220 | 15.28% | Gradle --profile |
| ↳ Xcode 编译 / 链接 / 打包阶段耗时 | 其余 Archive 阶段 | 77.709 | 12.88% | 总计减三次链接，含 Gradle 配置和其余编译 |

证据目录 `runtime/build/ios-bench/<实验编号>/`。按 1 MB = 10⁶ 字节，体积占比分母为代表变体 Payload 的 98458823 字节。分段为虚拟大小。

### 10.3 方案逐项实验对比表（单变量 + 最终组合）

> 说明：体积取同一代表设备变体的 `App Thinning Size Report.txt` 数值；构建耗时均为**单进程 + 系统默认 Gradle 缓存下的首次全量 Release 构建耗时**；差值均以 `B0` 为基准（负数表示减小/变快）。

| 实验编号 | 对应方案 ID | 变更内容摘要 | Git Commit | Compressed Size（MB） | 较 B0 差值 | Uncompressed Size（MB） | 较 B0 差值 | 主 App 二进制（MB） | ImageProcessing 二进制（MB） | TodayCourseWidget 二进制（MB） | 首次全量构建耗时（s） | 较 B0 耗时差值 | 是否采纳 | 备注 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| `B0` | 基线 | 当前正式 Release 配置 | `0c0471da2159` | 33.7 | +0.0 | 98.5 | +0.0 | 61.0477 | 25.2725 | 9.2871 | 603.52 | +0.00 | 基线 | [B0](runtime/build/ios-bench/B0/summary.json)，三份 UUID 一致 |
| `E1` | `O-01` | 仅启用 `smallBinary=true` | `1ee6d5a26e53` | 29.7 | -4.0 | 85.6 | -12.9 | 52.2972 | 22.4820 | 7.9246 | 513.66 | -89.86 | 候选，未合入 | [E1](runtime/build/ios-bench/E1/summary.json)，三份 UUID 一致 |
| `E2` | `O-02` | 仅移除 `util`/`backend` 的 `compose.foundation` | `1a353eccbe52` | 33.7 | +0.0 | 98.3 | -0.2 | 61.0312 | 25.2561 | 9.1709 | 573.36 | -30.16 | 候选，未合入 | [E2](runtime/build/ios-bench/E2/summary.json)，三份 UUID 一致 |
| `E3` | `O-03` + `O-04` | 仅收缩 `export(...)` 与清理未使用入口 | `7df4d9efaafe` | 33.5 | -0.2 | 97.4 | -1.1 | 60.4532 | 25.2725 | 8.8202 | 573.87 | -29.65 | 候选，未合入 | [E3](runtime/build/ios-bench/E3/summary.json)，三份 UUID 一致 |
| `E4a` | `O-05a` | 仅 Xcode `SWIFT_OPTIMIZATION_LEVEL=-Osize` | `2b2168fcfb9e` | 33.7 | +0.0 | 98.5 | +0.0 | 61.0478 | 25.2725 | 9.2870 | 587.22 | -16.30 | 否 | [E4a](runtime/build/ios-bench/E4a/summary.json)，三份 UUID 一致 |
| `E4b` | `O-05b` | 仅 Xcode `LLVM_LTO=YES_THIN` | `5d46e1de24cb` | 33.7 | +0.0 | 98.5 | +0.0 | 61.0477 | 25.2725 | 9.2871 | 593.14 | -10.38 | 否 | [E4b](runtime/build/ios-bench/E4b/summary.json)，三份 UUID 一致 |
| `E5` | `O-06` | 仅启用 `stripDebugInfoFromNativeLibs=true` | `bfb0ef4ecda4` | 33.7 | +0.0 | 98.5 | +0.0 | 61.0477 | 25.2725 | 9.2871 | 591.53 | -11.99 | 否 | [E5](runtime/build/ios-bench/E5/summary.json)，三份 UUID 一致 |
| `E6A` | `O-07A` | Extension 原生化 / 去 Compose 化 | `7e717247d41c` | 21.9 | -11.8 | 64.2 | -34.3 | 61.0691 | 0.1122 | 0.1604 | 362.91 | -240.60 | 候选，未合入 | [E6A](runtime/build/ios-bench/E6A/summary.json)，三份 UUID 一致 |
| `E6B` | `O-07B` | 单份 Dynamic Umbrella Framework 共享 | `4259657a97c0` | 26.7 | -7.0 | 94.5 | -4.0 | 0.1236 | 0.0903 | 0.1613 | 377.53 | -225.98 | 否 | [E6B](runtime/build/ios-bench/E6B/summary.json)，含框架共四份 UUID 匹配 |
| `E6C` | `O-07C` | E2 + 静态 widget-data + 分享图标精简 | `d5f8d975c1fc` | 33.1 | -0.6 | 94.5 | -4.0 | 61.0312 | 25.2900 | 5.3173 | 535.18 | -68.34 | 否 | [E6C](runtime/build/ios-bench/E6C/summary.json)，三份 UUID 一致 |
| `E7` | `O-08` | 仅移除 `material-icons-extended` | `6207484d7e9a` | 33.7 | +0.0 | 98.6 | +0.1 | 61.1303 | 25.2900 | 9.2871 | 591.30 | -12.22 | 否 | [E7](runtime/build/ios-bench/E7/summary.json)，三份 UUID 一致 |
| `E8` | `O-09` | 仅收敛 `ai.koog:koog-agents` | `567f6ef30202` | 33.7 | +0.0 | 98.4 | -0.1 | 61.0312 | 25.2725 | 9.2871 | 588.41 | -15.11 | 候选，未合入 | [E8](runtime/build/ios-bench/E8/summary.json)，三份 UUID 一致 |
| `E9` | `O-10` + `O-11` | 可选依赖与资源残留清理 | `a1197dce7aba` | 33.7 | +0.0 | 98.5 | +0.0 | 61.0477 | 25.2725 | 9.2871 | 607.01 | +3.49 | 否 | [E9](runtime/build/ios-bench/E9/summary.json)，三份 UUID 一致 |
| `Final` | 组合方案 | E1 + E2 + E3 + E6A + E8，七天快照 | `e43075838d3f` | 19.2 | -14.5 | 55.0 | -43.5 | 51.8722 | 0.1122 | 0.1604 | 349.98 | -253.54 | 候选，未合入 | [Final](runtime/build/ios-bench/Final/summary.json)，三份 UUID 一致 |

每轮一次全量测量，差值按未舍入耗时计算。系统 Gradle、Kotlin/Native 缓存及守护进程复用，未发现 FROM-CACHE 任务。时间差包含预热和系统负载波动。报告体积精度为 0.1 MB，属于 Development 导出的设备估值。Git 列对应实验源码树的独立提交，构建期间 HEAD 固定为 B0，统一计时参数由脚本临时注入 gradlew。失败尝试单列在 `E2-failed1`、`E6A-failed1`、`E6B-failed1`、`E9-failed1`，修复后重新清理并全量计时。

E2 同时显式声明 gym 所需的 androidx.annotation。E6C 通过 AndroidX SQLite 查询 Room 数据库并读取 MMKV。E7 还处理了 crashApp 的图标依赖。E9 将 util 日志依赖改为 implementation，crashApp 显式依赖，Preview 改为 compileOnly。B0 确有 Ktor Logging 与 RichEditor 相关符号，业务仍直接使用两者。good.jpg、icon.png 共 152,692 B，全删也仅约 0.15 MB，保留原图。清理的 .DS_Store 未进入 B0。

### 10.4 基础功能可用性与产物完整性核验表（Final）

| 核验维度 | 具体检查项 | 结果 | 备注 |
| :--- | :--- | :--- | :--- |
| 安装与入口 | Release IPA、首页、DeepLink | 通过 | iPhone 17 / iOS 27.3，安装代表变体。首次锁屏拒绝，解锁后 eoa://course/list、eoa://home/summary 均显示目标页面。见 Final/course.png、home.png |
| Swift/ObjC 互操作 | AppDelegate、轻同步、长截图 | 部分通过 | 初始化及 Swift 调用 Kotlin 成功。后台执行与长截图代理未实测 |
| 数据与网络 | 登录重定向、Room、MMKV | 部分通过 | 已有课程数据可见。未验证重新登录、网络重定向、写入与跨进程一致性 |
| 核心 UI 与资源 | 课程表、图标、Markdown、AI、隐私协议 | 部分通过 | 课表、首页图标可见，协议在包内。Markdown 渲染、AI 结构化解析与协议打开未验证 |
| Share Extension | 唤起、预览、保存 | 未验证 | 已签名打包，缺少可操作分享面板的真机 UI 代理，未执行相册写入 |
| Widget Extension | 添加、刷新、AppIntent、点击 | 未验证 | 观察到 Widget 进程，见 Final/processes.txt。未验证界面、刷新结果与点击 |
| 符号表完整性 | dSYM UUID 与符号化 | 通过 | 三份 UUID 匹配。atos 还原 iosApp.swift:10、ShareViewController.swift:8、TodayCourseWidget.swift:14、DefaultAddableCookiesStorage.kt:54。见 Final/*.verify 与 business-symbols.txt |

### 10.5 未采纳方案与否决依据表

| 方案 ID | 方案名称 | 下载 / 安装变化（MB） | 归档变化（s） | 否决或暂缓依据 | 证据 |
| :--- | :--- | :--- | :--- | :--- | :--- |
| O-05a | Swift -Osize | +0.0 / +0.0 | -16.30 | 三份二进制合计增加 32 B，报告体积无下降 | [E4a](runtime/build/ios-bench/E4a/summary.json) |
| O-05b | Thin LTO | +0.0 / +0.0 | -10.38 | 三个可执行文件大小均不变 | [E4b](runtime/build/ios-bench/E4b/summary.json) |
| O-06 | Native 调试信息裁剪 | +0.0 / +0.0 | -11.99 | 体积不变，UUID 与 atos 抽查通过 | [E5](runtime/build/ios-bench/E5/summary.json) |
| O-07B | 动态共享 | -7.0 / -4.0 | -225.98 | Framework 目录 91.274 MB，含 2.421 MB 头文件，安装比 A 大 30.3 MB | [E6B](runtime/build/ios-bench/E6B/summary.json) |
| O-07C | 静态精简 | -0.6 / -4.0 | -68.34 | 较 E2 下载 −0.6 MB、安装 −3.8 MB、归档 −38.18 s。仍有三次链接，保留为回退方案 | [E6C](runtime/build/ios-bench/E6C/summary.json) |
| O-08 | 图标按需抽取 | +0.0 / +0.1 | -12.22 | 三个模块替换 76 个源码文件后，安装体积反增 | [E7](runtime/build/ios-bench/E7/summary.json) |
| O-10 / O-11 | 日志、Preview 与资源 | +0.0 / +0.0 | +3.49 | 体积未降，归档变慢。保留 RichEditor 功能，清除未打包的 .DS_Store | [E9](runtime/build/ios-bench/E9/summary.json) |

## 11. 实测结论（功能验收未完成，暂不合入）

### 11.1 核心优化成果摘要

| 指标 | B0 | Final | 变化 | 降幅 |
| :--- | ---: | ---: | ---: | ---: |
| 下载 MB | 33.7 | 19.2 | −14.5 | 43.03% |
| 安装 MB | 98.5 | 55.0 | −43.5 | 44.16% |
| 首次全量 Archive 秒 | 603.52 | 349.98 | −253.54 | 42.01% |

按单项安装收益，前三为 E6A（−34.3 MB）、E1（−12.9 MB）、E3（−1.1 MB，限入选组合）。E6B、E6C 各减少 4.0 MB，与 E6A 互斥。各项收益有重叠，不能相加。Final 唯一 Native 链接用时 285.39 s，较 B0 三次合计 525.81 s 少 240.42 s。

| 二进制 | B0 → Final（MB） | __TEXT | __DATA | __LINKEDIT |
| :--- | :--- | :--- | :--- | :--- |
| 主程序 | 61.048 → 51.872 | 49.037 → 39.944 | 1.311 → 1.294 | 1.098 → 1.081 |
| 分享 | 25.272 → 0.112 | 20.595 → 0.049 | 0.442 → 0.016 | 1.622 → 0.033 |
| 课表小组件 | 9.287 → 0.160 | 7.225 → 0.082 | 0.328 → 0.016 | 0.229 → 0.049 |

本机无 bloaty，使用 size -m、otool -l 与 dSYM 的 nm -n。按相邻文本符号地址差排序，排除 Mach-O 头，属于归因近似值。主程序 Ksoup EntityMaps 初始化从 244,216 B 降到 173,880 B。B0 分享扩展的 Compose 符号约 5.81 MB，Widget 约 0.058 MB，后者主要含 Kotlin 与数据库代码。Final 两个扩展均未检出 Kotlin 业务符号。完整排名见各目标 .symbols。

### 11.2 候选配置与提交

候选分支 `codex/ios-bench-Final`，提交 `e43075838d3f`。启用 smallBinary，改为 ARGB Int，缩减 export、清理重复入口，主 App 负责写入七天 App Group 快照，两个扩展使用 Swift，Koog 仅保留所需模块。E2、E3 对原有 Widget 的收益与 E6A 重叠，E8 主程序仅减少 16,432 B。组合尚未通过全部功能检查，主分支保留 B0 源码。

### 11.3 未采纳方案

见 10.5。两种 Xcode 设置和 E5 无体积收益。资源与可选依赖治理未改善报告值，动态与静态拆分均不及原生扩展。

### 11.4 基础功能与产物验收结论

**暂不通过合入验收**。见 10.4。真机未安装 Mobile MCP UI 代理，本地只有业务 App 与扩展描述文件。Xcode 可验证路由和截图。原生分享使用新水印布局并限制长边至 2048，快照依赖主 App 生命周期或轻同步更新，存在过期和退出登录后残留风险。B0 与 Final 均有扩展 CFBundleVersion 1 与主程序 65 不一致警告。CI 尚未复验。

### 11.5 后续防劣化建议

若通过验收，以相同设备变体监测，下载超过 19.7 MB 或安装超过 56.0 MB 告警。相同硬件与缓存条件下首次归档超过 385 s 时复测。非 UI 模块新增 Compose、扩展新增独立 KMP 链接或聚合依赖时要求附体积与耗时对照。

## 12. 最终交付物清单

- [x] 14 轮成功归档与导出数据、失败重试记录、未采纳依据。功能缺口见 10.4。
- [x] [B0 裁剪报告](runtime/build/ios-bench/B0/export/App%20Thinning%20Size%20Report.txt) · [Final 裁剪报告](runtime/build/ios-bench/Final/export/App%20Thinning%20Size%20Report.txt)
- [x] 本地 `runtime/build/ios-bench/` 每组保留 args.json、archive.log、time.json、profile、app.xcarchive（含 dSYM）、Export.plist、export/Apps、files.txt、分段与 summary.json。此目录受 Git 忽略，含本机日志、签名产物和设备截图，请勿公开。
- [x] B0 使用原始提交，其他 13 组为本地分支 `codex/ios-bench-实验编号`。复验时使用对应提交和同目录 run.py、report.py 中的构建与计量逻辑。
- [ ] Final 功能与 CI 验收完成后再决定合入。

## 13. 参考资料

### Kotlin / Compose Multiplatform

- [Kotlin/Native binary options](https://kotlinlang.org/docs/native-binary-options.html)
- [Build final native binaries](https://kotlinlang.org/docs/multiplatform/multiplatform-build-native-binaries.html)
- [Kotlin Multiplatform module configurations](https://kotlinlang.org/docs/multiplatform/multiplatform-project-module-configurations.html)
- [Compose Multiplatform resources setup](https://kotlinlang.org/docs/multiplatform/compose-multiplatform-resources-setup.html)
- [Compose Multiplatform resources usage](https://kotlinlang.org/docs/multiplatform/compose-multiplatform-resources-usage.html)
- [Tips for improving Kotlin/Native compilation time](https://kotlinlang.org/docs/native-improving-compilation-time.html)
- [Compose Multiplatform 1.8.0: iOS stable and production-ready](https://blog.jetbrains.com/kotlin/2025/05/compose-multiplatform-1-8-0-released-compose-multiplatform-for-ios-is-stable-and-production-ready/)

### 工程实践与二进制分析

- [Touchlab: KMP For Native Mobile Teams --- Iterating](https://touchlab.co/kmp-teams-iterating)
- [Google Bloaty: A size profiler for binaries](https://github.com/google/bloaty)

### Apple / Xcode

- [Reducing your app's size](https://developer.apple.com/documentation/xcode/reducing-your-app-s-size)
- [Doing basic optimization to reduce your app's size](https://developer.apple.com/documentation/xcode/doing-basic-optimization-to-reduce-your-app-s-size)
- [Doing advanced optimization to further reduce your app's size](https://developer.apple.com/documentation/xcode/doing-advanced-optimization-to-further-reduce-your-app-s-size)
- [Xcode Build Settings Reference](https://developer.apple.com/documentation/Xcode/build-settings-reference)
