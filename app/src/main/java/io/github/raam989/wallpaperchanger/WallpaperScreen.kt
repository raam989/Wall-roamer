package io.github.raam989.wallpaperchanger

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** The first page: what is on the screen now, and the two folders. */
@Composable
fun WallpaperScreen(
    device: Device, actions: Actions, modifier: Modifier, notice: Boolean, onOpenFolder: (Place) -> Unit,
) {
    val config by Settings.config.collectAsStateWithLifecycle()
    val status by Rotator.status.collectAsStateWithLifecycle()
    BoxWithConstraints(modifier) {
        val wide = maxWidth >= 640.dp
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.verticalScroll(rememberScrollState())
                .padding(horizontal = if (wide) 28.dp else 16.dp, vertical = 24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PageTitle(stringResource(R.string.page_wallpaper), placeText(config, status, device), Modifier.weight(1f))
                if (wide) Text(stringResource(R.string.running), fontSize = 16.sp, color = palette.text)
                OnOff(stringResource(R.string.running), config.enabled, accent = true, onChange = actions::enable)
            }
            // Without a sidebar the notice would stay hidden at the end of the settings.
            if (notice) UpdateButton()
            if (device.needs.isNotEmpty()) NeedsCard(device.needs, actions)
            CurrentCard(config, status, device, wide, actions)
            GroupTitle(stringResource(R.string.folders))
            if (wide) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    for (place in Place.entries) {
                        FolderCard(place, config, status, device, actions, Modifier.weight(1f), onOpenFolder)
                    }
                }
            } else {
                for (place in Place.entries) {
                    FolderCard(place, config, status, device, actions, Modifier, onOpenFolder)
                }
            }
        }
    }
}

@Composable
private fun placeText(config: Config, status: Status, device: Device): String {
    if (!config.enabled) return stringResource(R.string.status_off)
    val place = when (status.place) {
        Place.HOME -> stringResource(R.string.status_home)
        Place.AWAY -> stringResource(R.string.status_away)
        null -> stringResource(R.string.status_waiting)
    }
    return if (device.wifiName == null) place else "$place · ${device.wifiName}"
}

@Composable
private fun CurrentCard(config: Config, status: Status, device: Device, wide: Boolean, actions: Actions) = Card {
    val current by Settings.current.collectAsStateWithLifecycle()
    val looks by Settings.looks.collectAsStateWithLifecycle()
    val shown = current
    val look = shown?.let { looks[it.folder] } ?: FolderLook()

    @Composable
    fun picture(modifier: Modifier) {
        if (shown == null) {
            Box(modifier.height(140.dp).background(palette.track, ButtonShape), contentAlignment = Alignment.Center) {
                Hint(stringResource(R.string.status_ready), Modifier.padding(16.dp))
            }
        } else {
            ScreenPreview(
                shown.folder, shown.image, look.of(shown.image), stringResource(R.string.preview_current), modifier,
            )
        }
    }

    @Composable
    fun details(modifier: Modifier) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            GroupTitle(stringResource(R.string.now_shown))
            if (shown != null) {
                Text(shown.name, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold)
                Detail(stringResource(R.string.folder), ImageFolder.label(shown.folder))
            }
            Detail(stringResource(R.string.next_change), nextText(config))
            val images = shown?.let { device.images[it.folder] }
            if (shown != null && images != null) {
                // Counts again after every change, and when pictures are left out.
                val (seen, all) = remember(status.changes, shown, look.excluded, images) {
                    val used = images - look.excluded
                    Settings.shown(shown.folder).intersect(used.toSet()).size to used.size
                }
                if (all > 0) {
                    Detail(stringResource(R.string.this_round), stringResource(R.string.round_count, seen, all))
                    Box(Modifier.fillMaxWidth().height(6.dp).clip(ButtonShape).background(palette.track)) {
                        Box(Modifier.fillMaxWidth(seen.toFloat() / all).fillMaxHeight().background(palette.accent))
                    }
                }
            }
            status.problem?.let { Warning(stringResource(it.text())) }
            if (config.enabled && status.networkHidden) Warning(stringResource(R.string.wifi_hidden))
            MainButton(stringResource(R.string.change_now), Modifier.fillMaxWidth(), actions::changeNow)
        }
    }

    if (wide) {
        Row(horizontalArrangement = Arrangement.spacedBy(22.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { picture(Modifier.heightIn(max = 340.dp)) }
            details(Modifier.weight(1f))
        }
    } else {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { picture(Modifier.heightIn(max = 300.dp)) }
        details(Modifier.fillMaxWidth())
    }
}

@Composable
private fun Detail(name: String, value: String) = Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    Hint(name, Modifier.width(116.dp))
    Text(value, fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.weight(1f))
}

@Composable
private fun nextText(config: Config): String {
    if (!config.enabled) return stringResource(R.string.next_off)
    val times = buildList {
        if (config.onSleep) add(stringResource(R.string.when_sleep))
        if (config.onWake) add(stringResource(R.string.when_wake))
        if (config.onTimer) add(intervalText(config.intervalMinutes))
    }
    return if (times.isEmpty()) stringResource(R.string.next_never) else times.joinToString("\n")
}

@Composable
fun intervalText(minutes: Int): String =
    if (minutes < 60) pluralStringResource(R.plurals.every_minutes, minutes, minutes)
    else pluralStringResource(R.plurals.every_hours, minutes / 60, minutes / 60)

fun Place.title(): Int = if (this == Place.HOME) R.string.folder_home else R.string.folder_away

@Composable
private fun FolderCard(
    place: Place, config: Config, status: Status, device: Device, actions: Actions,
    modifier: Modifier, onOpen: (Place) -> Unit,
) {
    val looks by Settings.looks.collectAsStateWithLifecycle()
    val folder = config.folder(place)
    val images = device.images[folder]
    val active = config.enabled && status.place == place
    Card(
        stringResource(place.title()), modifier, active,
        aside = {
            if (active) {
                Text("● " + stringResource(R.string.active_now), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = palette.ok)
            }
        },
    ) {
        if (folder == null) {
            Hint(stringResource(R.string.folder_none))
            Hint(stringResource(R.string.folder_hint))
            SmallButton(stringResource(R.string.choose_folder), Modifier.fillMaxWidth()) { actions.chooseFolder(place) }
            return@Card
        }
        val excluded = looks[folder]?.excluded.orEmpty()
        val used = images.orEmpty() - excluded
        if (used.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (index in 0 until 4) {
                    val image = used.getOrNull(index)
                    if (image == null) Spacer(Modifier.weight(1f)) else Thumb(folder, image, Modifier.weight(1f).aspectRatio(1.6f))
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(ImageFolder.label(folder), fontSize = 15.sp, lineHeight = 21.sp)
                if (images == null) {
                    if (device.loaded) Warning(stringResource(R.string.problem_folder_lost))
                } else Hint(stringResource(R.string.images_used, used.size, images.size))
            }
            SmallButton(stringResource(R.string.pictures)) { onOpen(place) }
        }
    }
}

@Composable
fun Thumb(folder: String, image: String, modifier: Modifier, alpha: Float = 1f) {
    val thumb = rememberThumb(folder, image, side = 240)
    val bitmap = remember(thumb) { thumb?.bitmap?.asImageBitmap() }
    Box(modifier.clip(ButtonShape).background(palette.track)) {
        if (bitmap != null) {
            Image(bitmap, contentDescription = null, contentScale = ContentScale.Crop, alpha = alpha, modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
fun NeedsCard(needs: List<Need>, actions: Actions) = Card(stringResource(R.string.permissions)) {
    for (need in needs) {
        val (title, why) = when (need) {
            Need.LOCATION -> R.string.perm_location to R.string.perm_location_why
            Need.LOCATION_ON -> R.string.perm_location_on to R.string.perm_location_on_why
            Need.BACKGROUND -> R.string.perm_background to R.string.perm_background_why
            Need.NOTIFICATIONS -> R.string.perm_notifications to R.string.perm_notifications_why
            Need.BATTERY -> R.string.perm_battery to R.string.perm_battery_why
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(title), fontSize = 16.sp)
                Hint(stringResource(why))
            }
            SmallButton(stringResource(if (need == Need.LOCATION_ON) R.string.turn_on else R.string.allow)) { actions.allow(need) }
        }
    }
}
