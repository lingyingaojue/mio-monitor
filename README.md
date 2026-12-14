<div align="center">

<img src="docs/assets/icon.png" width="112" alt="Mio 澪" />

<h1>Mio 澪</h1>

**实时读懂手机的 CPU、GPU、电池与温度。**

Mio v2.0 的个人改造版 · BiliPai / Miuix 液态玻璃 UI · Root / Shizuku 双提权通道

<br/>

[![Latest release](https://img.shields.io/github/v/release/lingyingaojue/mio-monitor?label=release&labelColor=27303D&color=4C8BF5)](https://github.com/lingyingaojue/mio-monitor/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/lingyingaojue/mio-monitor/total?label=downloads&labelColor=27303D&color=4C8BF5)](https://github.com/lingyingaojue/mio-monitor/releases)
![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.4-7F52FF?logo=kotlin&logoColor=white)
![Compose](https://img.shields.io/badge/Compose-Miuix-4285F4?logo=jetpackcompose&logoColor=white)
[![License](https://img.shields.io/badge/License-GPL--3.0-blue.svg)](LICENSE)

<a href="docs/screenshots/v415/09-topbar-permission.jpg">
    <img src="docs/screenshots/v415/09-topbar-permission.jpg" width="300" alt="Mio 澪 仪表盘与权限面板（v4.1.5 图库）" />
</a>

<sub>真机截图 · 未作修饰</sub>

</div>

---

> [!IMPORTANT]
> 这是基于 [Mio 澪](https://github.com/PRTS168/mio-monitor) v2.0 源码的**个人改造分支**，不是原作者官方发布。Root 实验功能和 Monster+ 由本分支自行加入，请自行评估风险。

## 下载

[![Download latest](https://img.shields.io/badge/下载最新版-GitHub%20Releases-4C8BF5?style=for-the-badge&logo=github)](https://github.com/lingyingaojue/mio-monitor/releases/latest)

- 最新版本：**v4.2.0**（versionCode 476）
- APK：`Mio-4.2.0-debug.apk`
- 系统要求：Android 8.0（API 26）及以上
- **安装前请卸载官方 Mio 或其他签名的 Mio**：本包与官方版同为 `com.a41probe.monitor`，但不使用官方签名，覆盖安装会签名冲突；卸载会清除应用数据。

> [!WARNING]
> Release 中的 APK 为 **debug 签名测试构建**，适合尝鲜和自用，不建议作为长期正式签名版本分发。

## 本次更新（v4.2.0）

- **OriginOS 调校重做**：意图/实际分离、串行事务、启用前快照、失败回滚、旧版无损迁移；关闭不再被守护写回。
- **游戏超分**：新增高清 `1:0` / 极致 `2:0`，与插帧共享键安全共存；触控、插帧、视效、Monster+ 改用真实成组控制面。
- **高刷模式**：经 vivo 刷新率设置控制并按实际显示采样，失败自动回滚；iQOO Neo10 Pro+ 实测 60↔120Hz，144Hz 受固件调度限制，不宣称硬锁。
- **顶栏修复**：设置按钮改用约束布局，修复不同设备宽度/密度下偏位；120 个 JVM 测试与 Compose 布局回归。
- 详细兼容性、限制与安装说明见 **[v4.2.0 发布说明](docs/releases/v4.2.0.md)**。

## 功能

- **CPU**：每核频率与占用、动态簇识别（超大核 / 性能核 / 能效核）、总占用曲线、频率档位驻留、governor 与簇上限、负载均值。
- **GPU**：占用、频率与核心温度；自动适配 Adreno / Mali / 联发科 GED 等多平台节点。
- **电池**：电量、充放电状态、电压、电流、功率、健康度、循环次数、充电器输入侧数据、24 小时容量趋势。
- **温度与散热**：结温 / 外壳温度、全部热区与 trip 阈值、冷却设备、Thermal HAL 分类温度；自动过滤恒定值与无效热区。
- **内存与传感器**：内存 / Swap 明细，加速度计、陀螺仪、磁力计、光线、距离等真实物理量。
- **局域网双模式**：一台设备作为被监控端通过 mDNS 广播，另一台自动发现并查看实时曲线；不经过外部服务器。
- **数据导出**：CSV 分 META / RAW / RENDERED 三段，保留内核原始单位与来源路径。
- **外观**：BiliPai / Miuix 液态玻璃界面，三种主题与独立角色 / 配色设置，支持关闭玻璃效果。
- **OriginOS 实验调校**：高刷模式、游戏触控增强、强开插帧、游戏超分、游戏视效增强、Monster+；详见下文。

## iQOO Neo10 Pro+ 适配说明

- 机型：**iQOO Neo10 Pro+**（型号 V2463A）
- 系统：Android 17 / OriginOS 7（Funtouch OS 17.0）· PD2463E_A_17.2.10.3.W10
- 提权：Shizuku 授权，无 Root

本分支针对 **iQOO Neo10 Pro+ / V2463A** 做了专项适配与真机验证，但适配不等于所有功能都可用：

- 已验证：监控读数、高刷模式 60↔120Hz（关闭恢复且守护不复活）、游戏触控增强、游戏视效增强、插帧 60→120 成组写入/关闭、Monster+ 四键启停恢复。
- 游戏超分：高清/极致键值、改档、与插帧共存及恢复已验；实际画面提升需在支持该能力的游戏内确认。
- 本机限制：RMS 投票不被固件采纳；AOSP 首选项只记偏好；高刷 144Hz 未达到目标会自动回滚；插帧 144 档被固件回退。参数已保持不等于每个游戏都有肉眼效果。

**其它 vivo/iQOO 机型、不同 ROM/系统版本需自行验证或自行适配，不要直接套用本机结论。** 你可以把自己的手机和 AI 编码助手一起用起来：让 AI 先读 [AI 适配指南](docs/AI适配指南.md)，该文档包含代码地图、键/命名空间、事务与迁移要求、真机探测/回滚步骤和验收报告模板。可这样告诉它：

> 阅读 Mio 仓库的 docs/AI适配指南.md，为我的（型号/固件版本）只读探测并备份，再逐项验证和适配 OriginOS 调校；只保留实际可写入、可保持、可关闭恢复的功能，最后还原设备并报告证据。

## 截图

> 图库说明：下列仍为 v4.1.5 的既有真机图库；本次发布环境中手机断开连接，未用旧图冒充 v4.2.0 的新调校界面截图。v4.2.0 的新高刷模式、游戏超分与调校页界面请在安装后查看；更新后的真实截图将在设备重新连接后补充。

| 设置 · 外观 | 明暗模式 |
|:---:|:---:|
| <img src="docs/screenshots/v415/01-appearance.jpg" width="260" /> | <img src="docs/screenshots/v415/02-mode-dropdown.jpg" width="260" /> |

| 界面动效 | 实验功能 · 选择列表 |
|:---:|:---:|
| <img src="docs/screenshots/v415/03-motion.jpg" width="260" /> | <img src="docs/screenshots/v415/04-experiment.jpg" width="260" /> |

| 电池（读数恢复） | 开源许可 |
|:---:|:---:|
| <img src="docs/screenshots/v415/05-battery.jpg" width="260" /> | <img src="docs/screenshots/v415/06-license-top.jpg" width="260" /> |

| 开源许可 · 完整文本 | 设置 · 设备信息与关于 |
|:---:|:---:|
| <img src="docs/screenshots/v415/07-license-bottom.jpg" width="260" /> | <img src="docs/screenshots/v415/08-settings-about.jpg" width="260" /> |

## 权限

| 档位 | 可读取 / 可操作范围 |
|---|---|
| **免提权**（默认） | 电量、电池温度与电压、内存、传感器、部分 GPU 占用、多数机型的 CPU 频率 |
| **Shizuku**（推荐，无需 Root） | 热区温度、散热动作、CPU 占用、充电器输入侧电压电流、更多 sysfs 节点 |
| **Root** | GPU 频率、cpu0 上限、原生充电输入等受 SELinux 限制的节点，以及 Root 专用实验功能 |

未授权时相关卡片显示空态与授权入口，不影响其余功能。Root 能力见 [v3.14 说明](docs/开发文档.md)。

## OriginOS 实验功能（默认关闭）

所有开关默认关闭、首次进入需确认风险。开关代表“仍要求 Mio 控制”，实际值另行显示：

- **高刷模式**：vivo 屏幕刷新率设置 + 实际显示采样；未采用即回滚，可能随省电/温控自适应。
- **游戏触控增强 / 强开插帧 / 游戏超分 / 游戏视效增强 / Monster+**：写入 GameCube、GameWatch、PEM 等厂商在游戏场景读取的固定参数；游戏内实际效果取决于固件和硬件。
- 启用前保存完整快照（含原本不存在/派生键），改档或关闭失败回滚；关闭先撤销意图再恢复原值/交还共享层，可重复重试。旧版调校只迁移清理，不自动重开。
- 系统参数写入有风险；适配与故障排查见 [AI 适配指南](docs/AI适配指南.md) 和 [v4.2.0 发布说明](docs/releases/v4.2.0.md)。

## 安装

1. 从 [Releases](https://github.com/lingyingaojue/mio-monitor/releases/latest) 下载 APK；
2. 先卸载已安装的官方 Mio（同包名不同签名）；
3. 允许「安装未知来源应用」后安装；
4. 需要完整数据时安装 [Shizuku](https://shizuku.rikka.app/) 并在应用内授权；有 Root 时可直接使用 Root 通道。

## 构建

需要 **JDK 21**、**Android SDK Platform 37** 与 **Build Tools 37**：

```bash
./gradlew assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk

./gradlew testDebugUnitTest
./gradlew lintDebug
```

`local.properties` 中配置 `sdk.dir`。版本号在 `app/build.gradle.kts`。

### 源码基线

本项目基线为 **Mio 官方 Releases v2.0 源码包**（tag `v2.0` / `e35dfd3`），并叠加 Mio 3.x 自定义提交。源码包与本地 tag 树已逐文件校验（84 个文件，0 差异）：

```bash
powershell -ExecutionPolicy Bypass -File tools/verify-upstream-source.ps1
```

详见 [docs/UPSTREAM_SOURCE.md](docs/UPSTREAM_SOURCE.md)。

## 文档

- [更新日志](CHANGELOG.md)
- [v4.2.0 发布说明与 iQOO Neo10 Pro+ 适配范围](docs/releases/v4.2.0.md)
- [给其它 AI 的适配指南](docs/AI适配指南.md)
- [开发文档](docs/开发文档.md)
- [第三方组件与许可说明](THIRD_PARTY_NOTICES.md)
- [源码基线说明](docs/UPSTREAM_SOURCE.md)

## 致谢

- 上游 [Mio 澪 / PRTS168](https://github.com/PRTS168/mio-monitor)：原始监控内核与数据体系；
- [BiliPai](https://github.com/jay3-yy/BiliPai)：`design-tokens`、`design-system`、`FloatingBottomBar` 等 UI 组件；
- [Miuix](https://github.com/miuix-kotlin-multiplatform/miuix)：Miuix 组件与 Backdrop 光学链；
- [PrismalAGSL](https://github.com/styropyr0/PrismalAGSL)：卡片液态玻璃材质；
- [Haze](https://github.com/chrisbanes/haze)：低版本玻璃降级路径；
- [Shizuku](https://github.com/RikkaApps/Shizuku)：无 Root 提权通道。
- [vivo-HighRefresh-NoRoot](https://github.com/AndroPlus-org/vivo-HighRefresh-NoRoot)：公开的 vivo RMS 协议参考（MIT）；
- [Origin Tweaks](https://github.com/Teemo4621/origin-tweaks)：GameCube/GameWatch 厂商键值事实参考（独立实现，不分发其代码）。

## 许可

本项目自 v3.0 起以 **GNU General Public License v3.0** 分发，完整文本见 [LICENSE](LICENSE)。Mio 2.0 及更早版本由原作者以 MIT License 发布；搬运的 BiliPai 代码保留原始版权与 SPDX 声明，详见 [NOTICE](NOTICE) 与 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。

本项目与 vivo、iQOO、Mio 原作者均无隶属关系；Monster+ / Root 调校功能可能因系统版本、机型、Root 方案不同而失效，使用前请自行备份并承担风险。
