package ru.lampsmart.pro.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ru.lampsmart.pro.ble.ConnectionState
import ru.lampsmart.pro.ble.LampConnection
import ru.lampsmart.pro.ble.LampScanner
import ru.lampsmart.pro.data.LampRepository
import ru.lampsmart.pro.data.SavedLamp
import ru.lampsmart.pro.model.DiscoveredLamp
import ru.lampsmart.pro.model.LampColorTemp
import ru.lampsmart.pro.model.LampEffect
import ru.lampsmart.pro.model.LampState
import ru.lampsmart.pro.protocol.CommandBuilder

/**
 * Центральная ViewModel приложения: сканирование, подключение и управление
 * лампами по протоколу LampSmart Pro v3.
 */
class LampViewModel(app: Application) : AndroidViewModel(app) {

    private val scanner = LampScanner(app)
    private val repository = LampRepository(app)

    /** Сохранённый список ламп пользователя. */
    val savedLamps: StateFlow<List<SavedLamp>> = repository.lamps

    // ------------------------------------------------------------------
    // Сканирование
    // ------------------------------------------------------------------
    private val _discovered = MutableStateFlow<Map<String, DiscoveredLamp>>(emptyMap())

    /** Найденные лампы, отсортированные по уровню сигнала (RSSI). */
    val discovered: StateFlow<List<DiscoveredLamp>> = _discovered
        .map { it.values.sortedByDescending(DiscoveredLamp::rssi) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private var scanJob: Job? = null

    fun startScan() {
        if (scanJob?.isActive == true) return
        _discovered.value = emptyMap()
        _isScanning.value = true
        scanJob = viewModelScope.launch {
            try {
                scanner.scan().collect { lamp ->
                    _discovered.value = _discovered.value + (lamp.address to lamp)
                }
            } catch (e: Exception) {
                _events.emit("Ошибка сканирования: ${e.message}")
            } finally {
                _isScanning.value = false
            }
        }
    }

    fun stopScan() {
        scanJob?.cancel()
        scanJob = null
        _isScanning.value = false
    }

    // ------------------------------------------------------------------
    // Подключение / управление
    // ------------------------------------------------------------------
    private var connection: LampConnection? = null

    private val _connectionState = MutableStateFlow(ConnectionState.DISCONNECTED)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _lampState = MutableStateFlow(LampState())
    val lampState: StateFlow<LampState> = _lampState.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private val _connectedLamp = MutableStateFlow<SavedLamp?>(null)
    val connectedLamp: StateFlow<SavedLamp?> = _connectedLamp.asStateFlow()

    fun connect(lamp: DiscoveredLamp) {
        disconnect()
        val device = scanner.getRemoteDevice(lamp.address) ?: run {
            viewModelScope.launch { _events.emit("Устройство не найдено") }
            return
        }
        stopScan()

        val saved = SavedLamp(lamp.address, lamp.name ?: lamp.address)
        repository.add(saved)
        _connectedLamp.value = saved

        connection = LampConnection(getApplication(), device).also { conn ->
            viewModelScope.apply {
                launch { conn.connectionState.collect { _connectionState.value = it } }
                launch { conn.lampState.collect { _lampState.value = it } }
                launch { conn.events.collect { _events.emit(it) } }
            }
            conn.connect()
        }
    }

    /** Переподключение к сохранённой лампе из списка. */
    fun connectSaved(lamp: SavedLamp) {
        connect(DiscoveredLamp(address = lamp.address, name = lamp.name, rssi = 0))
    }

    fun disconnect() {
        connection?.disconnect()
        connection = null
        _connectionState.value = ConnectionState.DISCONNECTED
        _connectedLamp.value = null
    }

    fun setPower(on: Boolean) {
        // Оптимистичное обновление UI до подтверждения лампой
        _lampState.value = _lampState.value.copy(on = on)
        connection?.setPower(on)
    }

    /** Яркость в процентах 0..100 (UI-шкала). */
    fun setBrightness(percent: Int) {
        val level = percent.coerceIn(0, 100) * 255 / 100
        _lampState.value = _lampState.value.copy(brightness = level)
        connection?.setBrightness(level)
    }

    /** Цветовая температура в Кельвинах (UI-шкала 2000..6500K). */
    fun setColorTempKelvin(kelvin: Int) {
        val mireds = LampColorTemp.kelvinToMireds(kelvin)
        _lampState.value = _lampState.value.copy(colorTempMireds = mireds)
        connection?.setColorTemp(mireds)
    }

    fun setRgb(r: Int, g: Int, b: Int) {
        _lampState.value = _lampState.value.copy(rgb = Triple(r, g, b))
        connection?.setRgb(r, g, b)
    }

    fun setEffect(effect: LampEffect, speed: Int = 128) {
        connection?.send(CommandBuilder.setEffect(effect, speed))
    }

    fun clearEffect() {
        connection?.send(CommandBuilder.clearEffect())
    }

    fun setScene(number: Int) {
        connection?.send(CommandBuilder.setScene(number))
    }

    fun ping() { connection?.ping() }

    fun forget(address: String) {
        repository.remove(address)
        if (_connectedLamp.value?.address == address) disconnect()
    }

    override fun onCleared() {
        disconnect()
        stopScan()
        super.onCleared()
    }
}
