package com.a41probe.monitor.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.a41probe.monitor.data.OpenSourceLicenses
import com.a41probe.monitor.ui.components.MioCard
import com.a41probe.monitor.ui.components.MioInfoRow
import com.a41probe.monitor.ui.components.MioPageHeader
import com.a41probe.monitor.ui.components.MioPageScaffold
import com.a41probe.monitor.ui.components.MioSectionHeader
import com.a41probe.monitor.ui.components.ScrollAware
import com.a41probe.monitor.ui.glass.LocalMioChromeInsets
import com.a41probe.monitor.ui.theme.Ink

/**
 * 开源许可页（v4.1.5）：设置 → 关于 → 开源许可。
 *
 * 只做汇总与全文位置提示，不内嵌 GPL 全文；返回条由 MainActivity 壳层提供，页面内不再加返回按钮。
 */
@Composable
fun LicenseScreen() {
    val listState = rememberLazyListState()

    MioPageScaffold {
        val chrome = LocalMioChromeInsets.current
        ScrollAware(listState) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp, end = 16.dp,
                    top = 2.dp + chrome.top,
                    bottom = 20.dp + chrome.bottom,
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    MioPageHeader(
                        "开源许可",
                        "GPL-3.0 · 上游 MIT · 第三方组件与素材",
                    )
                }
                item { MioSectionHeader("本应用") }
                item {
                    MioCard {
                        MioInfoRow(OpenSourceLicenses.APP_NAME, OpenSourceLicenses.APP_LICENSE, mono = false)
                        MioInfoRow("v2.0 及更早", OpenSourceLicenses.UPSTREAM_LICENSE, mono = false)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            OpenSourceLicenses.APP_COPYRIGHT,
                            color = Ink.tx2, fontSize = 12.sp, lineHeight = 17.sp,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "界面体系搬运/改编自 BiliPai（GPL-3.0），因此自 v3.0 起整体以 GPL-3.0 分发；" +
                                "v3.0 之前为 MIT。",
                            color = Ink.tx2, fontSize = 12.sp, lineHeight = 17.sp,
                        )
                    }
                }
                item { MioSectionHeader("第三方组件") }
                item {
                    MioCard {
                        OpenSourceLicenses.components.forEach {
                            MioInfoRow(it.name, it.license, mono = false)
                        }
                    }
                }
                item { MioSectionHeader("素材") }
                item {
                    MioCard {
                        Text(
                            "角色「澪」及特殊预设的立绘、表情图片版权归各原作者所有，不随本仓库分发；" +
                                "仅在本地放入同名资源时由应用加载。",
                            color = Ink.tx2, fontSize = 12.sp, lineHeight = 17.sp,
                        )
                    }
                }
                item { MioSectionHeader("完整许可文本") }
                item {
                    MioCard {
                        Text(
                            OpenSourceLicenses.TEXT_FILE_HINT,
                            color = Ink.tx2, fontSize = 12.sp, lineHeight = 17.sp,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            OpenSourceLicenses.PROJECT_URL,
                            color = Ink.tx2, fontSize = 12.sp, lineHeight = 17.sp,
                        )
                    }
                }
            }
        }
    }
}
