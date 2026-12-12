package com.a41probe.monitor.ui.mochi

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.a41probe.monitor.ui.theme.Ink

/* ============================================================
 * 顶栏权限弹出层（v4.1.3）
 *
 * 内容从原 MainActivity 的 PrivGuideSheet 原样迁入（文案一个字没改），
 * 只把外层从「Miuix 玻璃底部弹层」换成 mochi 弹出层面板：
 *  - 三档说明：免提权 / Shizuku / 仅 Root（tag 仍是 — / S / R）
 *  - 底注：卡片上 S / R 标记的含义
 *  - 当前状态一句 + 「前往设置」按钮（点了等于调 onStatusClick 并收起面板）
 * ============================================================ */

/** 权限弹出层面板内容。 */
@Composable
fun PrivPopoverPanel(
    statusText: String,
    onGoSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
        Text("权限", color = Ink.tx2, fontSize = 12.sp, letterSpacing = 1.sp)
        Spacer(Modifier.height(4.dp))
        Text(
            "澪来解释三档权限",
            color = Ink.tx,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(14.dp))
        PrivTierRow("—", "免提权", "电量 · CPU 频率 · 传感器等基础参数")
        Spacer(Modifier.height(10.dp))
        PrivTierRow("S", "Shizuku", "温度热区 · 负载 · GPU 温度（无 Root 时的替代档）")
        Spacer(Modifier.height(10.dp))
        PrivTierRow("R", "仅 Root", "GPU 频率 · cpu0 上限 · 含 Shizuku 全部能力")
        Spacer(Modifier.height(12.dp))
        Text(
            "卡片上的 S / R 标记表示该项需要的提权档位；未授权时对应数值置灰。",
            color = Ink.off,
            fontSize = 11.5.sp,
            lineHeight = 17.sp,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "当前：$statusText",
            color = Ink.tx,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(14.dp))
        MioMochiButton(onClick = onGoSettings) {
            Text(
                "前往设置",
                color = Ink.onAccent,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

/** 一档权限：左侧档位标记（— / S / R）+ 名称 + 说明。 */
@Composable
private fun PrivTierRow(tag: String, name: String, desc: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(width = 22.dp, height = 22.dp)
                .background(Ink.accentSoft, RoundedCornerShape(6.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                tag,
                color = Ink.accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(name, color = Ink.tx, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(desc, color = Ink.tx2, fontSize = 11.sp, lineHeight = 15.sp)
        }
    }
}
