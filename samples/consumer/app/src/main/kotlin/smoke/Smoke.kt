package smoke

import com.ergonomics.ble.BleSessionEvent
import com.ergonomics.ble.BleSessionMachine
import com.ergonomics.ble.BleSessionState
import com.ergonomics.ble.FrameParser
import com.ergonomics.ble.FrameProfiles
import com.ergonomics.ble.FrameParseResult
import com.ergonomics.data.InMemorySessionStore

fun readySession(): BleSessionState {
    val machine = BleSessionMachine()
    machine.on(BleSessionEvent.Connect("AA:BB"))
    return machine.on(BleSessionEvent.TransportUp).snapshot.state
}

fun imuAccepted(): Boolean {
    val bytes = ByteArray(12)
    val parsed = FrameParser(FrameProfiles.genericImu).parseGenericImu(bytes, 0L)
    return parsed is FrameParseResult.Ok
}

fun storeSize(): Int = InMemorySessionStore<String>(4).schemaVersion
