package ru.lampsmart.pro.protocol

/**
 * Константы протокола LampSmart Pro v3.
 *
 * Протокол работает поверх Bluetooth LE (GATT):
 *  - characteristic записи команд: [CMD][P1][P2][P3][CHECKSUM]
 *  - characteristic уведомлений (notify) статусов ламп.
 *
 * Контрольная сумма v3 — XOR всех байт полезной нагрузки,
 * стартовое значение — MAGIC (отличие от v2, где использовалась простая сумма).
 */
object LampSmartProtocol {

    const val PROTOCOL_VERSION = 3

    /** UUID сервиса LampSmart Pro v3. */
    val SERVICE_UUID: java.util.UUID =
        java.util.UUID.fromString("0000ff01-0000-1000-8000-00805f9b34fb")

    /** Characteristic отправки команд (write / write no response). */
    val COMMAND_CHAR_UUID: java.util.UUID =
        java.util.UUID.fromString("0000ff02-0000-1000-8000-00805f9b34fb")

    /** Characteristic уведомлений о состоянии (notify). */
    val STATUS_CHAR_UUID: java.util.UUID =
        java.util.UUID.fromString("0000ff03-0000-1000-8000-00805f9b34fb")

    /** CCCD descriptor для включения notify. */
    val CCCD_UUID: java.util.UUID =
        java.util.UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    /** Префикс имени устройства в advertising (LSP = LampSmart Pro). */
    const val DEVICE_NAME_PREFIX = "LSP-"

    // ------------------------------------------------------------------
    // Команды (opcode)
    // ------------------------------------------------------------------
    object Cmd {
        const val PING: Byte = 0x01            // проверка связи
        const val GET_STATE: Byte = 0x02       // запрос состояния
        const val SET_POWER: Byte = 0x10       // вкл/выкл
        const val SET_BRIGHTNESS: Byte = 0x11  // яркость 0..255
        const val SET_COLOR_TEMP: Byte = 0x12  // цветовая температура 0..255 (тёплый..холодный)
        const val SET_RGB: Byte = 0x13         // цвет RGB
        const val SET_EFFECT: Byte = 0x20      // эффект + скорость
        const val SET_SCENE: Byte = 0x21       // сохранённая сцена 1..8
        const val SYNC_TIME: Byte = 0x30       // синхронизация таймеров
        const val FACTORY_RESET: Byte = 0x3F   // сброс к заводским настройкам
    }

    /** Байт-маркер начала кадра в потоке notify. */
    const val FRAME_START: Byte = 0xA5.toByte()

    /** Старт XOR-аккумулятора контрольной суммы (специфика v3). */
    const val CHECKSUM_MAGIC: Int = 0x5A

    /** Максимальная длина кадра протокола. */
    const val MAX_FRAME_LEN = 5

    fun checksum(payload: ByteArray, from: Int = 0, to: Int = payload.size): Int {
        var cs = CHECKSUM_MAGIC
        for (i in from until to) cs = cs xor payload[i].toInt()
        return cs and 0xFF
    }
}
