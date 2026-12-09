# CHANGELOG

## v1.1.0 — 2026-12-09

### Wave 1 shared kernel
- Gradle composite：`:shared` 以 `com.ergonomics:kmp-ergo-core` 发布，约定插件 `com.ergonomics.kmp-library`，版本目录增加 `kmp-ergo-core`
- 去掉占位 `MigrationGuide.kt`，迁移说明改到 `docs/MIGRATION.md`
- 连接状态收成 `BleSessionMachine`；`PostureState.SCOLIOTIC` 与 `BodyType.OBESE` 并入共享枚举
- `ISessionStore` 同时提供环形缓冲和按 id 删除；`InMemorySessionStore` 是 `InMemoryStore` 的别名
- TI CC254x（腰托 68 字节、坐垫 28 字节）与通用 IMU（12 字节）共用 `FrameParser`
- JVM 目标跑主机测试；Android / iOS 目标在对应 SDK 存在时启用
- CI 改为 `:shared:jvmTest` 加 `samples/consumer` 复合构建冒烟
- 侧向纠正用 `ErgoConfig.Correction.LATERAL_IMBALANCE_THRESHOLD`（15%）判断，左右对称
- 累积疲劳按乘积封顶 200，而不是只封顶时长系数

## v1.0.0 — 2026-06-07

### Initial release
- 工程扫描: 22 文件
- BleAdapter expect/actual (Android Kable + iOS CoreBluetooth)
- ISessionStore<T> + InMemoryStore<T> (Mutex 线程安全)
- IFatigueEngine + CoreFatigueCalculator (参数化)
- ICorrectEngine + CoreCorrectEngine
- CoreHttpClient (Ktor, 超时/重试/压缩)
- 共享模型: PostureQuality, PostureState, FatigueLevel, BodyType, UserProfile, CorrectionGuidance, FatigueData, DailyStats
- 测试: 4 类 24 用例
- CI/CD: build + test
