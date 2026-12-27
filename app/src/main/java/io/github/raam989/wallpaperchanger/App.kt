package io.github.raam989.wallpaperchanger

import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** The second character asks for a plain sign instead of a red emoji. */
private const val HEART = "\u2665\uFE0E"

private const val SUPPORT_URL = "https://ko-fi.com/twosix989"

enum class Page { WALLPAPER, SETTINGS }

/** The frame of the app: a sidebar on wide screens, a bar at the bottom elsewhere. */
@Composable
fun App(device: Device, actions: Actions) {
    var page by rememberSaveable { mutableStateOf(Page.WALLPAPER) }
    var folder by rememberSaveable { mutableStateOf<Place?>(null) }

    BackHandler(enabled = page != Page.WALLPAPER) { page = Page.WALLPAPER }
    BackHandler(enabled = folder != null) { folder = null }

    fun go(to: Page) {
        page = to
        folder = null
    }

    @Composable
    fun content(modifier: Modifier, sidebar: Boolean) {
        val opened = folder
        when {
            opened != null -> FolderScreen(opened, device, actions, modifier, onBack = { folder = null })
            page == Page.SETTINGS -> SettingsScreen(device, actions, modifier, footer = !sidebar)
            else -> WallpaperScreen(device, actions, modifier, notice = !sidebar, onOpenFolder = { folder = it })
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(palette.background)) {
        if (maxWidth >= 840.dp) {
            Row(Modifier.fillMaxSize()) {
                Sidebar(page, ::go)
                VerticalDivider(color = palette.border)
                content(
                    Modifier.weight(1f).fillMaxHeight()
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.End)),
                    sidebar = true,
                )
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                content(
                    Modifier.weight(1f).fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
                    sidebar = false,
                )
                HorizontalDivider(color = palette.border)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().background(palette.sidebar)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                        .padding(horizontal = 16.dp, vertical = 8.dp).selectableGroup(),
                ) {
                    for (item in Page.entries) {
                        NavItem(item, item == page, Modifier.weight(1f), Arrangement.Center) { go(item) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Sidebar(page: Page, onGo: (Page) -> Unit) {
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxHeight().background(palette.sidebar)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start))
            .width(232.dp).padding(horizontal = 12.dp, vertical = 24.dp),
    ) {
        val accent = palette.accentText
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = accent)) { append("Wall") }
                append("-Roamer")
            },
            fontSize = 19.sp, fontWeight = FontWeight.Bold, color = palette.text,
            modifier = Modifier.padding(start = 12.dp, bottom = 18.dp),
        )
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (item in Page.entries) {
                NavItem(item, item == page, Modifier.fillMaxWidth(), Arrangement.Start) { onGo(item) }
            }
        }
        Spacer(Modifier.weight(1f))
        Footer()
    }
}

/** Opens the download page. Only there while a newer version exists. */
@Composable
fun UpdateButton() {
    val latest by Settings.latestVersion.collectAsStateWithLifecycle()
    val found = latest ?: return
    if (!isNewer(found, BuildConfig.VERSION_NAME)) return
    val browser = LocalUriHandler.current
    MainButton("↓  " + stringResource(R.string.update_available), Modifier.fillMaxWidth()) { browser.open(Updates.PAGE) }
}

private fun UriHandler.open(url: String) {
    runCatching { openUri(url) }.onFailure { Log.w(TAG, "No browser", it) }
}

/** Update notice, Ko-fi button and version, as at the bottom of the Vid-Ripper sidebar. */
@Composable
fun Footer(modifier: Modifier = Modifier) {
    val browser = LocalUriHandler.current
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        UpdateButton()
        SmallButton(HEART + "  " + stringResource(R.string.support), Modifier.fillMaxWidth()) {
            browser.open(SUPPORT_URL)
        }
        Text(
            "v${BuildConfig.VERSION_NAME}\napp by 2six",
            fontSize = 13.sp, lineHeight = 20.sp, textAlign = TextAlign.Center, color = palette.grey,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun NavItem(
    page: Page, selected: Boolean, modifier: Modifier, arrangement: Arrangement.Horizontal, onClick: () -> Unit,
) {
    val (icon, title) = when (page) {
        Page.WALLPAPER -> R.drawable.ic_picture to R.string.page_wallpaper
        Page.SETTINGS -> R.drawable.ic_sliders to R.string.page_settings
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = arrangement,
        modifier = modifier.height(48.dp).clip(ButtonShape)
            .background(if (selected) palette.navSelected else palette.sidebar)
            .selectable(selected, role = Role.Tab, onClick = onClick).padding(horizontal = 14.dp),
    ) {
        Icon(
            painterResource(icon), contentDescription = null,
            tint = if (selected) palette.accentText else palette.grey, modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            stringResource(title), fontSize = 16.sp, color = palette.text, maxLines = 1,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        )
    }
}
