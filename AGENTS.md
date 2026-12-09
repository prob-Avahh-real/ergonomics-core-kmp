# ergonomics-core-kmp

Ergonomics Core KMP 人体工学共享核心库 — BLE 基础设施 + 坐姿模型 + 疲劳计算 + 纠正引擎 模块 ergonomics-core-kmp/shared/ ├── model/ │ ├── Enums.kt — PostureQuality, PostureState, FatigueLevel, ConnectionState, BodyType │ └── Entities.kt — UserProfile, CorrectionGuidance, FatigueData, DailyStats

## 用途与 Target 判定

Kotlin Multiplatform 共享核心库

- 移动端：不适用（KMP 共享核心库，由宿主 App 产出 APK/IPA）
- 智能硬件：需要

## 目标平台

| 平台 | 方式 | 产出 |
|------|------|------|
| 移动端 | 不适用（共享库） | KMP Framework / AAR |
| 手表 / 戒指 / 传感器 | 需要 | BLE 适配器与坐姿传感器协议 |

## 命令

```bash
./gradlew :shared:jvmTest
./gradlew -p samples/consumer :app:compileKotlin
```

## 状态

Wave 1 共享内核（`com.ergonomics:kmp-ergo-core`）。下游 `lumiposture-kmp`、`verdseat-kmp`、`walkfree-kmp` 仍是独立仓库，接入方式见 `docs/MIGRATION.md`。

## 助手约束

- Loop：先定可验证 Done 与停止条件；每切片过验证环；失败回灌；详见 docs/LOOP_ENGINEERING.md
- Harness：遵循根 AGENTS「Harness Engineering」；Guide=本文件，Sensor=测试/CI；同类失误二次须沉淀规则或测试（棘轮）。详见 docs/HARNESS_ENGINEERING.md
- 遵循仓库根 `/Users/skat/AGENTS.md` 与本文件的用途判定
- 可选 Target 可搁置；不适用形态不要硬加
- 改动聚焦；公共逻辑抽离复用
