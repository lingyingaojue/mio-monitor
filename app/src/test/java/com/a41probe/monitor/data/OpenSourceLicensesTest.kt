package com.a41probe.monitor.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** v4.1.5 开源许可数据单测：许可口径、项目地址、第三方清单完整性与取值合法性。 */
class OpenSourceLicensesTest {

    /** 许可值白名单（不引第三方依赖，保持纯 JVM） */
    private val allowedLicenses = listOf("GPL-3.0", "Apache-2.0", "MIT")

    @Test
    fun appIsGplUpstreamIsMit() {
        assertEquals("GPL-3.0", OpenSourceLicenses.APP_LICENSE)
        assertEquals("MIT", OpenSourceLicenses.UPSTREAM_LICENSE)
    }

    @Test
    fun projectUrlPointsToRepo() {
        assertEquals("https://github.com/lingyingaojue/mio-monitor", OpenSourceLicenses.PROJECT_URL)
    }

    @Test
    fun componentsAtLeastEightWithNameAndLicense() {
        assertTrue(OpenSourceLicenses.components.size >= 8)
        for (c in OpenSourceLicenses.components) {
            assertTrue("空名称: $c", c.name.isNotBlank())
            assertTrue("空许可: $c", c.license.isNotBlank())
        }
    }

    @Test
    fun mochiComposeUsesApache() {
        val mochi = OpenSourceLicenses.components.firstOrNull { it.name == "mochi-compose" }
        assertTrue("缺少 mochi-compose", mochi != null)
        assertEquals("Apache-2.0", mochi!!.license)
    }

    @Test
    fun biliPaiIsGplAndPrismalIsMit() {
        val bilipai = OpenSourceLicenses.components.firstOrNull { it.name.startsWith("BiliPai") }
        assertTrue("缺少 BiliPai", bilipai != null)
        assertEquals("GPL-3.0", bilipai!!.license)

        val prismal = OpenSourceLicenses.components.firstOrNull { it.name == "PrismalAGSL" }
        assertTrue("缺少 PrismalAGSL", prismal != null)
        assertEquals("MIT", prismal!!.license)
    }

    @Test
    fun licensesAreWhitelistedAndNamesUnique() {
        for (c in OpenSourceLicenses.components) {
            assertTrue("未登记的许可值: ${c.name} → ${c.license}", c.license in allowedLicenses)
        }
        val names = OpenSourceLicenses.components.map { it.name }
        assertEquals("组件名称重复: $names", names.size, names.toSet().size)
    }

    @Test
    fun textHintAndCopyrightArePresent() {
        assertTrue(OpenSourceLicenses.APP_NAME.isNotBlank())
        assertTrue(OpenSourceLicenses.APP_COPYRIGHT.startsWith("Copyright"))
        assertTrue(OpenSourceLicenses.TEXT_FILE_HINT.contains("LICENSE"))
        assertTrue(OpenSourceLicenses.TEXT_FILE_HINT.contains("THIRD_PARTY_NOTICES.md"))
    }
}
