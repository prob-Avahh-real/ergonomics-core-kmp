package com.ergonomics.ble

import com.ergonomics.ErgoConfig
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class FrameContractTest {
    @Test
    fun `short cc254x frame asks for the rest of the bytes`() {
        val parser = FrameParser(FrameProfiles.lumiPosture)
        val result = parser.parseLumiPosture(ByteArray(67), 1L)
        val incomplete = assertIs<FrameParseResult.Incomplete>(result)
        assertEquals(68, incomplete.expected)
        assertEquals(67, incomplete.actual)
    }

    @Test
    fun `lumi posture frame decodes pressure tilt and temperature`() {
        val bytes = ByteArray(68)
        bytes[0] = 0xFF.toByte()
        bytes[64] = 100
        bytes[65] = 80
        bytes[66] = 54
        bytes[67] = 2
        val parsed = FrameParser(FrameProfiles.lumiPosture).parseLumiPosture(bytes, 50L)
        val frame = assertIs<FrameParseResult.Ok<LumiPostureFrame>>(parsed).value
        assertEquals(50L, frame.timestampMs)
        assertEquals(64, frame.cells.size)
        assertEquals(1.0, frame.cells[0].value)
        assertEquals(1, frame.cells[9].row)
        assertEquals(1, frame.cells[9].col)
        assertEquals(10.0, frame.tiltDeg)
        assertEquals(-10.0, frame.rollDeg)
        assertEquals(37.0, frame.temperatureC)
        assertEquals(120, frame.sittingDurationSeconds)
    }

    @Test
    fun `verd pressure frame decodes twelve bit cells`() {
        val bytes = ByteArray(28)
        bytes[0] = 0x0F
        bytes[1] = 0xFF.toByte()
        bytes[24] = 0x0E
        bytes[25] = 0x74
        bytes[26] = 80
        bytes[27] = 7
        val parsed = FrameParser(FrameProfiles.verdPressure).parseVerdPressure(bytes, 9L)
        val frame = assertIs<FrameParseResult.Ok<VerdPressureFrame>>(parsed).value
        assertEquals(1.0, frame.cells[0].value)
        assertEquals(0, frame.cells[0].row)
        assertEquals(0, frame.cells[0].col)
        assertEquals(3, frame.cells[11].row)
        assertEquals(2, frame.cells[11].col)
        assertEquals(37.0, frame.temperatureC, 1e-9)
        assertEquals(80, frame.batteryPercent)
        assertEquals(7, frame.sequence)
    }

    @Test
    fun `generic imu frame matches the gait golden vector`() {
        val bytes = byteArrayOf(
            0xD2.toByte(), 0x04, 0x00, 0x00, 0x00, 0x00,
            0x64, 0x00, 0xC8.toByte(), 0x00, (256 - 50).toByte(), 0xFF.toByte()
        )
        val parsed = FrameParser(FrameProfiles.genericImu).parseGenericImu(bytes, 1000L)
        val sample = assertIs<FrameParseResult.Ok<ImuSample>>(parsed).value
        assertEquals(1000L, sample.timestampMs)
        assertEquals(1234.0 * ErgoConfig.Ble.IMU_ACCEL_SCALE, sample.accelX, 1e-9)
        assertEquals(0.0, sample.accelY, 1e-12)
        assertEquals(0.0, sample.accelZ, 1e-12)
        assertEquals(100.0 * ErgoConfig.Ble.IMU_GYRO_SCALE, sample.gyroX, 1e-12)
        assertEquals(200.0 * ErgoConfig.Ble.IMU_GYRO_SCALE, sample.gyroY, 1e-12)
        assertEquals(-50.0 * ErgoConfig.Ble.IMU_GYRO_SCALE, sample.gyroZ, 1e-12)
    }

    @Test
    fun `imu parser rejects a cc254x sized buffer`() {
        val result = FrameParser(FrameProfiles.genericImu).parseGenericImu(ByteArray(68), 0L)
        val rejected = assertIs<FrameParseResult.Rejected>(result)
        assertTrue(rejected.reason.contains("trailing"))
    }

    @Test
    fun `lumi parser refuses an imu profile`() {
        val result = FrameParser(FrameProfiles.genericImu).parseLumiPosture(ByteArray(68), 0L)
        assertIs<FrameParseResult.Rejected>(result)
    }

    @Test
    fun `xor checksum rejects a flipped tail`() {
        val profile = FrameProfile(
            id = "test.xor",
            family = SensorFamily.TI_CC254X,
            frameSize = 4,
            serviceUuid = ErgoConfig.Ble.TI_CC254X_SERVICE,
            notifyUuid = ErgoConfig.Ble.TI_CC254X_NOTIFY,
            xorChecksum = true
        )
        val body = byteArrayOf(0x01, 0x02, 0x03, 0x04)
        val xor = body.fold(0) { acc, byte -> acc xor (byte.toInt() and 0xFF) } and 0xFF
        val good = FrameParser(profile).parsePayload(body + xor.toByte())
        assertIs<FrameParseResult.Ok<ByteArray>>(good)
        val bad = FrameParser(profile).parsePayload(body + (xor xor 0xFF).toByte())
        val rejected = assertIs<FrameParseResult.Rejected>(bad)
        assertEquals("xor checksum mismatch", rejected.reason)
    }
}
