package com.ergonomics.ble

import com.ergonomics.ErgoConfig

/// 帧来自 TI CC254x 自定义 GATT，或一条与芯片无关的 6 轴 IMU 通知。
enum class SensorFamily {
    TI_CC254X,
    GENERIC_IMU
}

/**
 * 通知字节进入业务模型之前的门闩：长度必须正好是 [frameSize]，
 * [xorChecksum] 为真时末尾多一个字节，等于前面所有字节的异或。
 */
data class FrameProfile(
    val id: String,
    val family: SensorFamily,
    val frameSize: Int,
    val serviceUuid: String,
    val notifyUuid: String,
    val writeUuid: String? = null,
    val xorChecksum: Boolean = false
)

data class PressureCell(val row: Int, val col: Int, val value: Double)

data class LumiPostureFrame(
    val timestampMs: Long,
    val cells: List<PressureCell>,
    val tiltDeg: Double,
    val rollDeg: Double,
    val temperatureC: Double,
    val sittingDurationSeconds: Int
)

data class VerdPressureFrame(
    val timestampMs: Long,
    val cells: List<PressureCell>,
    val temperatureC: Double,
    val batteryPercent: Int,
    val sequence: Int
)

data class ImuSample(
    val timestampMs: Long,
    val accelX: Double,
    val accelY: Double,
    val accelZ: Double,
    val gyroX: Double,
    val gyroY: Double,
    val gyroZ: Double
)

sealed interface FrameParseResult<out T> {
    data class Ok<T>(val value: T, val profileId: String) : FrameParseResult<T>
    data class Incomplete(val expected: Int, val actual: Int) : FrameParseResult<Nothing>
    data class Rejected(val reason: String) : FrameParseResult<Nothing>
}

object FrameProfiles {
    val lumiPosture = FrameProfile(
        id = "ti-cc254x.lumi.posture.v1",
        family = SensorFamily.TI_CC254X,
        frameSize = 68,
        serviceUuid = ErgoConfig.Ble.TI_CC254X_NOTIFY_SERVICE,
        notifyUuid = ErgoConfig.Ble.TI_CC254X_NOTIFY,
        writeUuid = ErgoConfig.Ble.TI_CC254X_WRITE
    )
    val verdPressure = FrameProfile(
        id = "ti-cc254x.verd.pressure.v1",
        family = SensorFamily.TI_CC254X,
        frameSize = 28,
        serviceUuid = ErgoConfig.Ble.TI_CC254X_NOTIFY_SERVICE,
        notifyUuid = ErgoConfig.Ble.TI_CC254X_NOTIFY,
        writeUuid = ErgoConfig.Ble.TI_CC254X_WRITE
    )
    val genericImu = FrameProfile(
        id = "generic-imu.i16le.v1",
        family = SensorFamily.GENERIC_IMU,
        frameSize = 12,
        serviceUuid = ErgoConfig.Ble.IMU_SERVICE,
        notifyUuid = ErgoConfig.Ble.IMU_NOTIFY
    )
}

/**
 * 主机上就能跑的帧解析器。它不打开蓝牙，只吃通知字节。
 * 用 [FrameProfiles] 里的预设站在 TI CC254x 或通用 IMU 前面。
 */
class FrameParser(val profile: FrameProfile) {
    fun parsePayload(bytes: ByteArray): FrameParseResult<ByteArray> {
        val expected = if (profile.xorChecksum) profile.frameSize + 1 else profile.frameSize
        if (bytes.size < expected) {
            return FrameParseResult.Incomplete(expected, bytes.size)
        }
        if (bytes.size > expected) {
            return FrameParseResult.Rejected("trailing bytes: expected $expected, got ${bytes.size}")
        }
        val payload = if (profile.xorChecksum) {
            val body = bytes.copyOf(profile.frameSize)
            val actual = bytes[profile.frameSize].toInt() and 0xFF
            if (xorOf(body) != actual) {
                return FrameParseResult.Rejected("xor checksum mismatch")
            }
            body
        } else {
            bytes.copyOf()
        }
        return FrameParseResult.Ok(payload, profile.id)
    }

    fun parseLumiPosture(bytes: ByteArray, timestampMs: Long): FrameParseResult<LumiPostureFrame> {
        if (profile.id != FrameProfiles.lumiPosture.id) {
            return FrameParseResult.Rejected("profile ${FrameProfiles.lumiPosture.id} required")
        }
        return parsePayload(bytes).flatMap { payload ->
            FrameParseResult.Ok(decodeLumi(payload, timestampMs), profile.id)
        }
    }

    fun parseVerdPressure(bytes: ByteArray, timestampMs: Long): FrameParseResult<VerdPressureFrame> {
        if (profile.id != FrameProfiles.verdPressure.id) {
            return FrameParseResult.Rejected("profile ${FrameProfiles.verdPressure.id} required")
        }
        return parsePayload(bytes).flatMap { payload ->
            FrameParseResult.Ok(decodeVerd(payload, timestampMs), profile.id)
        }
    }

    fun parseGenericImu(
        bytes: ByteArray,
        timestampMs: Long,
        accelScale: Double = ErgoConfig.Ble.IMU_ACCEL_SCALE,
        gyroScale: Double = ErgoConfig.Ble.IMU_GYRO_SCALE
    ): FrameParseResult<ImuSample> {
        if (profile.id != FrameProfiles.genericImu.id) {
            return FrameParseResult.Rejected("profile ${FrameProfiles.genericImu.id} required")
        }
        return parsePayload(bytes).flatMap { payload ->
            FrameParseResult.Ok(decodeImu(payload, timestampMs, accelScale, gyroScale), profile.id)
        }
    }

    private fun decodeLumi(payload: ByteArray, timestampMs: Long): LumiPostureFrame {
        val cells = List(64) { index ->
            val raw = payload[index].toInt() and 0xFF
            PressureCell(row = index / 8, col = index % 8, value = raw / 255.0)
        }
        val tilt = (payload[64].toInt() and 0xFF) - 90.0
        val roll = (payload[65].toInt() and 0xFF) - 90.0
        val temperature = (payload[66].toInt() and 0xFF) * 0.5 + 10.0
        val sittingSeconds = (payload[67].toInt() and 0xFF) * 60
        return LumiPostureFrame(timestampMs, cells, tilt, roll, temperature, sittingSeconds)
    }

    private fun decodeVerd(payload: ByteArray, timestampMs: Long): VerdPressureFrame {
        val cells = List(12) { index ->
            val raw = u16be(payload, index * 2)
            PressureCell(
                row = index / 3,
                col = index % 3,
                value = (raw / 4095.0).coerceIn(0.0, 1.0)
            )
        }
        return VerdPressureFrame(
            timestampMs = timestampMs,
            cells = cells,
            temperatureC = u16be(payload, 24) * 0.01,
            batteryPercent = payload[26].toInt() and 0xFF,
            sequence = payload[27].toInt() and 0xFF
        )
    }

    private fun decodeImu(
        payload: ByteArray,
        timestampMs: Long,
        accelScale: Double,
        gyroScale: Double
    ): ImuSample = ImuSample(
        timestampMs = timestampMs,
        accelX = i16le(payload, 0) * accelScale,
        accelY = i16le(payload, 2) * accelScale,
        accelZ = i16le(payload, 4) * accelScale,
        gyroX = i16le(payload, 6) * gyroScale,
        gyroY = i16le(payload, 8) * gyroScale,
        gyroZ = i16le(payload, 10) * gyroScale
    )
}

private fun <T, R> FrameParseResult<T>.flatMap(
    block: (T) -> FrameParseResult<R>
): FrameParseResult<R> = when (this) {
    is FrameParseResult.Ok -> block(value)
    is FrameParseResult.Incomplete -> this
    is FrameParseResult.Rejected -> this
}

private fun xorOf(body: ByteArray): Int =
    body.fold(0) { acc, byte -> acc xor (byte.toInt() and 0xFF) } and 0xFF

private fun u16be(bytes: ByteArray, offset: Int): Int {
    val hi = bytes[offset].toInt() and 0xFF
    val lo = bytes[offset + 1].toInt() and 0xFF
    return (hi shl 8) or lo
}

private fun i16le(bytes: ByteArray, offset: Int): Int {
    val lo = bytes[offset].toInt() and 0xFF
    val hi = bytes[offset + 1].toInt() and 0xFF
    val value = (hi shl 8) or lo
    return if (value >= 0x8000) value - 0x10000 else value
}
