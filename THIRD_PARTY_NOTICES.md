# 第三方开源声明（THIRD_PARTY_NOTICES）

Mio 4.0 使用了以下第三方开源组件。完整许可文本可通过列出的坐标/仓库获取。

## 设计系统

| 组件 | 版本/来源 | 许可 | 说明 |
|---|---|---|---|
| Mochi Compose | [feice11/mochi-compose](https://github.com/feice11/mochi-compose) v0.3.0 | Apache-2.0 | iOS 式 Compose 组件、G2 连续曲率圆角与 AGSL 液态玻璃；通过 Maven Central 作为二进制依赖使用 |
| Mochi Icons | [feice11/mochi-compose](https://github.com/feice11/mochi-compose) v0.3.0 | Apache-2.0 | Ionicons 图标集（Mochi 可选模块） |

## 二进制依赖

| 组件 | 坐标 | 许可 |
|---|---|---|
| Capsule | `io.github.kyant0:capsule:2.1.3`（Mochi 传递依赖） | Apache-2.0 |
| AndroidLiquidGlass / Backdrop | `io.github.kyant0:backdrop:1.0.6`（Mochi 传递依赖） | Apache-2.0 |
| material-color-utilities | `com.materialkolor:material-color-utilities:4.1.1`（Mochi 传递依赖） | Apache-2.0 |
| kotlinx-collections-immutable | `org.jetbrains.kotlinx:kotlinx-collections-immutable:0.5.2` | Apache-2.0 |
| Jetpack Compose（UI / Foundation / Material3 / Animation） | `androidx.compose.*`（Compose BOM beta 2026.09.00；material3 1.5.0-alpha29） | Apache-2.0 |
| AndroidX Activity / Lifecycle / Core / Annotation | `androidx.*` | Apache-2.0 |
| AndroidX Material Icons Extended | `androidx.compose.material:material-icons-extended` | Apache-2.0 |
| Kotlin / kotlinx.coroutines | `org.jetbrains.kotlin*`、`org.jetbrains.kotlinx:kotlinx-coroutines-android` | Apache-2.0 |
| Shizuku API / Provider | `dev.rikka.shizuku:api:12.2.0`、`dev.rikka.shizuku:provider:12.2.0` | Apache-2.0 |

## 素材

- 角色「澪」及特殊预设的立绘、表情图片版权归各原作者所有，
  不随本仓库分发；仅在本地放入同名资源时由应用加载。
