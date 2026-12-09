package com.ergonomics

/// Ergonomics Core 全局常量
object ErgoConfig {
    const val DEFAULT_SAMPLE_INTERVAL_S = 2.0
    const val DEFAULT_HISTORY_MAX = 70000
    const val DEFAULT_OPTIMAL_TILT_DEG = 10.0

    object Fatigue {
        const val COMFORTABLE_MAX = 25.0
        const val MILD_MAX = 50.0
        const val MODERATE_MAX = 75.0
    }

    object Correction {
        const val MAX_PELVIC_DEG = 15.0
        const val MAX_LATERAL_CM = 3.0
        const val LATERAL_IMBALANCE_THRESHOLD = 0.15
    }

    object Heater {
        const val MIN_TEMP_C = 35
        const val MAX_TEMP_C = 45
    }

    /// TI CC254x 自定义 GATT（腰托 / 坐垫共用 FFE0 服务）与通用 IMU 通知。
    object Ble {
        const val TI_CC254X_SERVICE = "0000ffe0-0000-1000-8000-00805f9b34fb"
        const val TI_CC254X_WRITE = "0000ffe1-0000-1000-8000-00805f9b34fb"
        const val TI_CC254X_NOTIFY_SERVICE = "0000ffe2-0000-1000-8000-00805f9b34fb"
        const val TI_CC254X_NOTIFY = "0000ffe3-0000-1000-8000-00805f9b34fb"
        const val IMU_SERVICE = "0000180a-0000-1000-8000-00805f9b34fb"
        const val IMU_NOTIFY = "00002a58-0000-1000-8000-00805f9b34fb"
        const val MAX_RECONNECT_ATTEMPTS = 3
        const val IMU_ACCEL_SCALE = 9.81 / 1000.0
        const val IMU_GYRO_SCALE = 1.0 / 1000.0
    }
}
