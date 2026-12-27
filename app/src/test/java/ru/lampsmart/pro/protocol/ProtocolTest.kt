package ru.lampsmart.pro.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import ru.lampsmart.pro.model.LampEffect

/**
 * Юнит-тесты кодирования/декодирования кадров протокола LampSmart Pro v3.
 */
class ProtocolTest {

    private fun xor5(cmd: Int, p1: Int = 0, p2: Int = 0, p3: Int = 0): Int {
        var cs = LampSmartProtocol.CHECKSUM_MAGIC
        cs = cs xor cmd xor p1 xor p2 xor p3
        return cs and 0xFF
    }

    @Test
    fun `frame length is always 5 bytes`() {
        assertEquals(5, CommandBuilder.ping().size)
        assertEquals(5, CommandBuilder.setRgb(1, 2, 3).size)
    }

    @Test
    fun `power on command encodes correctly`() {
        val f = CommandBuilder.setPower(true)
        assertEquals(LampSmartProtocol.Cmd.SET_POWER, f[0])
        assertEquals(1.toByte(), f[1])
        assertEquals(xor5(0x10, 1).toByte(), f[4])
    }

    @Test
    fun `brightness clamps to protocol range`() {
        assertEquals(255.toByte(), CommandBuilder.setBrightness(300)[1])
        assertEquals(0.toByte(), CommandBuilder.setBrightness(-10)[1])
    }

    @Test
    fun `rgb command carries all channels`() {
        val f = CommandBuilder.setRgb(255, 128, 0)
        assertArrayEquals(byteArrayOf(0x13, 255.toByte(), 128, 0, xor5(0x13, 255, 128, 0).toByte()), f)
    }

    @Test
    fun `checksum is xor with magic seed`() {
        // Специфика v3: CS = 0x5A ^ CMD ^ P1 ^ P2 ^ P3
        val f = CommandBuilder.build(0x01)
        assertEquals((0x5A xor 0x01).toByte(), f[4])
    }

    @Test
    fun `effect id encoded in first param`() {
        val f = CommandBuilder.setEffect(LampEffect.BREATHING, speed = 64)
        assertEquals(LampEffect.BREATHING.id.toByte(), f[1])
        assertEquals(64.toByte(), f[2])
    }

    @Test
    fun `factory reset requires confirm constants`() {
        val f = CommandBuilder.factoryReset()
        assertEquals(0xDE.toByte(), f[1])
        assertEquals(0xAD.toByte(), f[2])
    }

    @Test
    fun `status parser rejects bad checksum`() {
        val frame = byteArrayOf(0xA5.toByte(), 0x82, 0x01, 0xFF, 0x80, 0x00)
        assertEquals(null, StatusParser().parse(frame))
    }

    @Test
    fun `status parser decodes state frame`() {
        // power on (bit0), brightness=200, colorTemp code=100
        val p1 = 0x01
        val payload = byteArrayOf(0x82, p1.toByte(), 200, 100)
        var cs = LampSmartProtocol.CHECKSUM_MAGIC
        for (b in payload) cs = cs xor b.toInt()
        val frame = byteArrayOf(0xA5.toByte()) + payload + byteArrayOf(cs.toByte())

        val event = StatusParser().parse(frame)
        require(event is StatusParser.Event.State)
        assertEquals(true, event.state.on)
        assertEquals(200, event.state.brightness)
    }
}
