package ru.lampsmart.pro.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Сохранённая лампа в списке пользователя. */
data class SavedLamp(
    val address: String,
    val name: String,
)

/**
 * Локальное хранилище списка известных ламп (SharedPreferences).
 * Хранит MAC-адрес и имя устройства; состояние лампы не кэшируется —
 * протокол v3 всегда отдаёт актуальный статус по GET_STATE при подключении.
 */
class LampRepository(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val _lamps = MutableStateFlow(load())
    val lamps: StateFlow<List<SavedLamp>> = _lamps.asStateFlow()

    fun add(lamp: SavedLamp) {
        val list = _lamps.value.toMutableList()
        if (list.none { it.address == lamp.address }) {
            list += lamp
            _lamps.value = list
            persist(list)
        }
    }

    fun remove(address: String) {
        val list = _lamps.value.filterNot { it.address == address }
        _lamps.value = list
        persist(list)
    }

    private fun load(): List<SavedLamp> =
        prefs.getStringSet(KEY_ADDRESSES, emptySet()).orEmpty().mapNotNull { addr ->
            val name = prefs.getString("$KEY_NAME_PREFIX$addr", null) ?: return@mapNotNull null
            SavedLamp(addr, name)
        }

    private fun persist(list: List<SavedLamp>) {
        prefs.edit {
            putStringSet(KEY_ADDRESSES, list.map { it.address }.toSet())
            list.forEach { putString("${KEY_NAME_PREFIX}${it.address}", it.name) }
        }
    }

    companion object {
        private const val PREFS = "lampsmart_devices"
        private const val KEY_ADDRESSES = "addresses"
        private const val KEY_NAME_PREFIX = "name_"
    }
}
