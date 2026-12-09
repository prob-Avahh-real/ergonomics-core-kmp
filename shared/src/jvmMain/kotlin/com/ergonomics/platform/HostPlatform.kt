package com.ergonomics.platform

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow

/// 主机侧 actual。不打开蓝牙，让 common 测试和 composite 消费方能在 JVM 上编译。
actual class BleAdapter {
    private val connected = MutableStateFlow<String?>(null)
    actual val connectedDevice: StateFlow<String?> = connected
    private val notifications = MutableSharedFlow<ByteArray>(extraBufferCapacity = 16)
    val writes = mutableListOf<ByteArray>()

    actual fun scan(): Flow<ScanResult> = emptyFlow()

    actual suspend fun connect(address: String) {
        connected.value = address
    }

    actual fun disconnect() {
        connected.value = null
    }

    actual fun observeNotifications(serviceUuid: String, charUuid: String): Flow<ByteArray> = notifications

    actual suspend fun writeCharacteristic(serviceUuid: String, charUuid: String, data: ByteArray) {
        writes += data.copyOf()
    }
}

actual object PlatformInfo {
    actual val name: String = "JVM"
    actual val isAndroid: Boolean = false
    actual val isIos: Boolean = false
}
