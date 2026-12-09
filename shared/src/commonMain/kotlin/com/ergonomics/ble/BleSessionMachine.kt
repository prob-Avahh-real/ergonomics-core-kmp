package com.ergonomics.ble

import com.ergonomics.ErgoConfig

/**
 * 一条 BLE 会话的显式状态。平台适配器只负责扫描和套接字，状态只走这里。
 *
 * 旧的三态 `ConnectionState`、腰托的 `DeviceConnectionState`、坐垫上的 `connected: Boolean`
 * 都映射到这一组：
 * - 未连接 → [Idle]
 * - 扫描中 → [Scanning]
 * - 连接中 → [Connecting]
 * - 已连接 → [Ready]
 * - 断开中 → [Disconnecting]
 * - 链路丢失后的重试 → [Reconnecting]
 * - 重试耗尽或硬失败 → [Failed]
 */
enum class BleSessionState(val label: String) {
    Idle("未连接"),
    Scanning("扫描中..."),
    Connecting("连接中..."),
    Ready("已连接"),
    Reconnecting("重新连接..."),
    Disconnecting("断开中..."),
    Failed("连接失败")
}

sealed interface BleSessionEvent {
    data class StartScan(val namePrefix: String? = null) : BleSessionEvent
    data class Advertisement(val address: String, val name: String?, val rssi: Int) : BleSessionEvent
    data class Connect(val address: String) : BleSessionEvent
    data object TransportUp : BleSessionEvent
    data object LinkLost : BleSessionEvent
    data object Disconnect : BleSessionEvent
    data object TransportDown : BleSessionEvent
    data object Retry : BleSessionEvent
    data class Fail(val reason: String) : BleSessionEvent
}

data class BleSessionSnapshot(
    val state: BleSessionState,
    val address: String? = null,
    val namePrefix: String? = null,
    val failureReason: String? = null,
    val reconnectAttempt: Int = 0
)

data class BleSessionStep(
    val snapshot: BleSessionSnapshot,
    val accepted: Boolean
)

/**
 * 单线程事件机。调用方把适配器回调收成 [BleSessionEvent] 再送进来。
 *
 * [maxReconnectAttempts] 是从 [BleSessionState.Ready] 丢失链路后允许停留在
 * [BleSessionState.Reconnecting] 的次数。下一次丢失进入 [BleSessionState.Failed]。
 * 硬错误 [BleSessionEvent.Fail] 不消耗重试预算，直接失败。
 */
class BleSessionMachine(
    private val maxReconnectAttempts: Int = ErgoConfig.Ble.MAX_RECONNECT_ATTEMPTS,
    initial: BleSessionSnapshot = BleSessionSnapshot(BleSessionState.Idle)
) {
    var snapshot: BleSessionSnapshot = initial
        private set

    fun on(event: BleSessionEvent): BleSessionStep {
        val next = reduce(snapshot, event)
        return if (next == null) {
            BleSessionStep(snapshot, accepted = false)
        } else {
            snapshot = next
            BleSessionStep(next, accepted = true)
        }
    }

    private fun reduce(current: BleSessionSnapshot, event: BleSessionEvent): BleSessionSnapshot? =
        when (current.state) {
            BleSessionState.Idle -> when (event) {
                is BleSessionEvent.StartScan -> current.copy(
                    state = BleSessionState.Scanning,
                    address = null,
                    namePrefix = event.namePrefix,
                    failureReason = null,
                    reconnectAttempt = 0
                )
                is BleSessionEvent.Connect -> current.copy(
                    state = BleSessionState.Connecting,
                    address = event.address,
                    failureReason = null,
                    reconnectAttempt = 0
                )
                else -> null
            }
            BleSessionState.Scanning -> when (event) {
                is BleSessionEvent.Advertisement -> current.copy(address = event.address)
                is BleSessionEvent.Connect -> current.copy(
                    state = BleSessionState.Connecting,
                    address = event.address,
                    failureReason = null
                )
                BleSessionEvent.Disconnect -> BleSessionSnapshot(BleSessionState.Idle)
                else -> null
            }
            BleSessionState.Connecting -> when (event) {
                BleSessionEvent.TransportUp -> current.copy(
                    state = BleSessionState.Ready,
                    failureReason = null,
                    reconnectAttempt = 0
                )
                is BleSessionEvent.Fail -> current.copy(
                    state = BleSessionState.Failed,
                    failureReason = event.reason
                )
                BleSessionEvent.LinkLost -> lostLink(current)
                BleSessionEvent.Disconnect -> current.copy(state = BleSessionState.Disconnecting)
                else -> null
            }
            BleSessionState.Ready -> when (event) {
                BleSessionEvent.LinkLost -> lostLink(current)
                BleSessionEvent.Disconnect -> current.copy(state = BleSessionState.Disconnecting)
                is BleSessionEvent.Fail -> current.copy(
                    state = BleSessionState.Failed,
                    failureReason = event.reason
                )
                else -> null
            }
            BleSessionState.Reconnecting -> when (event) {
                BleSessionEvent.TransportUp -> current.copy(
                    state = BleSessionState.Ready,
                    failureReason = null,
                    reconnectAttempt = 0
                )
                BleSessionEvent.Retry -> current.copy(
                    state = BleSessionState.Connecting,
                    failureReason = null
                )
                BleSessionEvent.LinkLost -> lostLink(current)
                is BleSessionEvent.Fail -> lostLink(current.copy(failureReason = event.reason))
                BleSessionEvent.Disconnect -> current.copy(state = BleSessionState.Disconnecting)
                else -> null
            }
            BleSessionState.Disconnecting -> when (event) {
                BleSessionEvent.TransportDown -> BleSessionSnapshot(BleSessionState.Idle)
                is BleSessionEvent.Fail -> current.copy(
                    state = BleSessionState.Failed,
                    failureReason = event.reason
                )
                else -> null
            }
            BleSessionState.Failed -> when (event) {
                BleSessionEvent.Retry ->
                    if (current.address != null) {
                        current.copy(
                            state = BleSessionState.Connecting,
                            failureReason = null,
                            reconnectAttempt = 0
                        )
                    } else {
                        null
                    }
                is BleSessionEvent.StartScan -> current.copy(
                    state = BleSessionState.Scanning,
                    address = null,
                    namePrefix = event.namePrefix,
                    failureReason = null,
                    reconnectAttempt = 0
                )
                is BleSessionEvent.Connect -> current.copy(
                    state = BleSessionState.Connecting,
                    address = event.address,
                    failureReason = null,
                    reconnectAttempt = 0
                )
                BleSessionEvent.Disconnect -> BleSessionSnapshot(BleSessionState.Idle)
                else -> null
            }
        }

    private fun lostLink(current: BleSessionSnapshot): BleSessionSnapshot {
        if (current.address == null) {
            return current.copy(state = BleSessionState.Failed, failureReason = "link lost")
        }
        val nextAttempt = current.reconnectAttempt + 1
        return if (nextAttempt <= maxReconnectAttempts) {
            current.copy(
                state = BleSessionState.Reconnecting,
                reconnectAttempt = nextAttempt,
                failureReason = null
            )
        } else {
            current.copy(
                state = BleSessionState.Failed,
                reconnectAttempt = nextAttempt,
                failureReason = current.failureReason ?: "link lost"
            )
        }
    }
}
