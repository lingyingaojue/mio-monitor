// Mio 4.0：AGP 9 / Kotlin 2.4 / Compose 1.12 工具链，
// 以消费 Maven Central 上的 mochi-compose（Apache-2.0，Kotlin 2.3+ 兼容）。
// R8 与 AGP 分开固定，便于更新优化器而不动 AGP 系列。
buildscript {
    repositories {
        google()
        mavenCentral()
    }
    dependencies {
        classpath("com.android.tools:r8:9.5.28")
    }
}

plugins {
    id("com.android.application") version "9.3.2" apply false
    id("com.android.library") version "9.3.2" apply false
    // AGP 9+ 内置 Kotlin，无需 org.jetbrains.kotlin.android
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.0" apply false
}
