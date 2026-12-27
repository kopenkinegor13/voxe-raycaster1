package ru.lampsmart.pro.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ru.lampsmart.pro.model.LampColorTemp
import ru.lampsmart.pro.model.LampEffect
import ru.lampsmart.pro.ui.LampViewModel
import kotlin.math.roundToInt

/**
 * Экран управления подключённой лампой (протокол LampSmart Pro v3).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ControlScreen(viewModel: LampViewModel, onBack: () -> Unit) {
    val state by viewModel.lampState.collectAsState()
    val connection by viewModel.connectionState.collectAsState()
    val lamp by viewModel.connectedLamp.collectAsState()

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(lamp?.name ?: "Лампа") },
            navigationIcon = {
                Box(
                    Modifier
                        .padding(horizontal = 12.dp)
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(
                            when (connection) {
                                ru.lampsmart.pro.ble.ConnectionState.CONNECTED -> Color(0xFF4CAF50)
                                ru.lampsmart.pro.ble.ConnectionState.CONNECTING -> Color(0xFFFFC107)
                                else -> Color(0xFFF44336)
                            }
                        )
                )
            }
        )
    }) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // Индикатор цвета
            val (r, g, b) = state.rgb
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(90.dp)
                    .clip(MaterialTheme.shapes.large)
                    .background(Color(r / 255f, g / 255f, b / 255f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Default.Bolt,
                    contentDescription = null,
                    tint = if (state.on) Color.White.copy(alpha = 0.9f)
                    else Color.Black.copy(alpha = 0.4f),
                    modifier = Modifier.size(48.dp),
                )
            }

            // Питание
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Питание", style = MaterialTheme.typography.titleMedium)
                Switch(checked = state.on, onCheckedChange = viewModel::setPower)
            }

            // Яркость
            Card(colors = CardDefaults.cardColors()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Яркость: ${state.brightnessPercent}%", fontWeight = FontWeight.Medium)
                    Slider(
                        value = state.brightnessPercent.toFloat(),
                        onValueChange = { viewModel.setBrightness(it.roundToInt()) },
                        valueRange = 0f..100f,
                    )
                }
            }

            // Цветовая температура
            var kelvin by remember(state.colorTempMireds) {
                mutableFloatStateOf(LampColorTemp.miredsToKelvin(state.colorTempMireds).toFloat())
            }
            Card {
                Column(Modifier.padding(16.dp)) {
                    Text("${kelvin.roundToInt()} K", fontWeight = FontWeight.Medium)
                    Slider(
                        value = kelvin,
                        onValueChange = {
                            kelvin = it
                            viewModel.setColorTempKelvin(it.roundToInt())
                        },
                        valueRange = 2000f..6500f,
                        colors = androidx.compose.material3.SliderDefaults.colors(
                            trackColor = Color(0xFFFFE0B2),
                        ),
                    )
                }
            }

            // Эффекты
            Text("Эффекты", style = MaterialTheme.typography.titleMedium)
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LampEffect.entries.forEach { effect ->
                    FilterChip(
                        selected = state.effectActive && effect != LampEffect.NONE,
                        onClick = {
                            if (effect == LampEffect.NONE) viewModel.clearEffect()
                            else viewModel.setEffect(effect)
                        },
                        label = { Text(effect.label) },
                    )
                }
            }

            Spacer(Modifier.height(4.dp))

            // Сцены 1..8
            Text("Сцены", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (1..8).forEach { n ->
                    FilterChip(
                        selected = false,
                        onClick = { viewModel.setScene(n) },
                        label = { Text("$n") },
                    )
                }
            }

            if (connection == ru.lampsmart.pro.ble.ConnectionState.CONNECTING) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(12.dp))
                    Text("Подключение по протоколу LampSmart Pro v3…")
                }
            }

            androidx.compose.material3.TextButton(onClick = {
                viewModel.disconnect()
                onBack()
            }) {
                Icon(Icons.Default.Bluetooth, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Отключиться")
            }
        }
    }
}
