# 给 AI 的 Mio OriginOS 调校适配指南

这份文档写给“拿到用户自己的 vivo/iQOO 手机和本仓库的另一个 AI”。目标不是把某台 V2463A 的键值硬套到所有设备，而是用只读探测、受控试验和事务化代码，为自己的固件得到一份有证据的兼容矩阵。先读 [v4.2.0 发布说明](releases/v4.2.0.md) 和 [开发文档](开发文档.md)。

## 一、先守规则

1. 只操作用户明确授权、正在连接自己电脑的手机；先说明会临时修改哪些键，结束恢复测试前状态。
2. 先备份 `run-as <pkg> ls shared_prefs`、`mio_toolbox.xml` 和相关系统键；原始备份放忽略目录，不提交设备信息、聊天通知或 APK。
3. 一次只验证一个功能。不要猜未知值批量写、不要照搬其它机型全部设置、不要用 `service call` 猜厂商 Binder 事务号。
4. `exit=0`、命令打印成功、写后立即回读、`Display.mode.refreshRate` 的最高档都不等于实际生效。分别记录“请求/键已保持”“系统实际显示”“游戏内观感”。
5. 不绕过 Android 权限或签名；没有 Root/Shizuku 时只实现公开可用的部分。不使用无限守护循环对抗固件；固件拒绝就回滚并标不支持。
6. 不 force push、不改写用户原有调校。改 schema 必须写迁移，升级不能重新开启旧功能或清掉正在使用的快照。

## 二、代码地图

| 文件 | 职责 |
|---|---|
| `data/toolbox/OriginSettings.kt` | 功能枚举、固定键/值规格、插帧社区档位、解析与通道能力；没有任意 key/value 输入 |
| `data/toolbox/OriginSettingsBridge.kt` | 直写 global/secure（有 `WRITE_SECURE_SETTINGS`）与 Shizuku/Root `app_process` 特权写入；逐键回读 |
| `data/toolbox/ToolboxController.kt` | 唯一串行执行器：启用、改档、关闭、回滚、守护 reconcile、旧版迁移与 UI 状态投影都在这里 |
| `data/toolbox/ToolboxConfig.kt` | `mio_toolbox` v4：desired、启用前快照、首次原始值、事务日志、共享超分原值；普通关闭不清原始备份 |
| `data/toolbox/SuperResolutionPolicy.kt` | `gamecube_super_resolution` 共享键仲裁：超分显式档优先，其次插帧 `2:`，否则原基线 |
| `data/toolbox/ToolboxShellWriter.kt` / `ToolboxRmsHelper.kt` / `VivoRmsVote.kt` | `app_process` 批量写设置、RMS 协议与诊断。当前 RMS 不作为高刷生效路径 |
| `data/toolbox/ToolboxGuardService.kt` | 可选守护，只向串行控制器提交 reconcile；不直接绕过事务写系统 |
| `ui/screens/ToolboxScreen.kt` | 意图开关、实际状态、档位选择与恢复入口 |
| `src/test/.../toolbox`、`src/androidTest/.../MioTopBarLayoutTest.kt` | JVM 规格/仲裁/协议测试、顶栏布局回归 |

调试入口（仅 debug 包）：向 `com.a41probe.monitor/.debug.ToolboxDebugReceiver` 发 `com.a41probe.monitor.DEBUG_TOOLBOX`，`action=enable|disable|setinterp|setrefresh|setsr|restore|guard|state|reapply`，`feature=` 用枚举 id。操作是异步的，结果从应用私有 `files/toolbox_debug.txt` 读（`run-as … cat files/toolbox_debug.txt`）。不要把旧的日志或中途键值当最终结果。后台进程可能被系统清理；真机长事务应让 App 保持前台，半事务由下次启动自动恢复，不能手工删 journal 掩盖问题。

## 三、只读画像与参考基线

先记录：`ro.product.manufacturer/brand/model`、`ro.build.version.release/sdk`、`ro.build.display.id`、`ro.vivo.os.version`；`dumpsys display` 的 `mActiveModeId`、`renderFrameRate`、模式 fps、`dumpsys SurfaceFlinger | grep peak-refresh-rate`；`service list` 是否有 `rms`；直写权限、Root/Shizuku 是否可用。

本仓库 V2463A / OriginOS 7 / `PD2463E_A_17.2.10.3.W10` 的初始参考（**只作对照，不作为别的设备默认值**）：

- `global.vivo_screen_refresh_rate_mode=120`；RMS 查询可读但保留 `fling|120`，投票不生效；AOSP preferred 命令查询成功但活动模式/峰值不变。
- `system.vts_game_para_adjust=0,3,3,3`；旧 `global.game_memc_request_touch_rate=0` 会被固件联动改写，须作为派生键纳入快照。
- 插帧 `system.gamecube_frame_interpolation_for_sr=0:-1:0:0:0`、旧 `gamecube_frame_interpolation` 为关闭默认；`secure.gamecube_super_resolution` 初始不存在（插帧开时由厂商/or Mio 写 `2:`）；`gamewatch_game_target_fps=-1`。
- `system.gamecube_hawkeye_effective=0`；Monster+ 初始 `secure.system_property_power_mode_type=5`、`system.game_plus_mode_key=0`、`secure/system.power_save_type=5`。

## 四、逐功能控制面

| 功能 | key / 值 | 适配要点 |
|---|---|---|
| 高刷模式 `refresh_lock` | `global.vivo_screen_refresh_rate_mode` 写目标整数字符串 | 只信实际 `Display.getRefreshRate()` 短窗采样；未到目标回滚原键。V2463A 60→120/恢复已验证，144 未达到；不同面板支持的档位不同，必要时按实测收紧 `supportedRefreshTargets`，别把自适应叫硬锁 |
| 游戏触控 `touch_boost` | `system.vts_game_para_adjust=0,5,5,5`，关闭恢复原元组 | 精确比较规范化元组，不接受任意非零；派生 `global.game_memc_request_touch_rate` 由厂商改写时也要恢复其启用前值 |
| 强开插帧 `frame_interpolation` | 独占九键：`_for_sr` 主键、`vivo_sr_status=2`、`xpq/vsr=1`、`nova_memc_status=1`、`vivo_fullscreen_flag=1`、`memc_main_switch_setting=1`、`gamewatch_game_target_fps=目标`、`gamecube_force_bypass_mode=0` | 先写外围后写主键；主值 `1:1::from:to`；档位 45→90 /60→120 /48→144。V2463A 仅 60→120 验证，144 被固件回退。旧派生 `system.gamecube_frame_interpolation` 也须快照恢复。不要只写旧单键 |
| 游戏超分 `super_resolution` | `secure.gamecube_super_resolution`：高清 `1:0`，极致 `2:0` | 与插帧默认 `2:` 共用，不能各写各的快照。显式超分拥有时优先；关超分若插帧仍开交还 `2:`，否则恢复共享键最初基线；两者都关只恢复一次。参数保持不等于画质目视生效 |
| 游戏视效 `visual_enhance` | `system.gamecube_hawkeye_effective=1` | 关闭恢复原值；不等于全局色彩模式 |
| Monster+ `monster_plus` | `secure.system_property_power_mode_type=5`、`system.game_plus_mode_key=1`、`secure/system.power_save_type=8` | 四键缺一不可；secure 要直写或 shell，system 要 Root/Shizuku；固件可能重置，不设无限守护；风险最高 |

命名空间决定通道：global/secure 可直写（`WRITE_SECURE_SETTINGS`）否则 shell；system 只能 Root/Shizuku。写入辅助器只接受规格表中的固定 key。高刷另有历史 RMS 协议代码，仅用于诊断/清理旧投票，不要因“Binder 调用成功”就恢复它为执行器。

## 五、如何为自己的设备修改

1. 在 `OriginSettings.kt` 增改 `ToolboxFeatureSpec`：列全 `keys/onValues/requiredKey/optionalKeys/derivedKeys`，先确认固件确实存在主键并读取当前格式。值必须来自固定表，继续拒绝任意输入。
2. 若键与其它功能共享，像 `SuperResolutionPolicy` 一样抽纯函数定义“拥有者→有效值”，不要让两个功能都写同一个键的独立快照。若新增派生键，加入 `derivedKeys` 并在关闭时验证也已恢复。
3. 在 `ToolboxController.kt` 接入 enable/disable/update、`reconcileDesired` 与 `reconcileTransactions`；先落 desired，再写系统；验证失败逆序回滚；关闭成功后清本轮快照但保留最初原值。跨版本改布局时提升 `SCHEMA_VERSION` 并写无损迁移，不重放旧功能。
4. 按固件实际归一化/回退改精确判定与 `keepApplied`；能确认的稳定值才显示“参数已保持”，回读失败要显示原因。更新 `ToolboxScreen.kt` 文案、`ToolboxDebugReceiver.kt` 调试动作，以及规格/仲裁/迁移 JVM 测试。
5. 安全边界：不同 ROM 可能更换格式、增加配套键、限制权限或由守护进程写回。先只读对比，再单功能小步试验；没有硬件/游戏条件的画质、帧率、调度收益只能写“参数已保持，游戏内待验证”。

## 六、验收清单与报告

每项记录：基线键值（含不存在）→ 开启后全部键精确回读 → 观察窗保持 → 改档/重进游戏 → 关闭恢复原键/原不存在 → 等守护周期及重启 App 不复活。高刷另记活动模式、实际渲染率；设预期临时目标时先确认原值可恢复。测试完还原偏好和系统键，卸载临时调试文件。

给用户的结论用表：机型/固件 × 功能 × 开启/保持/改档/关闭/守护（通过、固件拒绝、未验证），并列出未支持原因与执行的自动测试。任何未测项目写“未验证”，不要写“已适配”。

可直接交给另一个 AI 的提示词：

> 请阅读本仓库 `docs/AI适配指南.md`、相关调校源码和测试。我的手机是（厂商/型号/系统 build），已连接并授权（Shizuku/Root/无）。先只读探测并备份我的原设置，为本机逐项测试高刷模式、触控、插帧、超分、视效和 Monster+；只为实际验证能保持且能恢复的功能启用入口。修改代码时保持现有事务、快照、共享键仲裁和旧版迁移，不套用其它机型的固定结论。每项给出键值/实际显示证据、关闭恢复与守护结果，测试后还原我的设备，并运行单测、构建和 lint。
