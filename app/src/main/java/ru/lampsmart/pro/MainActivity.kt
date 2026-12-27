package ru.lampsmart.pro

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import ru.lampsmart.pro.model.DiscoveredLamp
import ru.lampsmart.pro.ui.LampViewModel
import ru.lampsmart.pro.ui.screens.ControlScreen
import ru.lampsmart.pro.ui.screens.DeviceListScreen

/**
 * Единственная Activity приложения LampSmart Pro v3.
 * Запрашивает разрешения BLE и переключает экраны (список / управление).
 */
class MainActivity : ComponentActivity() {

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestPermissionsIfNeeded()

        setContent {
            // ViewModel создаётся через стандартный AndroidViewModelFactory
            val vm: LampViewModel = viewModel()
            MaterialTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    App(vm)
                }
            }
        }
    }

    private fun requestPermissionsIfNeeded() {
        val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        permissionLauncher.launch(permissions)
    }
}

@Composable
private fun App(vm: LampViewModel) {
    val connected by vm.connectedLamp.collectAsState()
    var showControl by remember { mutableStateOf(false) }

    // После успешного подключения показываем пульт
    LaunchedEffect(Unit) {
        vm.events.collect { /* snackbar-хук: при необходимости расширить UI */ }
    }

    if (showControl && connected != null) {
        ControlScreen(viewModel = vm, onBack = { showControl = false })
    } else {
        DeviceListScreen(
            viewModel = vm,
            onConnect = { lamp: DiscoveredLamp ->
                vm.connect(lamp)
                showControl = true
            },
        )
    }
}
