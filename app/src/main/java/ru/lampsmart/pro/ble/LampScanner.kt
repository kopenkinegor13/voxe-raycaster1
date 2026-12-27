package ru.lampsmart.pro.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.util.Log
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import ru.lampsmart.pro.model.DiscoveredLamp
import ru.lampsmart.pro.protocol.LampSmartProtocol

/**
 * Сканер BLE-устройств, отбирающий лампы по префиксу имени "LSP-"
 * и (опционально) по UUID сервиса LampSmart Pro v3.
 */
@SuppressLint("MissingPermission") // разрешения запрашивает UI перед сканированием
class LampScanner(private val context: Context) {

    private val adapter: BluetoothAdapter? =
        context.getSystemService(BluetoothManager::class.java)?.adapter

    val isBluetoothEnabled: Boolean get() = adapter?.isEnabled == true

    /** Поток найденных ламп; завершается по отмене collection / stop. */
    fun scan(): Flow<DiscoveredLamp> = callbackFlow {
        val scanner = adapter?.bluetoothLeScanner
        if (scanner == null) {
            close(IllegalStateException("Bluetooth LE недоступен"))
            return@callbackFlow
        }

        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val device = result.device ?: return
                val name = device.name ?: result.scanRecord?.deviceName
                // Фильтр v3: имя с префиксом LSP- либо объявленный сервис
                val hasService = result.scanRecord
                    ?.serviceUuids?.any { it.uuid == LampSmartProtocol.SERVICE_UUID } == true
                if (name?.startsWith(LampSmartProtocol.DEVICE_NAME_PREFIX) != true && !hasService) {
                    return
                }
                trySend(
                    DiscoveredLamp(
                        address = device.address,
                        name = name,
                        rssi = result.rssi,
                    )
                )
            }

            override fun onScanFailed(errorCode: Int) {
                Log.e(TAG, "BLE scan failed: $errorCode")
                close(IllegalStateException("Ошибка сканирования: $errorCode"))
            }
        }

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        scanner.startScan(null, settings, callback)
        awaitClose { scanner.stopScan(callback) }
    }

    fun getRemoteDevice(address: String): BluetoothDevice? =
        runCatching { adapter?.getRemoteDevice(address) }.getOrNull()

    companion object {
        private const val TAG = "LampScanner"
    }
}
