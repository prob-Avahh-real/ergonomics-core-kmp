# 从产品仓迁到 kmp-ergo-core

`MigrationGuide.kt` 只是一段不会执行的注释。这份文档替代它。腰托、坐垫、步态三个应用仍各自发版；它们通过 Gradle composite 依赖本库，而不是再复制一份 BLE 适配器、会话存储和连接状态。

模块坐标是 `com.ergonomics:kmp-ergo-core`，版本写在根目录 `gradle.properties` 的 `ergo.version`（当前 1.1.0）。Gradle 工程路径仍是 `:shared`。

## 下游工程怎么引用

把本仓库放在产品仓旁边，例如 `../ergonomics-core-kmp`。产品仓的 `settings.gradle.kts`：

```kotlin
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
    includeBuild("../ergonomics-core-kmp/build-logic")
}

includeBuild("../ergonomics-core-kmp") {
    dependencySubstitution {
        substitute(module("com.ergonomics:kmp-ergo-core")).using(project(":shared"))
    }
}
```

`includeBuild("../ergonomics-core-kmp/build-logic")` 用来解析约定插件 `com.ergonomics.kmp-library`。只消费库、不应用插件时，可以只保留第二个 `includeBuild`。

产品模块依赖：

```kotlin
kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation("com.ergonomics:kmp-ergo-core:1.1.0")
        }
    }
}
```

版本号会被 composite 替换掉，写在这里是为了让坐标完整。版本目录里对应的一行已经放在本仓库的 `gradle/libs.versions.toml`：

```toml
[versions]
ergo = "1.1.0"

[libraries]
kmp-ergo-core = { module = "com.ergonomics:kmp-ergo-core", version.ref = "ergo" }
```

约定插件 `com.ergonomics.kmp-library` 把 `group` 设为 `com.ergonomics`，把 `version` 设为 `ergo.version`，并把发布用的 artifact id 放在 `kmpErgo.artifactId`（默认 `kmp-ergo-core`）。需要装到本机仓库时，在本仓库执行：

```bash
./gradlew :shared:publishToMavenLocal
```

Android 目标只在本机找得到 Android SDK 时启用，iOS 目标只在 macOS 上启用。没有这两端时，JVM 目标仍然可以编译和跑测试。`samples/consumer` 是一个只依赖 composite 的 JVM 冒烟工程。

## 删掉产品仓里的副本

| 产品仓里的类型 | 改为 |
| --- | --- |
| `BleAdapter` / `ScanResult`（三份 expect/actual） | `com.ergonomics.platform.BleAdapter` |
| `ISessionStore`、`InMemorySessionStore` | `com.ergonomics.data.ISessionStore`、`InMemorySessionStore` |
| 腰托 `DeviceConnectionState`、坐垫 `connected: Boolean` | `com.ergonomics.ble.BleSessionState`，由 `BleSessionMachine` 驱动 |
| 腰托 `PostureFrameParser` | `FrameParser(FrameProfiles.lumiPosture).parseLumiPosture` |
| 坐垫 `PressureFrameParser` | `FrameParser(FrameProfiles.verdPressure).parseVerdPressure` |
| 步态 `parseSensorBytes`（12 字节 int16 LE） | `FrameParser(FrameProfiles.genericImu).parseGenericImu` |
| 重复的 `FatigueLevel`、`PostureQuality`、`BodyType`、`UserProfile` | `com.ergonomics.model` |

`BodyType.OBESE` 的 `loadMultiplier` 是 1.4，对应坐垫工程的 `discLoadMultiplier`。`PostureState.SCOLIOTIC` 是坐垫工程那一档侧弯；核心里原来的 `KYPHOTIC` 仍然保留。`FatigueLevel` 的界面色值留在产品 UI，不放进核心。

存储接口同时覆盖两种旧形状。环形采样继续用 `add` / `recent` / `today`。步态那种按 id 保存的会话用 `save` / `loadAll` / `delete`，构造时传入 `idOf`。`schemaVersion` 目前是 1。

## BLE 会话

不要再用「正在连接」「已连接」几个布尔值拼状态。平台适配器只报事实，会话机只收这些事件：

`StartScan`、`Advertisement`、`Connect`、`TransportUp`、`LinkLost`、`Disconnect`、`TransportDown`、`Retry`、`Fail`。

`Ready` 上的 `LinkLost` 进入 `Reconnecting`。默认允许 3 次（`ErgoConfig.Ble.MAX_RECONNECT_ATTEMPTS`），再丢失一次进入 `Failed`。`Fail` 是硬错误，不走重试预算。`Disconnect` 要等 `TransportDown` 才回到 `Idle`。

机器本身不调用 Kable，单元测试在 JVM 上直接喂事件。

## 帧契约

`FrameParser` 先检查长度。配置了 `xorChecksum` 时，最后一字节必须等于前面字节的异或，否则 `Rejected`。长度不够是 `Incomplete`，多出来的字节是 `Rejected`，避免把 68 字节坐姿帧当成 12 字节 IMU 解掉。

三条预设：

| profile id | 家族 | 长度 | 通知 UUID |
| --- | --- | --- | --- |
| `ti-cc254x.lumi.posture.v1` | TI CC254x | 68 | `0000ffe3-…`（64 点压力 + 倾角/滚转/温度/坐姿分钟） |
| `ti-cc254x.verd.pressure.v1` | TI CC254x | 28 | `0000ffe3-…`（12×uint16 BE + 温度 + 电量 + 序号） |
| `generic-imu.i16le.v1` | 通用 IMU | 12 | `00002a58-…`（加速度与角速度，int16 LE，毫 g / 毫弧度每秒） |

按摩指令、椎间盘负荷、步态检测仍留在各自的产品仓。本库只提供它们共用的连接会话和帧解码。

## 在本仓库验证

```bash
./gradlew :shared:jvmTest
./gradlew -p samples/consumer :app:compileKotlin
```

`jvmTest` 跑 common 测试，不需要手环、坐垫或 Android SDK。
