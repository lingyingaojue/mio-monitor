# 更新日志

## v4.2.0

- 重构 OriginOS 调校：开关绑定用户意图，实际值独立显示；所有启用、改档、关闭、恢复和守护进入唯一串行事务，失败回滚、保存启用前快照，系统重置后仍可关闭；旧版遗留意图只清理不自动复活；
- 真正控制与共存：触控用 `vts_game_para_adjust`，插帧/超分成组管理并恢复固件派生键，视效与 Monster+ 多键启停；新增“游戏超分”高清 `1:0` / 极致 `2:0`，与插帧默认 `2:` 共用键安全交还；
- 高刷改为“高刷模式”：经实测有效的 vivo 刷新率设置控制并由实际显示采样确认，未达到目标自动回滚，关闭恢复原键；本机验证 60↔120Hz，144Hz 仍受固件调度限制，不宣称硬锁；
- 修复顶栏设置按钮在窄/宽屏、不同密度下的位置异常，改用约束布局并增加 Compose 回归测试；
- 新增 [AI 适配指南](docs/AI适配指南.md) 与 [v4.2.0 发布说明](docs/releases/v4.2.0.md)，注明 iQOO Neo10 Pro+（V2463A，OriginOS 7）适配范围与限制；
- 版本号 4.2.0 / versionCode 476；120 个 JVM 测试通过，lint 通过（0 error）。

## v4.1.5

- 设置 → 关于 新增**「开源许可」**页：本应用 GPL-3.0 / 上游 MIT / 第三方组件（BiliPai、Miuix、mochi-compose、Haze、PrismalAGSL、Compose/AndroidX、Kotlin/kotlinx、Shizuku）与素材说明，并注明完整许可文本位置与项目地址；
- `THIRD_PARTY_NOTICES.md` 补 mochi-compose、kotlinx-collections-immutable；开发文档新增 §7.21；
- 其余功能与 v4.1.4 相同；v3.15.0 → v4.1.4 的全部变化见 `docs/releases/v4.1.4.md`；
- 版本号 4.1.5 / versionCode 475（可覆盖安装 4.1.4，数据保留）。

## v4.1.4

- 修复 Android 16+ / OriginOS 7 收紧 sysfs 后「好多数据读不到」：
  - **电池电流 / 功率**：sysfs `current_now` 被拒时改用系统 `BatteryManager` 属性（`CURRENT_NOW`，缺失再用 `CURRENT_AVERAGE`）兜底；放电负电流不再被丢弃，功率按 V×I 现算；
  - **充入电量（循环）**：回退 `BATTERY_PROPERTY_CHARGE_COUNTER`；
  - **循环次数**：回退广播 `EXTRA_CYCLE_COUNT`（API 34+），本机实测 748 次；
  - **设置 → 设备信息 → 内核**：`/proc/version` 被拒时回退 `System.getProperty("os.version")`，显示真实内核版本；过长版本串截到 `-g<hash>` 之前（如 `Linux 6.6.127-android15-8`），不再把「内核」名称挤出单行；
  - sysfs 能读的机型仍优先 sysfs，`BatteryData` 字段与 CSV/Agent 协议不变；
  - **仍读不到（ROM 锁死、本机无 Root）**：设计容量、满电学习容量、健康度%、OCV、充电截止电压、充电限流档位、充电器输入侧、GPU 占用/频率——这些节点连 Shizuku 的 shell 都被拒，只有 Root 能读；继续显示「–」，不估算；
- 版本号 4.1.4 / versionCode 474（可覆盖安装 4.1.3，数据保留）。

## v4.1.3

- **接入 mochi-compose 0.3.0**（`io.github.feice11:mochi-compose`，Apache-2.0）替换部分控件外观，玻璃材质 / 卡片 / 底栏 / 图表 / 页面结构零改动：
  - 顶栏：齿轮改 mochi 图标按钮（44dp，按下放大 + 跟手 + 拖远取消）；权限徽章改 mochi 紧凑胶囊，点开出面板（三档说明 + 当前状态 + 前往设置），原权限说明底部弹层删除；
  - 设置页：明暗模式 → 选择列表；配色预设 / 角色立绘 / 触感强度 / 界面质感 → 分段选择器（四组同宽等分居中，触感强度保留按住持续震、松手停）；界面动效 → 只有右侧值是可点的弹出层；
  - 实验功能：高刷锁定的「刷新率目标」与插帧的「插帧预设」都改成选择列表（两个旧弹窗删除），开关一律未改；
  - 按钮：`ProbeButton` 内部换 mochi 胶囊按钮（23 处调用点不动）、六个整页的返回按钮换 mochi 图标按钮、三个对话框的确定/取消换 mochi 文字按钮；
- 依赖锁 `mochi-compose 0.3.0` + `kotlinx-collections-immutable 0.5.2`，未引入 mochi-icons；主题只在控件小块挂载（`ui/mochi/MioMochiScope`），配色由 `Ink`/明暗派生，材质固定纯色；
- 已知变化：明暗模式下拉带一次 mochi 内建轻震；权限面板展开瞬间徽章被形变遮住；顶栏徽章簇右移约 5dp；配色第 3 段显示「雾天」（数据为「雾天青」）；详见 `docs/releases/v4.1.3.md`；
- 版本号 4.1.3 / versionCode 473（可覆盖安装 4.1.2，数据保留）。

## v4.1.2

- 修复 OriginOS 7（Android 17）上「OriginOS 调校」开了不生效、反复开无效：
  - **全局高刷锁定**改写 `global.vivo_screen_refresh_rate_mode`（OriginOS 只认这个 key），实测 144Hz 真生效；关闭时写回原值、不删除该 key；
  - 写完与页面刷新时实测显示模式，系统没采纳时如实显示「已写入，但系统仍停在 60 Hz」，不再谎报「已生效」；
  - **触控拉满**判定改为 >0（系统会把 1 归一化成 180 之类），开关不再自己弹回；
  - **Monster+** 改为 Root 优先、Shizuku 兜底（实测 shell 身份可写入并保持），不再因无 Root 直接置灰；
  - 「保持生效」守护新增 key 变更监听，被系统改回时 1 秒内重写；
- 冷启动后第一次写入不再失败：读写入通道前先探测一次 Shizuku；
- 「全部恢复系统默认」按每项结果分别复位，前面失败不再连累后面的项；
- 调校页新增「系统刷新率」通道行与更准确的状态文案；
- 版本号 4.1.2 / versionCode 472（可覆盖安装 4.1.1，数据保留）。

## v3.15.0

- 新增 **Monster+ 模式（Root 专用）**：写入 `Settings.System.game_plus_mode_key`，写入后回读校验，可关闭并恢复默认；
- Root 专用写入通道：ADB 直写 / Shizuku 不会冒充 Root 执行 Monster+；
- 实验功能页增加 Root 状态提示与风险确认；
- 修复 Monster+ 卡片状态文案重复；
- README 重做，增加下载、截图、权限、构建与 Release 说明。

## v3.14.0

- RootBridge 支持 **KernelSU Next / KernelSU / Magisk / APatch** 管理器检测；
- 支持 `su`、`/system/bin/su`、`/debug_ramdisk/su`、`/data/adb/ksu/bin/su` 等多路径探测；
- 设置页支持“检测并授权 Root”、打开 Root 管理器，区分已激活 / 待授权 / 已拒绝 / 未检测到；
- Root 写入使用 8s 超时（覆盖 `app_process` 冷启动），写入后回读校验；
- 修复 Root 管理器包可见性（Manifest `<queries>`）。

## v3.13.x

- 温度页标签中文化：CPU / GPU / NPU / 外壳 / 冷却设备 / HAL 等；
- 无数据自动隐藏：null / 0 / 负值 / NaN 温度、无效冷却设备、空分组与空网格不再占位；
- 热区与冷却设备分组显示，CPU / GPU 卡片改为折叠菜单。

## v3.12

- 温度页读取全部热区、全部冷却设备、trip 阈值与 Thermal HAL 数据；
- CPU / GPU 温度卡改为与「热缓解动作」同款折叠菜单；
- 底部网格按可读热区动态展示。

## v3.11

- 触感反馈改为波形 + 时长 + 振幅三重区分；
- 「显示角色立绘」改为关闭 / 小 / 中 / 大四档，并自动迁移旧设置。

## v3.10

- 设置页把液态玻璃、玻璃透明度、玻璃引擎、底部导航栏收敛为「界面质感」三档；
- 旧四档设置自动迁移，重启保持。

## v3.5 – v3.9

- OriginOS 实验调校：触控拉满、强开全局插帧、全局高刷锁定、全局视效增强；
- 写入通道自动选择 ADB 授权 / Root / Shizuku，写后回读校验；
- 接入 Haze / PrismalAGSL 液态玻璃，卡片支持全透模式与弹窗可读性优化。

## v3.0 – v3.4

- 基于 BiliPai / Miuix 全量重做 UI：五 tab 玻璃底栏、玻璃顶栏、分组卡片、Miuix 设置页；
- 接入 Miuix Backdrop 光学链与 BiliPai 原版 `FloatingBottomBar`；
- 支持浅色 / 深色 / 跟随系统主题、角色与配色独立设置。

更早版本请查看仓库提交历史与 [开发文档](docs/开发文档.md)。
