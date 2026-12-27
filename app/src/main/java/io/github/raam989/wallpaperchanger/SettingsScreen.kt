package io.github.raam989.wallpaperchanger

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.abs
import kotlin.math.roundToInt

private val QUICK = listOf(5, 15, 30, 60)
private val INTERVALS = listOf(5, 10, 15, 20, 30, 45, 60, 120, 180, 360, 720, 1440)

@Composable
fun SettingsScreen(device: Device, actions: Actions, modifier: Modifier, footer: Boolean) {
    val config by Settings.config.collectAsStateWithLifecycle()
    BoxWithConstraints(modifier) {
        val wide = maxWidth >= 640.dp
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.verticalScroll(rememberScrollState())
                .padding(horizontal = if (wide) 28.dp else 16.dp, vertical = 24.dp),
        ) {
            PageTitle(stringResource(R.string.page_settings), stringResource(R.string.settings_hint))
            if (wide) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        WhenCard(config)
                        WhereCard(config)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        WifiCard(config, device, actions)
                        ThemeCard(config)
                        PermissionsCard(device, actions)
                    }
                }
            } else {
                WhenCard(config)
                WhereCard(config)
                WifiCard(config, device, actions)
                ThemeCard(config)
                PermissionsCard(device, actions)
            }
            // Without a sidebar this is the place for the support button and the version.
            if (footer) Footer(Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
private fun WhenCard(config: Config) = Card(stringResource(R.string.when_title)) {
    OnOffRow(stringResource(R.string.when_sleep), config.onSleep) { on -> Settings.update { it.copy(onSleep = on) } }
    OnOffRow(stringResource(R.string.when_wake), config.onWake) { on -> Settings.update { it.copy(onWake = on) } }
    OnOffRow(stringResource(R.string.when_timer), config.onTimer) { on -> Settings.update { it.copy(onTimer = on) } }
    if (!config.onTimer) return@Card

    var other by rememberSaveable { mutableStateOf(config.intervalMinutes !in QUICK) }
    val names = QUICK.map {
        it to if (it < 60) stringResource(R.string.minutes_short, it) else stringResource(R.string.hours_short, it / 60)
    } + (0 to stringResource(R.string.other))
    Segmented(
        names, if (other) 0 else config.intervalMinutes, stringResource(R.string.when_timer), Modifier.fillMaxWidth(),
    ) { minutes ->
        other = minutes == 0
        if (minutes != 0) Settings.update { it.copy(intervalMinutes = minutes) }
    }
    if (!other) return@Card

    val saved = INTERVALS.indices.minBy { abs(INTERVALS[it] - config.intervalMinutes) }.toFloat()
    var position by remember(saved) { mutableFloatStateOf(saved) }
    val label = intervalText(INTERVALS[position.roundToInt()])
    Text(label, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = palette.accentText)
    Slider(
        value = position,
        onValueChange = { position = it },
        onValueChangeFinished = {
            Settings.update { it.copy(intervalMinutes = INTERVALS[position.roundToInt()]) }
        },
        valueRange = 0f..INTERVALS.lastIndex.toFloat(),
        steps = INTERVALS.size - 2,
        modifier = Modifier.semantics { stateDescription = label },
    )
}

@Composable
private fun WhereCard(config: Config) = Card(stringResource(R.string.where)) {
    OnOffRow(stringResource(R.string.where_home), config.homeScreen) { on -> Settings.update { it.copy(homeScreen = on) } }
    OnOffRow(stringResource(R.string.where_lock), config.lockScreen) { on -> Settings.update { it.copy(lockScreen = on) } }
}

@Composable
private fun WifiCard(config: Config, device: Device, actions: Actions) = Card(stringResource(R.string.wifi)) {
    val current = device.wifiName
    if (config.homeNetworks.isEmpty()) Hint(stringResource(R.string.wifi_none))
    for (name in config.homeNetworks.sorted()) {
        val connected = name == current
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(
                painterResource(R.drawable.ic_wifi), contentDescription = null,
                tint = if (connected) palette.ok else palette.grey, modifier = Modifier.size(22.dp),
            )
            Column(Modifier.weight(1f)) {
                Text(name, fontSize = 16.sp)
                if (connected) Text(stringResource(R.string.connected), fontSize = 14.sp, color = palette.ok)
            }
            TextButton({ Settings.update { it.copy(homeNetworks = it.homeNetworks - name) } }, shape = ButtonShape) {
                Text(stringResource(R.string.remove), fontSize = 15.sp, color = palette.danger)
            }
        }
    }
    if (current == null) Hint(stringResource(R.string.wifi_unknown))
    var typing by rememberSaveable { mutableStateOf(false) }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SmallButton(
            stringResource(R.string.wifi_add), Modifier.weight(1f),
            enabled = current != null && current !in config.homeNetworks, onClick = actions::addCurrentWifi,
        )
        SmallButton(stringResource(R.string.wifi_type), Modifier.weight(1f)) { typing = true }
    }
    if (typing) WifiDialog { typing = false }
}

@Composable
private fun WifiDialog(onClose: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.wifi_type_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Hint(stringResource(R.string.wifi_type_hint))
                OutlinedTextField(name, { name = it }, singleLine = true, label = { Text(stringResource(R.string.wifi_name)) })
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val clean = name.trim()
                    Settings.update { it.copy(homeNetworks = it.homeNetworks + clean) }
                    onClose()
                },
                enabled = name.isNotBlank(),
            ) { Text(stringResource(R.string.add)) }
        },
        dismissButton = { TextButton(onClose) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun ThemeCard(config: Config) = Card(stringResource(R.string.theme)) {
    Segmented(
        listOf(
            ThemeMode.DARK to stringResource(R.string.theme_dark),
            ThemeMode.LIGHT to stringResource(R.string.theme_light),
            ThemeMode.SYSTEM to stringResource(R.string.theme_system),
        ),
        config.theme, stringResource(R.string.theme), Modifier.fillMaxWidth(),
    ) { mode -> Settings.update { it.copy(theme = mode) } }
}

@Composable
private fun PermissionsCard(device: Device, actions: Actions) {
    if (device.needs.isNotEmpty()) {
        NeedsCard(device.needs, actions)
    } else {
        Card(
            stringResource(R.string.permissions_title),
            aside = {
                Text("✓ " + stringResource(R.string.all_good), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = palette.ok)
            },
        ) { Hint(stringResource(R.string.permissions_ok_hint)) }
    }
}
