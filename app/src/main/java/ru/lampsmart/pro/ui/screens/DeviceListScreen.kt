package ru.lampsmart.pro.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ru.lampsmart.pro.data.SavedLamp
import ru.lampsmart.pro.model.DiscoveredLamp
import ru.lampsmart.pro.protocol.LampSmartProtocol
import ru.lampsmart.pro.ui.LampViewModel

/**
 * Главный экран: список сохранённых ламп + результаты BLE-сканирования.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeviceListScreen(
    viewModel: LampViewModel,
    onConnect: (DiscoveredLamp) -> Unit,
) {
    val saved by viewModel.savedLamps.collectAsState()
    val discovered by viewModel.discovered.collectAsState()
    val isScanning by viewModel.isScanning.collectAsState()

    Scaffold(topBar = {
        TopAppBar(
            title = { Text("LampSmart Pro v3") },
        )
    }) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isScanning) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(12.dp))
                    Text("Поиск ламп (${LampSmartProtocol.DEVICE_NAME_PREFIX}*)…")
                } else {
                    Text("Сохранённые устройства", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.weight(1f))
                OutlinedButton(onClick = {
                    if (isScanning) viewModel.stopScan() else viewModel.startScan()
                }) {
                    Icon(Icons.Default.BluetoothSearching, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (isScanning) "Стоп" else "Скан")
                }
            }

            LazyColumn(
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(saved, key = { it.address }) { lamp ->
                    SavedLampRow(
                        lamp = lamp,
                        onOpen = { onConnect(lamp.toDiscovered()) },
                        onForget = { viewModel.forget(lamp.address) },
                    )
                }

                if (discovered.isNotEmpty()) {
                    item {
                        Text(
                            "Найдено поблизости",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                    items(discovered, key = { it.address }) { lamp ->
                        DiscoveredLampRow(lamp = lamp, onConnect = { onConnect(lamp) })
                    }
                }

                if (saved.isEmpty() && discovered.isEmpty() && !isScanning) {
                    item {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text(
                                "Ламп пока нет. Нажмите «Скан» для поиска.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 32.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedLampRow(
    lamp: SavedLamp,
    onOpen: () -> Unit,
    onForget: () -> Unit,
) {
    Card(onClick = onOpen, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.Lightbulb, contentDescription = null)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(lamp.name, style = MaterialTheme.typography.bodyLarge)
                Text(
                    lamp.address,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onForget) {
                Icon(Icons.Default.Delete, contentDescription = "Удалить")
            }
        }
    }
}

@Composable
private fun DiscoveredLampRow(lamp: DiscoveredLamp, onConnect: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.BluetoothSearching, contentDescription = null)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(lamp.name ?: lamp.address, style = MaterialTheme.typography.bodyLarge)
                Text("RSSI: ${lamp.rssi} dBm", style = MaterialTheme.typography.bodySmall)
            }
            Button(onClick = onConnect) { Text("Подключить") }
        }
    }
}

private fun SavedLamp.toDiscovered() =
    DiscoveredLamp(address = address, name = name, rssi = 0)
