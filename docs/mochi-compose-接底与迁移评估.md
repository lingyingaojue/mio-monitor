# mochi-compose 接底与 Mio 迁移评估

> 评估对象：<https://github.com/feice11/mochi-compose>
> 代码基准：`main` @ `ab16d1a2b8e2c348c0196e7762ce9e39e2694ad3`（2026-12-09），发布版 tag `v0.3.0`（`3bd5fc27`），Maven Central 最新版 `0.3.0`（2026-11-18）
> 工作区：Mio 澪 `D:\Program Files\Mio`，HEAD `5ef95eb`（v3.15.0 / versionCode 450）
> 历史参考：`3624a19`（4.0.0）、`bfb2e9f`（4.1.0）、`91d6402`（4.1.1，界面回退）
> 证据口径：源码、官方文档、AAR 元数据、git 历史。**没有真机日志的部分一律标注“待验证”，不写成结论。**
> 写作日期：2026-12-11
>
> 引用约定：`文件:行` 中，`Components.kt` / `Theme.kt` / `MainActivity.kt` / `MioShell.kt` / `MioGlassHost.kt` / `MioGlassSurfaces.kt` / `CrashCatcher.kt` 为 Mio 源码简写（位于 `app/src/main/java/com/a41probe/monitor/` 下的 `ui/components`、`ui/theme`、根目录、`ui/components`、`ui/glass`、`ui/glass`、根目录）；`theme.md` / `compatibility.md` / `application-integration.md` 指 mochi 的 `docs/guide/`；`CHANGELOG.md` / `llms.txt` / `README.md` 指 mochi 仓库根；`Mochi*.kt` 指 mochi 的 `mochi-compose/src/main/java/ui/feice/mochi/`。

## 0. 一页结论

1. **mochi-compose 是一套“整包接管”的 Compose 界面体系**，不是可以零散拼进来的控件包：主题、材质、形状、字阶、导航、返回手势、状态栏、触感、音效都从根部一次接入，页面里不允许再写外观分支（`docs/guide/application-integration.md:27-34`、`:36-92`）。
2. **Mio 当前的 UI 是 BiliPai/Miuix 体系**：`design-system` + `design-tokens`（搬运自 BiliPai，GPL-3.0，208 个文件约 2.4 万行）+ Miuix 0.9.4 + Haze + PrismalAGSL，另有 26 个文件约 4700 行的 BiliPai 底栏闭包（`design-system/VENDORED.md:5-70`、`THIRD_PARTY_NOTICES.md:7-24`）。
3. **4.0 与 4.1.0 的迁移方向是对的，但只接了“外观层”，没有接“地基”**：根级导航宿主、滚动宿主、标签脚手架、控件配色、可动效令牌、图标体系、G2 形状全部缺位（逐项见 §5.3）。这会让 Mochi 组件运行在它不预期的宿主里，属于“看起来编译通过、上机就出事”的典型结构。
4. **4.1.0 的“启动后空白”目前没有日志证据**，只能给假设排序与验证步骤（§5.4、§5.5）。能在本机复现的只有编译与单测；**不得把“编译通过”写成“界面正常”**。
5. **建议的落地方式是“四阶段、每阶段可回退”**：先做与现有页面完全隔离的探针页（阶段 0），确认这台机器/这台手机能跑 Mochi；再换主题地基（阶段 1）、换壳层与导航（阶段 2）、逐页换组件（阶段 3）。不要再次“一次性全量替换再回退”。

---

## 1. mochi-compose 是什么

### 1.1 定位与许可

- Android 专用的 Jetpack Compose 界面库，**不依赖 `material3`**；把 Android 的 Monet 动态取色 / MD3 Expressive 形状，与 iOS 26 的列表度量、大标题折叠、弹簧动效、G2 连续曲率圆角、液态玻璃组合在一起（`README.md`、`llms.txt:1-5`）。
- 许可：**Apache-2.0**（仓库 `LICENSE`、AAR POM `licenses` 段）。第三方素材与移植来源记录在 `THIRD_PARTY_NOTICES.md`（含 Kyant0/Capsule、Kyant0/AndroidLiquidGlass、liquid.refract.im、miuix 等）。
- 当前处于 **1.0 之前**：官方明确“小版本可能引入源码不兼容改动”，液态玻璃标注为 Beta，外观/性能/API 都可能在小版本变化（`README.md` 稳定性段、`CHANGELOG.md:69-80`）。

### 1.2 模块与版本

| 模块 | 作用 | 备注 |
|---|---|---|
| `mochi-compose` | 主题、材质、形状、动效、导航、全部组件 | 主库；`io.github.feice11:mochi-compose` |
| `mochi-icons` | Lucide 图标集（`MochiLucideIcon`，Outline/Filled/Sharp） | `io.github.feice11:mochi-icons` |
| `mochi-ios` | iOS 外观与 `iosMaterials(glass, blur)` | 可选 |
| `mochi-nothing` | Nothing 外观 | 可选 |
| `example` | 演示 App + `MochiAppStarter.kt` 可复制骨架 | 接入时优先抄它 |
| `mochi-showcase` | 展示页 | 可选 |

版本线：`0.1.180`（初始）→ `0.2.0`（2026-10-27，上 Maven Central）→ `0.3.0`（2026-11-18，重写玻璃引擎，属 Breaking，`CHANGELOG.md:49-67`）。Maven Central 元数据当前只有 `0.2.0`、`0.3.0` 两个版本，`latest=0.3.0`。

### 1.3 依赖闭包（0.3.0）

来自本地缓存的 `mochi-compose-0.3.0.pom`：

| 依赖 | 版本 | 作用 |
|---|---|---|
| `io.github.kyant0:capsule` | 2.1.3 | G2 连续曲率形状 |
| `io.github.kyant0:backdrop` | 1.0.6 | 玻璃背板捕获（Kyant0/AndroidLiquidGlass） |
| `com.materialkolor:material-color-utilities` | 4.1.1 | 配色生成 |
| `org.jetbrains.kotlinx:kotlinx-collections-immutable` | 0.5.2 | API 里的 `ImmutableList` |
| `androidx.activity:activity-compose` | 1.10.1 | 宿主 Activity |
| `kotlin-stdlib` | 2.3.0 | Kotlin 运行时 |

> 没有 material3、没有 Haze、没有 Miuix。Mio 现有的 material3 1.5.0-alpha29 会与它并存（Mochi 不排斥，但两套字阶/色板不要混用，见 §5.3）。

### 1.4 工具链与兼容性

| 项 | mochi 0.3.0 | Mio v3.15.0 | 结论 |
|---|---|---|---|
| minSdk | 23 | 26 | ✅ 兼容 |
| compileSdk | 36 | 37 | ✅ 兼容（AAR `minCompileSdk=1`） |
| Kotlin | 2.3.0 | 2.4.0 | ✅ 向后兼容 |
| Compose BOM | 2025.04.01 | compose-bom-beta 2026.09.00 | ⚠️ 运行在新版 Compose 上，需实测 |
| AGP | 8.13.2 | 9.3.2 | ✅ 消费方版本更高 |
| JDK | 17 | 21 | ✅ |

平台能力（`docs/guide/compatibility.md:5-14`、`:18-22`）：

- **Android 13 / API 33+**：完整 AGSL 液态玻璃（三轮着色器）、真实空间变半径模糊、分析式阴影。
- **Android 12 / API 31–32**：系统 `RenderEffect` 模糊 + 面色矩阵，无折射/融球。
- **Android 11 及以下**：玻璃退化为纯色 `fallbackColor`，滚动边缘退化为 `SolidFade`。
- 低版本不会崩，但“玻璃感”会明显变弱；Mio 的 minSdk 26 意味着 26–30 的用户看到的是纯色。

### 1.5 稳定性与兼容策略

- 公开 API 有快照文件 `<module>/api/*.api`，CI 做二进制兼容校验（`CHANGELOG.md:129-130`）。
- 但“快照只保证不意外破坏”，官方仍允许在 minor 版本做 Breaking（`README.md` Stability 段）。**迁移必须锁版本**（建议 `0.3.0`），升级单独一轮并读 Breaking。
- 液态玻璃是 Beta：视觉与 API 都可能变；性能与耗电需要产品侧给开关（`docs/guide/application-integration.md:92`）。

---

## 2. 接入基线（官方要求 vs Mio 4.1 实际）

官方把接入要求写成了硬清单（`llms.txt` 的 *Core integration baseline*、`docs/guide/application-integration.md:23-34`、`:264-277`）。逐条对照 Mio 4.1.0 的代码：

| # | 官方要求 | 来源 | Mio 4.1.0 状态 | 证据 |
|---|---|---|---|---|
| 1 | `mochiEnableEdgeToEdge()` 在 `super.onCreate` **之前**调用 | `:209`；`MochiEdgeToEdge.kt:21-29` | ❌ 用的是 AndroidX `enableEdgeToEdge()`，且在 `super` 之后 | `git show bfb2e9f:app/src/main/java/com/a41probe/monitor/MainActivity.kt:161` |
| 2 | 根部挂**唯一** `MochiTheme`，集中配色、材质、控件配色、液态拇指、触感、音效 | `:27`、`:269` | ⚠️ 挂了 `MochiTheme`，但只传了 `colors` + `materials` | `git show bfb2e9f:app/src/main/java/com/a41probe/monitor/ui/theme/Theme.kt` 第 59-64 行 |
| 3 | `LocalMochiControlPalette` 在根部下发 | `:269` | ❌ 全仓库无引用 | `grep` 4.1.0 导出源码，0 命中 |
| 4 | `LocalMochiLiquidThumbs` 在根部下发 | `:269` | ❌ 无引用 | 同上 |
| 5 | `hapticSpec` / `soundSpec` 在根部配置，反馈走 `MochiTheme.feedback` | `:38`、`:269` | ❌ 未配置（吃默认值） | 4.1.0 `Theme.kt:59-64`（见第 2 行） |
| 6 | `ProvideMochiOverscroll` 包住长页面 | `:27`、`:274` | ❌ 无引用 | `grep` 0 命中 |
| 7 | `rememberMochiNavigator` + `MochiNavHost` 在根部挂一次 | `:27`、`:209` | ❌ 仍是 `when(screen)` + `AnimatedContent` | v3.15 `MainActivity.kt:287-322`（4.1.0 同结构） |
| 8 | 根多标签用 `MochiTabScaffold`（保存各 tab 状态/滚动、再点回顶、自动让位） | `:29` | ❌ 只用了 `MochiTabBar` 自绘壳 | `git show bfb2e9f:app/src/main/java/com/a41probe/monitor/ui/components/MioShell.kt` 第 253 行 |
| 9 | 标题脚手架（`MochiCompactTitleScaffold` / `MochiLargeTitleScaffold` / `MochiTitleBar`） | `:28` | ❌ 自绘 `MioTopBar` / `MioPageTopBar` | `MioShell.kt:86-132`、`Components.kt:779-857` |
| 10 | 形状只用 `MochiTheme.shapes` / `MochiRoundedRectangle` / `MochiCapsule`，**禁止 `RoundedCornerShape`** | `:96`、`:270` | ❌ 4.1.0 仍有 40 处 `RoundedCornerShape` | 计数（导出源码） |
| 11 | 图标统一 `mochi-icons` 的 `MochiLucideIcon` | `:109`、`:270` | ❌ 仍用 Material Icons | `grep MochiLucideIcon` 0 命中 |
| 12 | 玻璃要有背板来源：`rememberMochiBackdrop` + `Modifier.mochiBackdropSource` + `LocalMochiBackdrop` | `MochiBackdrop.kt:1063-1075` | ✅ 手动接上了 | 4.1.0：`MainActivity.kt:193`、`:270`；`MioGlassHost.kt:64` |
| 13 | 页面里不写外观/玻璃分支 | `:91`、`:269` | ⚠️ `MioTheme` 里按 `capability.enabled` 分支选材质（属根部，勉强合规） | 4.1.0 `Theme.kt:52-53` |
| 14 | `WebView` 不得放进玻璃录制树 | `:125` | ➖ 本项目无 WebView | — |
| 15 | 声明 `VIBRATE` 权限（触感后端前提） | `:38` | ✅ 已有 | `app/src/main/AndroidManifest.xml:32` |
| 16 | 触控热区 ≥44dp、图标有 `contentDescription`、真实 `enabled` | `:275` | ⚠️ 部分自绘小控件未逐项核 | 需逐页审 |

**结论：16 条里 10 条明确未做、3 条部分做、2 条合规、1 条不适用。** 这不是“迁移完成了差一点”，而是“地基没打，先刷了墙”。

---

## 3. 组件映射表（Mio 现状 → Mochi）

| Mio 现有组件/写法 | 位置 | 迁移目标 | 说明 |
|---|---|---|---|
| `ProbeCard` / `MioCard` / `SafeCard` | `Components.kt:116-190`、`:538-553` | **保留自绘** | Mochi 的材质只作用于栏、菜单、面板、弹窗与栏内控件；正文卡片保持实色（`theme.md:111`）。不要为了用组件把仪表盘塞进 `MochiListCard` |
| `CardTitle` / `MioSectionHeader` | `Components.kt:192-218`、`:514-535` | `MochiTheme.textStyles` 字阶 | 用 `.emphasized()/.prominent()`，不要手写 `fontSize` |
| `StatValue` / `StatRow` / `MioMetric` | `Components.kt:262-321`、`:556-598` | 保留；数字动画换 `MochiCounterText` | 大读数直接排背景上，不套卡 |
| `BarRow` / `MioBarRow` | `Components.kt:324-362`、`:662-701` | 保留 | 温度/占用条是业务可视化 |
| `ProbeButton` | `Components.kt:455-485` | `MochiButton`（文字）/ `MochiHeroIconButton`（主操作）/ `MochiIconButton`（通用图标） | 文字按钮默认不加前置图标、不强行通栏（`:19-20`） |
| `SettingRow` / `MioSettingRow` / `MioSwitchRow` | `Components.kt:436-452`、`:745-776`、`:704-722` | `MochiListRow` + `MochiSwitch` + `mochiListSection` | 单行标题、状态放 `value`；不要再套一层自绘分组卡 |
| `MioChoiceRow` | `Components.kt:725-743` | `MochiListPickerRow` / `MochiSegmentedControl` | 2–5 个短选项用分段控件 |
| `MioChip` / `MioChipGroup` | `Components.kt:601-624` | `MochiChip` / `MochiChipGroup` | 多选/筛选 |
| `MioTopBar` / `MioPageTopBar` | `MioShell.kt:81-218`、`Components.kt:779-857` | `MochiTitleBar` / `MochiCompactTitleScaffold` | 顶栏按钮配 `navId` 才能共享变形（`:139-152`） |
| `MioBottomDock`（BiliPai `FloatingBottomBar`，1846 行） | `MioBiliPaiBottomBar.kt`、`purebilibili/...` | `MochiTabBar` / `MochiTabScaffold` | 一并移除 GPL 搬运闭包（26 个文件） |
| `ModalBottomSheet` | `MainActivity.kt:358-386` | `MochiSheet` / `MochiBlurSheet` | 多页面板用独立 `MochiNavigator` |
| `AlertDialog` 类 | `SettingsScreen.kt` 等 | `MochiDialog` / `MochiConfirmationDialog` | 破坏性操作必须二次确认（`:113`） |
| `OutlinedTextField` | `SettingsScreen.kt` | `MochiTextField`（`secure=true` 自带显隐） | — |
| `AnimatedNum` | `Components.kt:925-977` | `MochiCounterText` | 保留一个高度动画所有者（`:33`） |
| `AreaLine` / `Sparkline` / `MultiLine` / `GaugeRing` | `Charts.kt` | **保留自绘**（可选：`MochiLineChart` / `MochiGauge`） | Mochi 图表能力有限，Mio 曲线是核心资产 |
| `MioGlassSurface` / `MioGlassCircle` | `MioGlassSurfaces.kt:77-185` | `MochiGlassSurface` + `MochiGlassCapsule` | 不要给 `MochiGlassSurface` 加 `Modifier.clip`（`llms.txt` 明令） |
| `MioGlassHost`（Haze + Miuix Backdrop + Prismal） | `MioGlassHost.kt:76-144` | `rememberMochiBackdrop` + `mochiBackdropSource` + `LocalMochiBackdrop` | 双引擎可以整体退役 |
| `OnboardingOverlay` | `ui/components/Onboarding.kt` | 保留页面，按钮换 `MochiButton` | 引导页不是 Mochi 组件范畴 |
| `MioBanner` | `ui/components/MioBanner.kt` | `MochiNotificationHost` / `MochiToastHost` | 视使用场景 |
| Material Icons | 多处 | `MochiLucideIcon("name")` | 图标名需逐个映射（Lucide 2170 个） |

**迁移的真正大头不是“换按钮”，而是三件事**：① 壳层与导航（`MainActivity` 的 554 行）；② 设置页（1176 行，控件密度最高）；③ 图表与仪表读数的视觉重排（Mochi 要求“一屏一个焦点、少卡片”，与 Mio 现在“满屏卡片”的仪表盘风格冲突，需要产品决策）。

---

## 4. Mio 现状（迁移面盘点）

### 4.1 分层与数据流（与 UI 无关，迁移不影响）

```
Readers.kt（sysfs / Shizuku / Root 三级回退）
   ↓ 1s 采集
MonitorViewModel（StateFlow<Snapshot> + 60 点历史）
   ↓ collectAsStateWithLifecycle
UI（MainActivity + 11 个页面）
```

Root 授权、Monster+ 写入、局域网双模式、CSV 三区导出、传感器注册都在数据层/服务层，**不依赖任何 UI 库**（`docs/开发文档.md:93-121`、`:124-300`）。这意味着 UI 迁移不改业务逻辑，风险集中在“看得见的东西”。

### 4.2 UI 规模

| 区域 | 文件 | 行数 | 说明 |
|---|---|---|---|
| Mio 自写 UI（`com/a41probe/monitor/ui`） | 32 | 10,050 | 主题、玻璃、组件、10 个页面 |
| 搬运的 BiliPai 组件（`com/android/purebilibili`） | 26 | 4,685 | 底栏闭包 + 模糊/触感工具 |
| `design-system` + `design-tokens` | 208 | 24,272 | BiliPai 整套设计系统（GPL-3.0） |
| 合计 | 266 | 39,007 | 迁移后前两项的绝大部分可删 |

第三方使用面（当前 v3.15.0）：

- 引用 Miuix 的文件 8 个、引用 Material3 的 19 个、引用搬运 BiliPai 的 22 个、引用 Haze 的 5 个、引用 Prismal 的 2 个。
- `RoundedCornerShape` 55 处、`material3` import 34 处、Miuix import 29 处。
- 纯 JVM 单测 78 个（`app/src/test`），覆盖玻璃策略、主题解析、温度分组、Origin 设置、Root 桥等纯函数——**这些测试与 UI 库无关，迁移后应全部保留并通过**。

### 4.3 玻璃双引擎（要退役的部分）

Mio 现行玻璃有两条渲染路径（`docs/开发文档.md:397-453`）：

1. **Miuix Backdrop 液态玻璃**（API 33+，FULL 档）：内容层录制背板 → 增艳 → 模糊 → 透镜折射（可带色散）→ BloomStroke 高光 → 投影/内阴影。
2. **Haze 降级**（API 31/32、LITE 档、卡片）：单 tint + 低透明度 + 1dp rim + 折射环 + sheen。
3. 另有 **PrismalAGSL** 给卡片做背景层采样 + 折射 + 色散（v3.8 起）。

Mochi 的 `MochiGlass` 把 1）与 3）合进一套 AGSL 管线（`theme.md:115-147`），并自带 Android 12/11 及以下的降级。**迁移的收益是删掉两套自研玻璃与 24k 行设计系统；代价是把玻璃效果的控制权交给一个 Beta 库。**

### 4.4 页面清单

5 个主 tab：仪表盘 / CPU / GPU / 电池 / 温度；5 个整页：设置 / 传感器 / 被监控 / 监控端 / 设备详情；另有实验功能页（`MainActivity.kt:122-126`、`docs/开发文档.md:693-765`）。

页面复杂度排序（决定迁移顺序）：

1. **设置页**（1176 行，控件最多，弹层/开关/选择器密集）——最适合验证 Mochi 的列表/开关/分段/弹窗。
2. **监控端 / 设备详情 / 被监控**（列表 + 状态 + 网络）——列表行与空状态。
3. **仪表盘 / CPU / GPU / 电池 / 温度**（图表 + 大读数）——Mochi 没有现成的“仪表盘卡片”，需要保留自绘 + 重排。
4. **传感器 / 工具页**——边缘功能，最后做。

### 4.5 与 mochi 的结构性差异

| 维度 | Mio 现在 | Mochi 要求 | 影响 |
|---|---|---|---|
| 导航 | 单 Activity + `when(screen)` + `AnimatedContent` 淡入淡出 | `MochiNavHost` + `MochiNavigator`，转场是共享元素/来源卡片变形 | 换导航会改返回键、转场、顶栏共享逻辑 |
| Tab | 自绘 `MioBottomDock`（BiliPai 原版 1846 行） | `MochiTabScaffold` + `MochiTabBar` | 换掉后 tab 状态/滚动位置由 Mochi 管 |
| 顶栏 | 自绘滚动感知玻璃条（Haze/Backdrop 双引擎） | `MochiTitleBar` / 标题脚手架 + `MochiScrollEdge` | 玻璃顶栏的滚动边缘由 Mochi 接管 |
| 形状 | `RoundedCornerShape` 55 处 | G2 连续曲率（`MochiRoundedRectangle` / `MochiCapsule`） | 视觉会整体变“苹果”，需要产品确认 |
| 字阶 | 自定义 `Ink` + Material3 `Typography` | `MochiTextStyles`（MD3 + iOS 26 位置字阶） | 字号/行高会变，需逐页对 |
| 配色 | 自有 `Palette` + Miuix `Colors` + Material3 `ColorScheme` 三套 | `MochiColorScheme` 一套 | 迁移时做映射（4.1 已做过一版） |
| 图标 | Material Icons Extended | Lucide（`MochiLucideIcon`） | 需图标名映射表 |

### 4.6 基线验证（本机实测，2026-12-11）

| 项 | 结果 |
|---|---|
| 环境 | JDK Temurin 21.0.13+9-LTS、Gradle 9.5.0（本地缓存，无联网下载）、AGP 9.3.2、Kotlin 2.4.0、SDK 37 |
| 首次命令 | `gradlew --no-daemon assembleDebug testDebugUnitTest`：35.5s，退出码 0；但 `testDebugUnitTest` 与 `packageDebug` 均为 `UP-TO-DATE`，复用 14:57 的历史产物 |
| 强制单测 | `:app:testDebugUnitTest --rerun`：33.5s，退出码 0，测试真实执行 |
| 强制全量打包 | `:app:assembleDebug --rerun-tasks`：210.7s，退出码 0，74/74 任务执行 |
| 单元测试 | 16 个结果 XML：**78 tests / 78 passed / 0 failed / 0 error / 0 skipped** |
| APK | 39,409,247 B；SHA-256 `66B4B9E8E2A46A4B206698F8C0950B8D49AAE5207CA4CC6B1203A5771024A888`；versionName 3.15.0 / code 450；min 26 / target 37 / compile 37 |
| 可复现性 | 全量重编后的 APK 与历史产物大小、SHA-256 完全一致 |
| 源码改动 | 无：`git diff --stat` 为空，HEAD 仍为 `5ef95eb` |
| 非致命告警 | SDK 包路径不一致（`android-37.0` 在 `android-37.0-2` 目录）、`libandroidx.graphics.path.so` 无法 strip、约 30 条 Kotlin deprecated 警告；均不影响构建 |

> **教训**：直接跑 `assembleDebug testDebugUnitTest` 时，Gradle 可能全部 `UP-TO-DATE`，看到的“通过”是历史结果。验收必须在 `--rerun` / `--rerun-tasks` 下取当场证据。本次完整证据见 `.dsh-dev/reports/build-1.md`。

---

## 5. 4.0–4.1.1 复盘

### 5.1 时间线

| 提交 | 版本 | 做了什么 | 结果 |
|---|---|---|---|
| `3624a19` | 4.0.0（460） | UI 迁到 mochi-compose：删 `design-system`/`design-tokens`、删 Miuix/Prismal/JitPack；换 `MochiTabBar`/`MochiListRow`/`MochiSwitch`/`MochiButton`；玻璃暂缺 | 编译通过；APK 37,289,888 字节 |
| `44a7ff7` | — | 删迁移期探针 `MochiCompatProbe.kt` 与 `PrismalCardPolicyTest` | — |
| `bfb2e9f` | 4.1.0（470） | 恢复玻璃：`MioGlassSurface` 接 `MochiGlassSurface` + `rememberMochiBackdrop`；按钮/弹层/分段/芯片统一；删剩余 Material3 弹层 | **上机后“启动空白/不可用”** |
| `91d6402` | 4.1.1（471） | 界面整体回退到 v3.15（BiliPai/Miuix），保留业务 | 恢复可用 |
| `5ef95eb` | 3.15.0（450） | 工作树精确回到 v3.15.0，保留 4.x 提交作为记录 | 当前 HEAD |

4.0 的发布说明自己写了“未在真机上完成全部页面回归（当前测试环境没有连接设备）”；4.1.1 的说明写了“4.1.0 的 Mochi 界面在部分设备上启动后空白”（`git show 91d6402:docs/releases/v4.1.1.md`）。**两次都是“编译/单测/lint 通过 → 真机失败”**，这正是本轮要吸取的教训。

### 5.2 4.1.0 到底改了什么

> 本节行号均指 4.1.0 提交 `bfb2e9f` 的文件，可用 `git show bfb2e9f:<完整路径>` 复核。

- 主题：`MioTheme` 内部从四层环境（MiuixTheme + MaterialTheme + BiliPai 配置 + Ink）改成 `MochiTheme(colors, materials)` + `MaterialTheme`（`Theme.kt:40-67`）。
- 玻璃：`MioGlassHost` 不再创建 Haze/Miuix/Prismal 源，只保留 `LocalMochiBackdrop` 的 `mochiBackdropSource`；`MainScreen` 里 `rememberMochiBackdrop()` 并下发（`MainActivity.kt:193`、`:270`；`MioGlassHost.kt:17`、`:64`）。
- 组件：`MioGlassSurface` 内部改调 `MochiGlassSurface`（`MioGlassSurfaces.kt:51-83`），底栏换 `MochiTabBar`（`MioShell.kt:253`），弹层换 `MochiDialog`，选择器换 `MochiSegmentedControl`/`MochiChipGroup`。
- 依赖：`app/build.gradle.kts` 去掉 design-system/design-tokens/Miuix/Prismal，加 `mochi-compose` + `mochi-icons`（`3624a19` 的 diff）；`settings.gradle.kts` 去掉两个 include 与 JitPack。

### 5.3 与官方基线的逐项偏差（证据）

§2 的表格已经把 16 条列全。这里只强调**最可能导致“上机空白”的四类结构问题**：

1. **没有导航宿主**：Mochi 的页面转场、共享顶栏、返回手势、玻璃的“窗口级背景来源”都挂在 `MochiNavHost` 上（`MochiNavHost.kt:155-161`、`:403-404`）。Mio 用 `AnimatedContent` 自己切页，等于把 Mochi 组件放在一个“没有导航上下文”的环境里。
2. **没有标签脚手架**：`MochiTabScaffold` 负责 tab 状态保存、滚动位置、底栏让位、被推入页覆盖时隐藏（`MochiTabScaffold.kt:131-144`）。Mio 只拿了 `MochiTabBar`，等于只拿了“壳”，没拿“状态机”。
3. **没有滚动宿主**：`ProvideMochiOverscroll` 缺失，长列表的回弹/边界行为退化为系统默认。
4. **主题只接了一半**：`LocalMochiControlPalette`、`LocalMochiLiquidThumbs`、`hapticSpec`、`soundSpec` 全缺；`RoundedCornerShape` 与 `MochiRoundedRectangle` 混用；Material Icons 与 Lucide 混用。不会立刻崩，但会让组件行为与官方预期不一致（例如开关/滑块的拇指配色、触感档位）。

### 5.4 “启动后空白”的假设（按可能性排序，均待验证）

> 前提：没有拿到 4.1.0 的 `logcat` 或 `crash.log`。以下不是结论，是排查顺序。

**H1｜启动期抛异常，进程被系统结束（最可能）**
4.1.0 在首帧就挂载了 `MochiTheme` + `MochiBackdrop` + 新的玻璃表面；任何在 composition/布局阶段抛出的异常都会让窗口停在启动底色，看起来就是“空白”。CrashCatcher 会写 `crash.log` 后交给系统默认处理器（`CrashCatcher.kt:16-43`），所以“空白 + 闪退”很可能同时存在。
验证：`adb logcat` 抓 `FATAL EXCEPTION` / `AndroidRuntime`；读 `/sdcard/Android/data/com.a41probe.monitor/files/crash/crash.log`。

**H2｜玻璃背板/AGSL 在 vivo OriginOS 16 上渲染异常或卡死**
Mochi 的液态玻璃在 API 33+ 走三通道 AGSL + 背板捕获（`theme.md:117-147`）；vivo 对离屏层/RuntimeShader 的实现与 AOSP 有差异。4.0.0 的发布说明没有提到空白（当时玻璃是缺的），4.1.0 接回玻璃后才出现，时间点吻合——但这只是相关性，不是因果，必须用“关玻璃重打包”验证。
验证：把 `materials` 改成 `MochiMaterials()`（关玻璃）或设 `MochiGraphics.level = Mid` 重打包；若恢复正常，即命中。

**H3｜开屏/引导状态卡住**
`MainScreen` 的 `splash` 有 900ms 延时与 `withFrameNanos`，引导页依赖 `mio_prefs` 的 `KEY_ONBOARD_DONE`（`MainActivity.kt:195-219`、`:388-467`）。若首帧被 H1/H2 卡住，splash 永远不消失。
验证：清除应用数据后重装，观察是否停在开屏；或临时把 `splash` 初值改 `false` 重打包。

**H4｜系统栏/边到边冲突（低概率）**
4.1.0 用 AndroidX `enableEdgeToEdge()`（`MainActivity.kt:161`）而 `MochiTheme` 又自己管系统栏（`MochiSystemBars.kt:36-49`），且 App 额外设了 `isNavigationBarContrastEnforced=false`。通常只影响栏底色/图标，不足以整屏空白；但属于“应该按官方 `mochiEnableEdgeToEdge()` 改”的确定项。

**H5｜设备性能/内存（低概率）**
玻璃背板在低端机上的显存开销；4.1.0 的 APK 反而更小（37.3MB vs 39.4MB），不是体积问题。

### 5.5 五分钟抓日志（需要你或一台能连的手机）

```powershell
# 1) 安装 4.1.0 测试包（会与当前 3.15 冲突，先卸载旧版；卸载会清数据）
adb uninstall com.a41probe.monitor
adb install "D:\Program Files\Mio\dist\Mio-4.1.0-debug.apk"

# 2) 清日志并启动
adb logcat -c
adb shell am start -n com.a41probe.monitor/.MainActivity
Start-Sleep -Seconds 8

# 3) 抓崩溃与 Mochi 相关日志
adb logcat -d -v time | Select-String -Pattern "FATAL|AndroidRuntime|mochi|feice|Glass|Backdrop|AGSL"

# 4) 抓 App 自己的崩溃文件（外部私有目录；adb shell 可读）
adb shell cat /sdcard/Android/data/com.a41probe.monitor/files/crash/crash.log
```

判读：有 `FATAL EXCEPTION` → 按堆栈定位到具体 Mochi 组件；没有崩溃但白屏 → 走 H2 的“关玻璃”二分。

---

## 6. 迁移路线（四阶段，每阶段可回退）

> 原则：**先证明能跑，再换地基，再换壳，最后换页面。** 每个阶段独立提交、独立验收、独立回退；任何阶段失败都不影响当前可用版本。

### 阶段 0：独立探针（不改现有页面）

- 位置：`app/src/debug/java/com/a41probe/monitor/probe/MochiProbeActivity.kt` + `app/src/debug/AndroidManifest.xml` 注册（debug 专用，release 不含）。
- 内容：把官方 `MochiAppStarter.kt` 的三屏骨架搬进来（`mochiEnableEdgeToEdge` + `MochiTheme` + `ProvideMochiOverscroll` + `MochiNavHost` + 玻璃 + 图标 + 触感），**不接 Mio 数据**。
- 验收：debug 包装到真机，`adb shell am start` 打开探针 → 三屏可切换、返回手势正常、玻璃在 API 33+ 可见、无崩溃/白屏；连续开关 10 次不崩。
- 回退：删掉新增的探针 Activity 文件，并撤销 `app/src/debug/AndroidManifest.xml` 里的注册行。
- 为什么先做它：把“库/手机/工具链”与“Mio 集成”两类问题分开；4.1.0 的教训就是混在一起没法定位。

### 阶段 1：主题与材质地基

- 改 `ui/theme/Theme.kt`：`MochiTheme` 承载 colors/materials/`LocalMochiControlPalette`/`LocalMochiLiquidThumbs`/`hapticSpec`/`soundSpec`；`Ink` 只保留给图表/自绘读色。
- 改 `MainActivity.onCreate`：`mochiEnableEdgeToEdge()` 移到 `super.onCreate` 之前，删掉重复的系统栏设置。
- 改 `MioGlassHost`：删 Haze/Miuix Backdrop/Prismal 源，改为 `rememberMochiBackdrop` + `mochiBackdropSource` + `LocalMochiBackdrop`；`MioGlassSurface` 内部转调 `MochiGlassSurface`。
- 保留所有页面与自绘组件不动——先让“旧页面跑在新主题上”。
- 验收：11 个页面均可见可操作；玻璃三档（关/简/全）切换生效；78 个单测全绿；真机首屏截图 + 三档截图。
- 回退：`git revert` 本阶段提交，或回到 `v3.15.0` tag。

### 阶段 2：壳层与导航

- `MainActivity`：`when(screen)` + `AnimatedContent` → `MochiNavHost` + `rememberMochiNavigator`；5 个 tab → `MochiTabScaffold`（`MochiTabBar` 自动让位）；整页 → `nav.push`。
- 顶栏：`MioTopBar`/`MioPageTopBar` → `MochiTitleBar` / `MochiCompactTitleScaffold`；顶栏按钮补 `navId` 与 `contentKey`。
- 返回：`BackHandler` 交给 Mochi 的 predictive back；Manifest 加 `android:enableOnBackInvokedCallback="true"`。
- 验收：5 个 tab 来回切 30 次不丢状态；进入设置/详情再返回位置正确；返回手势与系统返回一致；底栏在整页时隐藏；顶栏玻璃滚动边缘生效。
- 回退：保留旧壳层代码路径，用一个 `BuildConfig`/设置开关切换一版；确认后再删。

### 阶段 3：逐页组件

顺序：设置 → 监控端/设备详情/被监控 → 仪表盘/CPU/GPU/电池/温度 → 传感器/工具页。

- 设置页：`MioSwitchRow`→`MochiListRow`+`MochiSwitch`；`MioChoiceRow`→`MochiSegmentedControl`；`AlertDialog`→`MochiDialog`；`OutlinedTextField`→`MochiTextField`。
- 列表页：`MochiListSection`/`mochiListSection` + `MochiEmptyState`。
- 仪表页：保留 `Charts.kt` 自绘；读数用 `MochiCounterText`；卡片改成“少卡片、大留白”的版式（需产品确认，见 §7 决策点）。
- 图标：Material → `MochiLucideIcon`，建立图标名映射表（`docs/components/icons.md`）。
- 验收：每页“进入→滚动→交互→返回”四步手测 + 截图；单测全绿；无 `RoundedCornerShape` 残留（或列入白名单）。
- 回退：逐页独立提交，单页可单独回退。

### 工作量与顺序

| 阶段 | 内容 | 估算（1 人，含真机回归） | 关键风险 |
|---|---|---|---|
| 0 | 探针 | 0.5–1 天 | 手机/驱动/安装 |
| 1 | 主题与材质 | 1–2 天 | 玻璃在 vivo 的表现 |
| 2 | 壳层与导航 | 2–3 天 | 返回/转场/状态保存 |
| 3 | 逐页组件 | 4–6 天 | 设置页与仪表盘版式 |
| 合计 | | **8–12 个工作日** | |

> 这是“一个人、有真机、每阶段验收”的估算；如果继续在没有设备的环境里改，时间不可控，且会重复 4.x 的错误。

---

## 7. 风险与需要你拍板的事

### 7.1 技术风险

| 风险 | 说明 | 缓解 |
|---|---|---|
| 无真机验证 | 本机 `adb devices` 为空，SDK 无模拟器；编译通过 ≠ 界面正常 | 阶段 0 必须上真机；每次改动给可安装 APK |
| 玻璃兼容性 | Mochi 玻璃在 API 33+ 走 AGSL，vivo 上未验证；Beta | 默认“简版/关闭”，玻璃作为可选档；保留 `MochiMaterials()` 回退 |
| 性能/耗电 | 实时玻璃每帧采样合成；Mio 本身就是 1s 采集的监控 App | 保持现有三档设置；默认不推荐“全透” |
| API 漂移 | Mochi <1.0，minor 可能 Breaking | 锁 `0.3.0`；升级单独一轮读 `CHANGELOG` Breaking |
| Compose 版本差 | 库用 BOM 2025.04 编译，App 用 2026.09 | 阶段 0 探针先验证；异常时降 BOM 试验 |
| 许可 | 迁移会删掉 GPL-3.0 的 BiliPai 搬运代码；仓库当前整体 GPL-3.0 | 是否改许可证由你决定；Mochi 是 Apache-2.0，兼容 GPL-3.0 |
| 版式冲突 | Mochi 主张“一屏一个焦点、少卡片”，Mio 仪表盘是“高密度卡片” | 需要你选：保留高密度（只用 Mochi 控件）或按 Mochi 重排（更“苹果”） |

### 7.2 需要你决定的三件事（不影响本轮交付）

1. **迁移目标**：是“换成 Mochi 的外观与交互”（保留高密度仪表盘），还是“按 Mochi 的设计规范重排页面”（更少卡片、更大留白）？
2. **玻璃默认档**：迁移后默认“关/简/全”哪一档？（Mochi 官方要求把实时玻璃做成用户可控开关，并在开启前提示耗电，见 `application-integration.md:92`。）
3. **许可证**：删掉 GPL 搬运代码后，是否继续保持 GPL-3.0？（不改也能用，只是义务变少。）

---

## 8. 附录

### A. 证据基准

| 对象 | 版本/提交 | 说明 |
|---|---|---|
| mochi-compose | `main` `ab16d1a` / tag `v0.3.0` `3bd5fc27` | 文档与源码基准 |
| mochi AAR | `0.3.0`（Maven Central） | POM/module/AAR 元数据 |
| Mio | HEAD `5ef95eb`（v3.15.0 / 450） | 当前工作树 |
| Mio 4.0.0 | `3624a19` | 首次迁移 |
| Mio 4.1.0 | `bfb2e9f` | 恢复玻璃后上机空白 |
| Mio 4.1.1 | `91d6402` | 界面回退 |

### B. 常用命令

```powershell
# 打包 + 单测（本机环境）
$env:JAVA_HOME="$env:LOCALAPPDATA\mio-build\jdk21"
$env:ANDROID_HOME="$env:LOCALAPPDATA\mio-build\sdk"
Set-Location "D:\Program Files\Mio"
.\gradlew.bat --no-daemon assembleDebug testDebugUnitTest

# 安装（先卸载同包名旧版，卸载会清数据）
adb uninstall com.a41probe.monitor
adb install -r "app\build\outputs\apk\debug\app-debug.apk"

# 启动并抓日志
adb logcat -c; adb shell am start -n com.a41probe.monitor/.MainActivity
adb logcat -d -v time | Select-String "FATAL|AndroidRuntime|mochi|feice"
```

### C. 术语对照

| 文档里的词 | 白话 |
|---|---|
| MochiTheme | Mochi 的“总主题”，颜色/字/圆角/材质/触感都从这里取 |
| Materials | 玻璃材质的开关与档位（栏、菜单、面板、弹窗） |
| Backdrop | 玻璃背后要“采样”的那层内容 |
| navId / contentKey | 顶栏按钮的“身份牌”，跨页面变形时靠它配对 |
| MochiTabScaffold | 带状态保存的标签页骨架 |
| MochiNavHost | Mochi 自己的页面栈与转场 |
| G2 连续曲率 | 苹果那种“看不出接缝”的圆角 |
| AGSL | Android 13 起的 GPU 着色器能力，液态玻璃靠它 |

### D. 尚未核实、需要真机补的证据

- 4.1.0 空白页的 `logcat` / `crash.log` 堆栈（最重要）。
- vivo OriginOS 设备上 Mochi 玻璃的实际表现（探针阶段补）。
- 探针三屏在 API 26/31/33 三档设备上的降级表现（如有设备）。
- Mochi 在 Mio 的 Compose BOM 2026.09 上是否有运行时告警（探针阶段补）。

---

*本报告只新增文档，不修改 Mio 源码、依赖、版本号与 git 历史。文中“待验证”的结论在拿到真机日志前不得当作事实使用。*
