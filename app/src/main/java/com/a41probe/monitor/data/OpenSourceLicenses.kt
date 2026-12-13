package com.a41probe.monitor.data

/**
 * 单个第三方组件条目：名称 / 许可 / 来源（仓库或 Maven 坐标 + 版本）。
 * 纯数据类，不依赖 Android，便于在 JVM 单测中直接校验。
 */
data class LicenseComponent(val name: String, val license: String, val source: String = "")

/**
 * v4.1.5 开源许可数据（设置 → 关于 → 开源许可）。
 *
 * 只做「汇总 + 全文位置」，不把 35KB 的 GPL 全文塞进 App：
 *  - 应用整体许可：GPL-3.0（自 v3.0 起，因界面体系搬运/改编自 BiliPai）；
 *  - 上游许可：MIT（v2.0 及更早）；
 *  - 第三方组件：见 [components]；
 *  - 完整文本：仓库根目录 LICENSE（GPL-3.0）、NOTICE（MIT 原文）、THIRD_PARTY_NOTICES.md（清单）。
 */
object OpenSourceLicenses {
    /** 应用名（与设置页/关于页一致） */
    const val APP_NAME = "Mio 澪"
    /** 当前应用整体许可 */
    const val APP_LICENSE = "GPL-3.0"
    /** 版权声明 */
    const val APP_COPYRIGHT = "Copyright (c) 2026 A41 Probe Authors"
    /** v2.0 及更早的上游许可（BiliPai 版权方另行声明） */
    const val UPSTREAM_LICENSE = "MIT"
    /** 项目主页 / 源码仓库 */
    const val PROJECT_URL = "https://github.com/lingyingaojue/mio-monitor"
    /** 完整许可文本的位置提示（App 内不内嵌全文） */
    const val TEXT_FILE_HINT =
        "完整 GPL-3.0 文本见仓库根目录 LICENSE；MIT 原文见 NOTICE；第三方清单见 THIRD_PARTY_NOTICES.md。"
    /** 第三方组件清单（顺序即界面展示顺序） */
    val components: List<LicenseComponent> = listOf(
        LicenseComponent("BiliPai 设计系统", "GPL-3.0", "jay3-yy/BiliPai"),
        LicenseComponent("Miuix", "Apache-2.0", "top.yukonga.miuix.kmp 0.9.4"),
        LicenseComponent("mochi-compose", "Apache-2.0", "feice11/mochi-compose 0.3.0"),
        LicenseComponent("Haze", "Apache-2.0", "chrisbanes/haze 2.0.1"),
        LicenseComponent("PrismalAGSL", "MIT", "styropyr0/PrismalAGSL v1.0.6"),
        LicenseComponent("Compose / AndroidX", "Apache-2.0", "androidx.compose / androidx.*"),
        LicenseComponent("Kotlin / kotlinx", "Apache-2.0", "org.jetbrains.kotlinx"),
        LicenseComponent("Shizuku", "Apache-2.0", "RikkaApps/Shizuku 12.2.0"),
    )
}
