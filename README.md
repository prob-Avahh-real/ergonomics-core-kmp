# Ergonomics Core KMP

人体工学共享核心库 — BLE 基础设施 + 坐姿模型 + 疲劳计算 + 纠正引擎

## 模块

```
ergonomics-core-kmp/shared/
├── model/
│   ├── Enums.kt          — PostureQuality, PostureState, FatigueLevel, BodyType
│   └── Entities.kt       — UserProfile, CorrectionGuidance, FatigueData, DailyStats
├── data/
│   ├── SessionStore.kt   — ISessionStore<T>, InMemoryStore<T> (通用环形缓冲区)
│   └── CoreHttpClient.kt — Ktor HTTP 客户端 (超时/重试/压缩)
├── engine/
│   ├── CoreFatigueCalculator.kt — IFatigueEngine + 实现 (参数化)
│   └── CoreCorrectEngine.kt     — ICorrectEngine + 实现 (骨盆+侧移+语音)
├── platform/
│   ├── BleAdapter.kt     — expect BLE (Kable；JVM 为无设备 actual)
│   └── PlatformInfo.kt   — expect 平台信息
├── ble/
│   ├── BleSessionMachine.kt — 显式会话状态机
│   └── FrameContract.kt     — TI CC254x / 通用 IMU 帧契约
└── ErgoConfig.kt         — 全局常量

androidMain/ — 有 Android SDK 时启用，Kable + Android Bluetooth
iosMain/     — macOS 上启用，Kable + CoreBluetooth
jvmMain/     — 主机测试与 composite 冒烟
```

## 依赖方

坐标 `com.ergonomics:kmp-ergo-core`。产品仓用 composite 引用，步骤在 [docs/MIGRATION.md](docs/MIGRATION.md)。`samples/consumer` 是最小 JVM 消费方。

- **lumiposture-kmp** — `BleAdapter`、`ISessionStore`、`IFatigueEngine`、68 字节坐姿帧
- **verdseat-kmp** — `BleAdapter`、`ISessionStore`、`ICorrectEngine`、`UserProfile`、28 字节压力帧
- **walkfree-kmp** — `BleAdapter`、按 id 的会话存储、12 字节 IMU 帧

## 构建

```bash
./gradlew :shared:jvmTest
./gradlew -p samples/consumer :app:compileKotlin
```

Android / iOS 目标在对应 SDK 存在时一并配置。主机测试不需要真机。
