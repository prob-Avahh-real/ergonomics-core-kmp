package com.ergonomics.ble

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BleSessionMachineTest {
    @Test
    fun `scan then connect reaches ready`() {
        val machine = BleSessionMachine()
        val scanning = machine.on(BleSessionEvent.StartScan("LUMI"))
        assertTrue(scanning.accepted)
        assertEquals(BleSessionState.Scanning, scanning.snapshot.state)
        assertEquals("LUMI", scanning.snapshot.namePrefix)

        val seen = machine.on(BleSessionEvent.Advertisement("AA:BB", "LUMI-1", -40))
        assertEquals(BleSessionState.Scanning, seen.snapshot.state)
        assertEquals("AA:BB", seen.snapshot.address)

        assertEquals(BleSessionState.Connecting, machine.on(BleSessionEvent.Connect("AA:BB")).snapshot.state)
        val ready = machine.on(BleSessionEvent.TransportUp)
        assertEquals(BleSessionState.Ready, ready.snapshot.state)
        assertEquals(0, ready.snapshot.reconnectAttempt)
        assertEquals("已连接", ready.snapshot.state.label)
    }

    @Test
    fun `direct connect skips scan`() {
        val machine = BleSessionMachine()
        val step = machine.on(BleSessionEvent.Connect("CC:DD"))
        assertEquals(BleSessionState.Connecting, step.snapshot.state)
        assertEquals("CC:DD", step.snapshot.address)
    }

    @Test
    fun `illegal event does not move the machine`() {
        val machine = BleSessionMachine()
        machine.on(BleSessionEvent.Connect("AA"))
        machine.on(BleSessionEvent.TransportUp)
        val rejected = machine.on(BleSessionEvent.StartScan("LUMI"))
        assertFalse(rejected.accepted)
        assertEquals(BleSessionState.Ready, machine.snapshot.state)
        assertEquals("AA", machine.snapshot.address)
    }

    @Test
    fun `link loss reconnects until the budget is spent`() {
        val machine = BleSessionMachine(maxReconnectAttempts = 3)
        machine.on(BleSessionEvent.Connect("AA"))
        machine.on(BleSessionEvent.TransportUp)
        repeat(3) { index ->
            val step = machine.on(BleSessionEvent.LinkLost)
            assertEquals(BleSessionState.Reconnecting, step.snapshot.state)
            assertEquals(index + 1, step.snapshot.reconnectAttempt)
        }
        val failed = machine.on(BleSessionEvent.LinkLost)
        assertEquals(BleSessionState.Failed, failed.snapshot.state)
        assertEquals("link lost", failed.snapshot.failureReason)
        assertEquals(4, failed.snapshot.reconnectAttempt)
    }

    @Test
    fun `transport up during reconnect returns to ready`() {
        val machine = BleSessionMachine()
        machine.on(BleSessionEvent.Connect("AA"))
        machine.on(BleSessionEvent.TransportUp)
        machine.on(BleSessionEvent.LinkLost)
        val ready = machine.on(BleSessionEvent.TransportUp)
        assertEquals(BleSessionState.Ready, ready.snapshot.state)
        assertEquals(0, ready.snapshot.reconnectAttempt)
    }

    @Test
    fun `hard failure skips the reconnect budget`() {
        val machine = BleSessionMachine()
        machine.on(BleSessionEvent.Connect("AA"))
        val failed = machine.on(BleSessionEvent.Fail("gatt 133"))
        assertEquals(BleSessionState.Failed, failed.snapshot.state)
        assertEquals("gatt 133", failed.snapshot.failureReason)
        assertEquals(0, failed.snapshot.reconnectAttempt)
    }

    @Test
    fun `disconnect waits for the transport to drop`() {
        val machine = BleSessionMachine()
        machine.on(BleSessionEvent.Connect("AA"))
        machine.on(BleSessionEvent.TransportUp)
        assertEquals(BleSessionState.Disconnecting, machine.on(BleSessionEvent.Disconnect).snapshot.state)
        val idle = machine.on(BleSessionEvent.TransportDown)
        assertEquals(BleSessionState.Idle, idle.snapshot.state)
        assertNull(idle.snapshot.address)
    }

    @Test
    fun `retry without an address is rejected`() {
        val machine = BleSessionMachine(initial = BleSessionSnapshot(BleSessionState.Failed))
        val step = machine.on(BleSessionEvent.Retry)
        assertFalse(step.accepted)
        assertEquals(BleSessionState.Failed, machine.snapshot.state)
    }

    @Test
    fun `failed session can scan again`() {
        val machine = BleSessionMachine()
        machine.on(BleSessionEvent.Connect("AA"))
        machine.on(BleSessionEvent.Fail("timeout"))
        val scanning = machine.on(BleSessionEvent.StartScan("VERD"))
        assertEquals(BleSessionState.Scanning, scanning.snapshot.state)
        assertNull(scanning.snapshot.failureReason)
        assertEquals("VERD", scanning.snapshot.namePrefix)
    }
}
