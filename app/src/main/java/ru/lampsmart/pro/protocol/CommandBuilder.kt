package ru.lampsmart.pro.protocol

import ru.lampsmart.pro.model.LampColorTemp
import ru.lampsmart.pro.model.LampEffect
import ru.lampsmart.pro.protocol.LampSmartProtocol.Cmd

/**
 * Кодировщик команд протокола LampSmart Pro v3.
 *
 * Формат кадра (5 байт): [CMD][P1][P2][P3][CHECKSUM]
 * где CHECKSUM = 0x5A ^ CMD ^ P1 ^ P2 ^ P3.
 */
object CommandBuilder {

    fun build(cmd: Byte, p1: Int = 0, p2: Int = 0, p3: Int = 0): ByteArray {
        val frame = ByteArray(LampSmartProtocol.MAX_FRAME_LEN)
        frame[0] = cmd
        frame[1] = p1.toByte()
        frame[2] = p2.toByte()
        frame[3] = p3.toByte()
        frame[4] = LampSmartProtocol.checksum(frame, 0, 4).toByte()
        return frame
    }

    // ------------------------------------------------------------------
    // Публичные команды высокого уровня
    // ------------------------------------------------------------------

    /** Проверка связи с лампой. */
    fun ping(): ByteArray = build(Cmd.PING)

    /** Запрос текущего состояния лампы. */
    fun getState(): ByteArray = build(Cmd.GET_STATE)

    /** Включить / выключить лампу. */
    fun setPower(on: Boolean): ByteArray =
        build(Cmd.SET_POWER, if (on) 1 else 0)

    /** Установить яркость 0..255. */
    fun setBrightness(level: Int): ByteArray =
        build(Cmd.SET_BRIGHTNESS, level.coerceIn(0, 255))

    /**
     * Установить цветовую температуру.
     * Значение нормализуется из миред (153..500 mired, ~2000K..6500K)
     * в протокольный диапазон 0..255 (тёплый -> холодный).
     */
    fun setColorTemp(mireds: Int): ByteArray {
        val clamped = mireds.coerceIn(LampColorTemp.MIREDS_MIN, LampColorTemp.MIREDS_MAX)
        val scaled = ((clamped - LampColorTemp.MIREDS_MIN) * 255 /
                (LampColorTemp.MIREDS_MAX - LampColorTemp.MIREDS_MIN))
        return build(Cmd.SET_COLOR_TEMP, scaled)
    }

    /** Установить цвет RGB (0..255 на канал). */
    fun setRgb(r: Int, g: Int, b: Int): ByteArray =
        build(Cmd.SET_RGB, r.coerceIn(0, 255), g.coerceIn(0, 255), b.coerceIn(0, 255))

    /**
     * Включить эффект.
     * @param effect идентификатор эффекта (см. [LampEffect])
     * @param speed  скорость 0..255 (0 — максимально медленно)
     */
    fun setEffect(effect: LampEffect, speed: Int = 128): ByteArray =
        build(Cmd.SET_EFFECT, effect.id, speed.coerceIn(0, 255))

    /** Выключить эффект (вернуть статичный режим). */
    fun clearEffect(): ByteArray =
        build(Cmd.SET_EFFECT, LampEffect.NONE.id, 0)

    /** Активировать сохранённую сцену 1..8. */
    fun setScene(number: Int): ByteArray =
        build(Cmd.SET_SCENE, number.coerceIn(1, 8))

    /**
     * Синхронизация Unix-time для внутренних таймеров лампы.
     * Младшие 24 бита передаются в P1(MSB)..P3(LSB) — big-endian.
     */
    fun syncTime(unixSeconds: Long): ByteArray {
        val t = unixSeconds and 0xFFFFFFL
        return build(Cmd.SYNC_TIME, ((t shr 16) and 0xFF).toInt(),
            ((t shr 8) and 0xFF).toInt(), (t and 0xFF).toInt())
    }

    /** Заводской сброс (требует подтверждения константой 0xDE 0xAD). */
    fun factoryReset(): ByteArray =
        build(Cmd.FACTORY_RESET, 0xDE, 0xAD)
}
