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
    <img src="docs/screenshots/v415/09-topbar-permission.jpg" width="300" alt="Mio 澪 仪表盘与权限面板" />
</a>

<sub>真机截图 · 未作修饰</sub>

</div>

---

> [!IMPORTANT]
> 这是基于 [Mio 澪](https://github.com/PRTS168/mio-monitor) v2.0 源码的**个人改造分支**，不是原作者官方发布。Root 实验功能和 Monster+ 由本分支自行加入，请自行评估风险。

## 下载

[![Download latest](https://img.shields.io/badge/下载最新版-GitHub%20Releases-4C8BF5?style=for-the-badge&logo=github)](https://github.com/lingyingaojue/mio-monitor/releases/latest)

- 最新版本：**v4.1.5**（versionCode 475）
- APK：`Mio-4.1.5-debug.apk`
- 系统要求：Android 8.0（API 26）及以上
- **安装前请卸载官方 Mio 或其他签名的 Mio**：本包与官方版同为 `com.a41probe.monitor`，但不使用官方签名，覆盖安装会签名冲突；卸载会清除应用数据。

> [!WARNING]
> Release 中的 APK 为 **debug 签名测试构建**，适合尝鲜和自用，不建议作为长期正式签名版本分发。

## 本次更新（v4.1.5）

相对上一个发布版 **v3.15.0**，这次改的是控件和交互，外加新系统读数、OriginOS 调校和开源许可页。玻璃页面、页面结构、图表都没有动。

**界面与交互**

- 明暗模式：改成下拉选择（跟随系统 / 浅色 / 深色）。
- 配色预设、角色立绘、触感强度、界面质感：改成四段等宽选择条，居中排列、长度宽度一致；触感强度按住持续震动、松手停止。
- 界面动效：点右侧数值弹出选择层，选完自动收起。
- 实验功能：高刷锁定的「刷新率目标」、插帧的「插帧预设」改成选择列表。
- 按钮全部换新：顶栏齿轮（按住放大、跟手拖动、拖远取消）、六个整页的返回按钮、对话框的确定 / 取消、设置页各按钮。
- 顶栏权限徽章改成胶囊样式，点开弹出面板：三档说明 + 当前状态 + 前往设置。
- 实验功能「设备与权限」文字两侧留白；提权通道的授权按钮去掉「Root」字样；提权方式不再写「实时」。

**OriginOS 调校**

- 全局高刷锁定改为写系统认的键，能真正生效；系统没采纳时如实提示，不谎报「已生效」。
- 触控拉满判定修正，开关不再自己弹回。
- Monster+ 改为 Root 优先、Shizuku 兜底。
- 「保持生效」被系统改回时 1 秒内自动重写；冷启动后第一次写入不再失败。
- 「全部恢复系统默认」逐项复位，前面失败不连累后面。

**新系统数据读取**

- 电池电流、功率、充入电量、循环次数恢复显示；放电电流带 +/− 号，功率按电压 × 电流计算。
- 设置 → 设备信息 → 内核显示真实版本号。
- 仍然读不到的（没有 Root）：设计容量、健康度、开路电压、充电截止电压、充电器输入侧、GPU 占用 / 频率，继续显示「–」，不做估算。

**开源许可**

- 设置 → 关于 → 开源许可：本应用 GPL-3.0、上游 MIT、第三方组件、素材说明、完整许可文本位置。

完整说明与截图见 [v4.1.5 发布页](https://github.com/lingyingaojue/mio-monitor/releases/tag/v4.1.5)。

## 功能

- **CPU**：每核频率与占用、动态簇识别（超大核 / 性能核 / 能效核）、总占用曲线、频率档位驻留、governor 与簇上限、负载均值。
- **GPU**：占用、频率与核心温度；自动适配 Adreno / Mali / 联发科 GED 等多平台节点。
- **电池**：电量、充放电状态、电压、电流、功率、健康度、循环次数、充电器输入侧数据、24 小时容量趋势。
- **温度与散热**：结温 / 外壳温度、全部热区与 trip 阈值、冷却设备、Thermal HAL 分类温度；自动过滤恒定值与无效热区。
- **内存与传感器**：内存 / Swap 明细，加速度计、陀螺仪、磁力计、光线、距离等真实物理量。
- **局域网双模式**：一台设备作为被监控端通过 mDNS 广播，另一台自动发现并查看实时曲线；不经过外部服务器。
- **数据导出**：CSV 分 META / RAW / RENDERED 三段，保留内核原始单位与来源路径。
- **外观**：BiliPai / Miuix 液态玻璃界面，三种主题与独立角色 / 配色设置，支持关闭玻璃效果。

## 实测环境

- 机型：**iQOO Neo10 Pro+**（型号 V2463A）
- 系统：Android 17 / OriginOS 7（Funtouch OS 17.0）· PD2463E_A_17.2.10.3.W10
- 提权：Shizuku 授权，无 Root

上面的数据都在该机型上逐项核对；其它机型未逐项验证，读数以系统实际回报为准，读不到的项显示「–」。

## 截图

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

v3.5 起提供 OriginOS 调校白名单，所有开关默认关闭、首次进入需确认风险：

- 触控拉满、强开全局插帧、全局高刷锁定、全局视效增强；
- v3.15 新增 **Monster+（Root 专用）**：通过 Root 写入 `Settings.System.game_plus_mode_key`，写入后回读校验；
- 所有写入前备份原值，可一键恢复默认 / 原始值；ADB 直写、Shizuku 不会冒充 Root 写 Monster+；
- 系统设置写入有风险，详见 [开发文档 §7.17 / §7.18](docs/开发文档.md)。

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

## 许可

本项目自 v3.0 起以 **GNU General Public License v3.0** 分发，完整文本见 [LICENSE](LICENSE)。Mio 2.0 及更早版本由原作者以 MIT License 发布；搬运的 BiliPai 代码保留原始版权与 SPDX 声明，详见 [NOTICE](NOTICE) 与 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。

本项目与 vivo、iQOO、Mio 原作者均无隶属关系；Monster+ / Root 调校功能可能因系统版本、机型、Root 方案不同而失效，使用前请自行备份并承担风险。
