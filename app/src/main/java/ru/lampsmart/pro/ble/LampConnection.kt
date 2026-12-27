package ru.lampsmart.pro.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import ru.lampsmart.pro.model.LampState
import ru.lampsmart.pro.protocol.CommandBuilder
import ru.lampsmart.pro.protocol.LampSmartProtocol
import ru.lampsmart.pro.protocol.StatusParser

/** Состояния подключения к лампе. */
enum class ConnectionState { DISCONNECTED, CONNECTING, CONNECTED, ERROR }

/**
 * GATT-клиент лампы по протоколу LampSmart Pro v3.
 *
 * - Подключение, discovery сервиса 0xFF01, подписка на notify (0xFF03).
 * - Очередь команд с записью в 0xFF02 (write with response) и паузой между кадрами.
 * - Декодирование статусов через [StatusParser] -> StateFlow<LampState>.
 */
@SuppressLint("MissingPermission") // BLUETOOTH_CONNECT проверяется уровнем UI
class LampConnection(
    private val context: Context,
    private val device: BluetoothDevice,
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val parser = StatusParser()

    private var gatt: BluetoothGatt? = null

    private val _connectionState = MutableStateFlow(ConnectionState.DISCONNECTED)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _state = MutableStateFlow(LampState())
    /** Актуальное состояние лампы (обновляется из notify-кадров). */
    val lampState: StateFlow<LampState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<String>(
        replay = 0, extraBufferCapacity = 16, onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    /** Текстовые события для snackbar/лога. */
    val events: SharedFlow<String> = _events.asSharedFlow()

    // Очередь сырых кадров команд
    private val commandQueue = MutableSharedFlow<ByteArray>(
        extraBufferCapacity = 64, onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    private val gattCallback = object : BluetoothGattCallback() {

        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    Log.i(TAG, "Connected to ${device.address}, discovering services")
                    _connectionState.value = ConnectionState.CONNECTED
                    scope.launch { _events.emit("Подключено: ${device.address}") }
                    g.discoverServices()
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    Log.i(TAG, "Disconnected from ${device.address} (status=$status)")
                    _connectionState.value = ConnectionState.DISCONNECTED
                    scope.launch { _events.emit("Соединение разорвано") }
                }
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            val service = g.getService(LampSmartProtocol.SERVICE_UUID)
            if (service == null) {
                _connectionState.value = ConnectionState.ERROR
                scope.launch { _events.emit("Сервис LampSmart v3 не найден") }
                return
            }
            // Подписка на поток статусов: включаем notify через CCCD (0x2902)
            service.getCharacteristic(LampSmartProtocol.STATUS_CHAR_UUID)?.let { status ->
                g.setCharacteristicNotification(status, true)
                status.descriptors
                    .firstOrNull { it.uuid == LampSmartProtocol.CCCD_UUID }
                    ?.let { descriptor ->
                        descriptor.value = ENABLE_NOTIFICATION_VALUE
                        g.writeDescriptor(descriptor)
                    }
            }
            // Запускаем обработчик очереди команд
            scope.launch { processQueue() }
            // Запрашиваем исходное состояние
            send(CommandBuilder.getState())
        }

        override fun onCharacteristicChanged(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
        ) {
            if (characteristic.uuid != LampSmartProtocol.STATUS_CHAR_UUID) return
            applyEvent(parser.parse(characteristic.value))
        }

        @Deprecated("Legacy Android BLE API")
        override fun onCharacteristicWrite(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int,
        ) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                scope.launch { _events.emit("Ошибка записи команды: $status") }
            }
        }
    }

    private fun applyEvent(event: StatusParser.Event?) {
        when (event) {
            null -> Unit // шум / чужой кадр
            is StatusParser.Event.Ack -> scope.launch {
                _events.emit(if (event.ok) "Команда выполнена" else "Лампа отклонила команду")
            }
            is StatusParser.Event.State -> mergeState(event.state)
            is StatusParser.Event.Unknown -> Log.d(TAG, "Unknown frame: ${event.raw.joinToString(" ")}")
        }
    }

    /** Объединяем частичные обновления (0x82 — базовые поля, 0x83 — только RGB). */
    private fun mergeState(incoming: LampState) {
        val current = _state.value
        val merged = if (incoming.rgb == Triple(255, 255, 255) &&
            !incoming.on && incoming.brightness == 255 && !incoming.effectActive
        ) {
            // Кадр 0x83: обновляем только цвет
            current.copy(rgb = incoming.rgb)
        } else {
            current.copy(
                on = incoming.on,
                brightness = incoming.brightness,
                colorTempMireds = incoming.colorTempMireds,
                effectActive = incoming.effectActive,
            )
        }
        _state.value = merged
    }

    private suspend fun processQueue() {
        commandQueue.collect { frame ->
            val g = gatt ?: return@collect
            val ch = g.getService(LampSmartProtocol.SERVICE_UUID)
                ?.getCharacteristic(LampSmartProtocol.COMMAND_CHAR_UUID) ?: return@collect
            ch.value = frame
            ch.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            g.writeCharacteristic(ch)
            delay(COMMAND_INTERVAL_MS) // щадящий темп для стека v3
        }
    }

    /** Поставить кадр команды в очередь отправки. */
    fun send(frame: ByteArray) {
        commandQueue.tryEmit(frame)
    }

    // ------------------------------------------------------------------
    // Команды высокого уровня
    // ------------------------------------------------------------------
    fun connect() {
        if (!hasBluetoothConnectPermission(context)) {
            _connectionState.value = ConnectionState.ERROR
            scope.launch { _events.emit("Нет разрешения BLUETOOTH_CONNECT") }
            return
        }
        _connectionState.value = ConnectionState.CONNECTING
        gatt = device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
    }

    fun disconnect() {
        gatt?.close()
        gatt = null
        _connectionState.value = ConnectionState.DISCONNECTED
    }

    fun setPower(on: Boolean) = send(CommandBuilder.setPower(on))
    fun setBrightness(level: Int) = send(CommandBuilder.setBrightness(level))
    fun setColorTemp(mireds: Int) = send(CommandBuilder.setColorTemp(mireds))
    fun setRgb(r: Int, g: Int, b: Int) = send(CommandBuilder.setRgb(r, g, b))
    fun ping() = send(CommandBuilder.ping())
    fun requestState() = send(CommandBuilder.getState())

    companion object {
        private const val TAG = "LampConnection"
        private const val COMMAND_INTERVAL_MS = 40L

        /** Значение CCCD для включения уведомлений. */
        private val ENABLE_NOTIFICATION_VALUE = byteArrayOf(0x01, 0x00)
    }
}

/** Проверка наличия разрешения BLUETOOTH_CONNECT перед подключением. */
private fun hasBluetoothConnectPermission(context: Context): Boolean =
    androidx.core.content.ContextCompat.checkSelfPermission(
        context, android.Manifest.permission.BLUETOOTH_CONNECT
    ) == android.content.pm.PackageManager.PERMISSION_GRANTED
