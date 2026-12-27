package ru.lampsmart.pro.model

/**
 * Модель состояния лампы LampSmart Pro v3.
 * Значения соответствуют внутреннему представлению протокола.
 */
data class LampState(
    val on: Boolean = false,
    /** Яркость 0..255 (протокольная шкала). */
    val brightness: Int = 255,
    /** Цветовая температура в мирредах (153..500 mired ≈ 6500K..2000K). */
    val colorTempMireds: Int = LampColorTemp.NEUTRAL_MIREDS,
    /** Активен ли эффект (дыхание/строб и т.п.). */
    val effectActive: Boolean = false,
    /** Текущий RGB-цвет (0..255 на канал). */
    val rgb: Triple<Int, Int, Int> = Triple(255, 255, 255),
) {
    /** Яркость в процентах для UI. */
    val brightnessPercent: Int get() = (brightness * 100 / 255).coerceIn(0, 100)
}

/** Утилита перевода Кельвины <-> Миреды для цветовой температуры. */
object LampColorTemp {
    const val MIREDS_MIN = 153   // ~6500K (холодный белый)
    const val MIREDS_MAX = 500   // ~2000K (тёплый белый)
    const val NEUTRAL_MIREDS = 250 // ~4000K

    fun kelvinToMireds(kelvin: Int): Int = (1_000_000 / kelvin.coerceIn(2000, 6500))
    fun miredsToKelvin(mireds: Int): Int = (1_000_000 / mireds.coerceIn(MIREDS_MIN, MIREDS_MAX))
}

/** Эффекты, поддерживаемые прошивкой LampSmart Pro v3. */
enum class LampEffect(val id: Int, val label: String) {
    NONE(0x00, "Выключен"),
    BREATHING(0x01, "Дыхание"),
    STROBE(0x02, "Стробоскоп"),
    RAINBOW(0x03, "Радуга"),
    FIREPLACE(0x04, "Камин"),
    MUSIC(0x05, "Музыка");

    companion object {
        fun fromId(id: Int): LampEffect =
            entries.firstOrNull { it.id == id } ?: NONE
    }
}

/** Обнаруженное BLE-устройство с лампой. */
data class DiscoveredLamp(
    val address: String,
    val name: String?,
    val rssi: Int,
)
