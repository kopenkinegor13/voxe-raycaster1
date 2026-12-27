package ru.lampsmart.pro.protocol

import ru.lampsmart.pro.model.LampState

/**
 * Декодер статусных кадров протокола LampSmart Pro v3.
 *
 * Кадр статуса arrive в characteristic notify и имеет вид:
 *   [FRAME_START][CMD][P1][P2][P3][CHECKSUM]  (6 байт)
 *
 * Поддерживаемые ответы:
 *   0x81 — ACK/NAK на команду (P1: 1=OK, 0=отказ)
 *   0x82 — состояние лампы: P1=power|brightness-флаг, P2=brightness, P3=colorTemp
 *   0x83 — RGB-компоненты (дополнительный кадр после 0x82)
 */
class StatusParser {

    sealed interface Event {
        /** Лампа подтвердила выполнение последней команды. */
        data class Ack(val command: Byte, val ok: Boolean) : Event

        /** Обновление состояния лампы. */
        data class State(val state: LampState) : Event

        /** Ответ не распознан (прошивка другой версии?). */
        data class Unknown(val raw: ByteArray) : Event
    }

    /**
     * Парсит один кадр уведомлений.
     * @return событие или null, если кадр невалидный (шум/обрыв).
     */
    fun parse(data: ByteArray): Event? {
        if (data.size < 6) return null
        if (data[0] != LampSmartProtocol.FRAME_START) return null

        // Проверка XOR-контрольной суммы v3 по байтам 1..4
        var cs = LampSmartProtocol.CHECKSUM_MAGIC
        for (i in 1..4) cs = cs xor data[i].toInt()
        if ((cs and 0xFF) != (data[5].toInt() and 0xFF)) return null

        val cmd = data[1]
        val p1 = data[2].toInt() and 0xFF
        val p2 = data[3].toInt() and 0xFF
        val p3 = data[4].toInt() and 0xFF

        return when (cmd) {
            RESP_ACK -> Event.Ack(command = p1.toByte(), ok = p2 == 1)
            RESP_STATE -> Event.State(
                LampState(
                    on = (p1 and POWER_BIT) != 0,
                    brightness = p2,
                    colorTempMireds = (p3 and 0xFF) *
                            (LampColorTempRange.SPAN / 255) + LampColorTempRange.MIN,
                    effectActive = (p1 and EFFECT_BIT) != 0,
                )
            )
            RESP_RGB -> Event.State(
                LampState(rgb = Triple(p1, p2, p3))
            )
            else -> Event.Unknown(raw = data)
        }
    }

    private companion object {
        const val RESP_ACK = 0x81.toByte()
        const val RESP_STATE = 0x82.toByte()
        const val RESP_RGB = 0x83.toByte()
        const val POWER_BIT = 0x01
        const val EFFECT_BIT = 0x02
    }
}

/** Диапазон цветовой температуры, зашитый в прошивку v3. */
private object LampColorTempRange {
    const val MIN = 2000 // Кельвины: минимум кодируется p3=0
    const val SPAN = 4500 // p3=255 соответствует ~6500K
}
