package io.github.raam989.wallpaperchanger

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** The pictures of one folder: which ones are used, and how they are shown. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderScreen(place: Place, device: Device, actions: Actions, modifier: Modifier, onBack: () -> Unit) {
    val config by Settings.config.collectAsStateWithLifecycle()
    val looks by Settings.looks.collectAsStateWithLifecycle()
    val current by Settings.current.collectAsStateWithLifecycle()
    val folder = config.folder(place)
    val images = device.images[folder].orEmpty()
    val look = looks[folder] ?: FolderLook()
    var picked by rememberSaveable(folder) { mutableStateOf<String?>(null) }

    BoxWithConstraints(modifier) {
        val wide = maxWidth >= 700.dp
        val compact = maxWidth < 560.dp
        val side = if (wide) 28.dp else 16.dp
        Column(Modifier.fillMaxSize().padding(start = side, end = side, top = 20.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 14.dp),
            ) {
                IconButton(onBack) {
                    Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back), tint = palette.text)
                }
                PageTitle(
                    stringResource(if (place == Place.HOME) R.string.pictures_home else R.string.pictures_away),
                    folder?.let(ImageFolder::label).orEmpty(), Modifier.weight(1f),
                )
                SmallButton(stringResource(R.string.change_folder)) { actions.chooseFolder(place) }
            }
            if (folder == null || !device.loaded) return@Column
            if (images.isEmpty()) {
                val lost = folder !in device.images
                Warning(stringResource(if (lost) R.string.problem_folder_lost else R.string.problem_folder_empty))
                return@Column
            }
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                // Next to the grid there is always a picture open, start with the current one.
                val opened = picked?.takeIf { it in images }
                    ?: if (wide) current?.takeIf { it.folder == folder && it.image in images }?.image ?: images.first() else null

                LazyVerticalGrid(
                    columns = GridCells.Adaptive(if (compact) 104.dp else 140.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                ) {
                    item(key = "head", span = { GridItemSpan(maxLineSpan) }) { FolderHead(folder, look, images, compact) }
                    items(images, key = { "image:$it" }) { image ->
                        PictureTile(folder, image, look, image == opened) { picked = image }
                    }
                }
                if (wide && opened != null) {
                    Card(modifier = Modifier.width(320.dp).verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
                        PictureSettings(folder, opened, look)
                    }
                }
                if (!wide && opened != null) {
                    ModalBottomSheet(
                        onDismissRequest = { picked = null },
                        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                        containerColor = palette.panel, contentColor = palette.text,
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
                        ) { PictureSettings(folder, opened, look) }
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderHead(folder: String, look: FolderLook, images: List<String>, compact: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(bottom = 4.dp)) {
        Card(stringResource(R.string.look_all)) {
            val pick = { fit: Fit -> Settings.updateLook(folder) { it.copy(look = it.look.copy(fit = fit)) } }
            if (compact) {
                OptionGrid(fitNames(), look.look.fit, columns = 3, onPick = pick)
            } else {
                Segmented(fitNames(), look.look.fit, stringResource(R.string.look_all), Modifier.fillMaxWidth(), onPick = pick)
            }
            if (look.look.fit.leavesGaps) {
                GroupTitle(stringResource(R.string.bars_title))
                Segmented(barNames(), look.look.bars, stringResource(R.string.bars_title), Modifier.fillMaxWidth()) { bars ->
                    Settings.updateLook(folder) { it.copy(look = it.look.copy(bars = bars)) }
                }
            }
        }
        Text(
            stringResource(R.string.images_used, (images - look.excluded).size, images.size),
            fontSize = 16.sp, fontWeight = FontWeight.Bold, color = palette.text,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SmallButton(stringResource(R.string.select_all), Modifier.weight(1f)) {
                Settings.updateLook(folder) { it.copy(excluded = emptySet()) }
            }
            SmallButton(stringResource(R.string.select_none), Modifier.weight(1f)) {
                Settings.updateLook(folder) { it.copy(excluded = images.toSet()) }
            }
        }
    }
}

@Composable
private fun PictureTile(folder: String, image: String, look: FolderLook, opened: Boolean, onOpen: () -> Unit) {
    val used = image !in look.excluded
    val name = ImageFolder.name(image)
    val useText = stringResource(R.string.use_picture, name)
    Box(Modifier.aspectRatio(1.5f)) {
        Thumb(
            folder, image, alpha = if (used) 1f else 0.28f,
            modifier = Modifier.fillMaxSize()
                .border(2.dp, if (opened) palette.accent else palette.border, ButtonShape)
                .clip(ButtonShape).clickable(role = Role.Button, onClick = onOpen)
                .semantics { contentDescription = name },
        )
        val own = look.own[image]?.fit
        if (own != null) {
            Text(
                fitNames().first { it.first == own }.second,
                fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.accentText,
                modifier = Modifier.align(Alignment.BottomStart).padding(7.dp)
                    .background(palette.background, RoundedCornerShape(6.dp)).padding(horizontal = 7.dp, vertical = 2.dp),
            )
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.align(Alignment.TopEnd).size(48.dp)
                .toggleable(used, role = Role.Checkbox) { Settings.updateLook(folder) { it.toggled(image) } }
                .semantics { contentDescription = useText },
        ) {
            val shape = RoundedCornerShape(7.dp)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(26.dp).background(if (used) palette.accent else palette.background, shape)
                    .border(2.dp, if (used) palette.accent else palette.grey, shape),
            ) {
                if (used) Icon(painterResource(R.drawable.ic_check), null, tint = palette.onAccent, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** Preview and settings of a single picture. */
@Composable
private fun PictureSettings(folder: String, image: String, look: FolderLook) {
    val own = look.own[image] ?: OwnLook()
    val result = look.of(image)
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        ScreenPreview(folder, image, result, stringResource(R.string.preview), Modifier.heightIn(max = 300.dp))
    }
    Text(ImageFolder.name(image), fontSize = 16.sp, fontWeight = FontWeight.Bold)
    OnOffRow(stringResource(R.string.used), image !in look.excluded) {
        Settings.updateLook(folder) { it.toggled(image) }
    }
    GroupTitle(stringResource(R.string.look_one))
    val options = listOf<Pair<Fit?, String>>(null to stringResource(R.string.fit_same)) + fitNames()
    OptionGrid(options, own.fit, columns = 2) { fit ->
        // Back to "same as the others" also clears the setting of the gaps.
        val new = if (fit == null) OwnLook() else own.copy(fit = fit)
        Settings.updateLook(folder) { it.withOwn(image, new) }
    }
    if (result.fit.leavesGaps) {
        GroupTitle(stringResource(R.string.bars_title))
        Segmented(barNames(), result.bars, stringResource(R.string.bars_title), Modifier.fillMaxWidth()) { bars ->
            Settings.updateLook(folder) { it.withOwn(image, own.copy(bars = bars)) }
        }
    }
}
