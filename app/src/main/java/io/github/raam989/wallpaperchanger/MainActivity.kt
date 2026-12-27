package io.github.raam989.wallpaperchanger

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS
import android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS
import android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.location.LocationManagerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Something the user still has to allow. */
enum class Need { LOCATION, LOCATION_ON, BACKGROUND, NOTIFICATIONS, BATTERY }

/** Facts read from the system each time the app comes to the front. */
data class Device(
    /** False until the folders were read for the first time. */
    val loaded: Boolean = false,
    val needs: List<Need> = emptyList(),
    val wifiName: String? = null,
    /** The pictures of the chosen folders. A folder that cannot be read is missing. */
    val images: Map<String, List<String>> = emptyMap(),
)

/** What the screens can ask the system for. */
interface Actions {
    fun enable(on: Boolean)
    fun chooseFolder(place: Place)
    fun addCurrentWifi()
    fun allow(need: Need)
    fun changeNow()
}

class MainActivity : ComponentActivity(), Actions {
    private var choosing = Place.HOME
    private var asked: Need? = null
    private var askedAt = 0L
    private var reading: Job? = null

    private val pickFolder = registerForActivityResult(OpenDocumentTree()) { uri ->
        if (uri != null) folderChosen(choosing, uri)
    }

    private val askPermission = registerForActivityResult(RequestMultiplePermissions()) { result ->
        // After repeated refusals Android answers at once without asking. Then only
        // its settings page helps.
        val refused = result.isNotEmpty() && result.values.none { it }
        if (refused && SystemClock.elapsedRealtime() - askedAt < NOT_ASKED) {
            open(Intent(ACTION_APPLICATION_DETAILS_SETTINGS, packageUri()))
        }
        asked = null
        refresh()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Settings.init(this)
        savedInstanceState?.getString("choosing")?.let { choosing = Place.valueOf(it) }
        enableEdgeToEdge()
        setContent {
            val config by Settings.config.collectAsStateWithLifecycle()
            val facts by device.collectAsStateWithLifecycle()
            val dark = when (config.theme) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }
            LaunchedEffect(dark) {
                val bars = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(bars, bars)
            }
            AppTheme(dark) {
                App(facts, this)
            }
        }
        lifecycleScope.launch { followLook() }
    }

    override fun enable(on: Boolean) {
        Settings.update { it.copy(enabled = on) }
        refresh()
    }

    override fun chooseFolder(place: Place) {
        choosing = place
        runCatching { pickFolder.launch(Settings.config.value.folder(place)?.let(ImageFolder::start)) }
            .onFailure { Log.w(TAG, "No folder picker", it) }
    }

    /** When the look of the picture on the screen is edited, show the result. */
    private suspend fun followLook() {
        var seen: Pair<Current?, Look?>? = null
        combine(Settings.current, Settings.looks) { current, looks ->
            current to current?.let { (looks[it.folder] ?: FolderLook()).of(it.image) }
        }.distinctUntilChanged().collectLatest { now ->
            val before = seen
            seen = now
            if (before == null || before.first != now.first || !Settings.config.value.enabled) return@collectLatest
            delay(700)
            lifecycleScope.launch { Rotator.reapply(this@MainActivity, "look") }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("choosing", choosing.name)
    }

    override fun onResume() {
        super.onResume()
        refresh()
        lifecycleScope.launch { Updates.check() }
    }

    /** Coming back from the quick settings or a dialog: the Wi-Fi or a permission may have changed. */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) device.update { it.copy(needs = needs(), wifiName = WifiWatcher.readSsid(this)) }
    }

    private fun refresh() {
        RotationService.sync(this, fromScreen = true)
        val config = Settings.config.value
        reading?.cancel()
        reading = lifecycleScope.launch {
            val images = withContext(Dispatchers.IO) {
                listOfNotNull(config.homeFolder, config.awayFolder).distinct().mapNotNull { folder ->
                    runCatching { folder to ImageFolder.list(contentResolver, folder) }.getOrNull()
                }.toMap()
            }
            device.value = Device(true, needs(), WifiWatcher.readSsid(this@MainActivity), images)
        }
    }

    private fun folderChosen(place: Place, uri: Uri) {
        try {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (e: SecurityException) {
            Log.w(TAG, "The folder cannot be kept", e)
            return
        }
        Settings.update {
            if (place == Place.HOME) it.copy(homeFolder = uri.toString()) else it.copy(awayFolder = uri.toString())
        }
        releaseOldFolders()
        refresh()
        // Show the result right away if this folder is the one in use.
        if (Settings.config.value.enabled && Rotator.status.value.place == place) changeNow()
    }

    /** Gives back the access to folders that are not used any more. */
    private fun releaseOldFolders() {
        val used = Settings.config.value.let { setOf(it.homeFolder, it.awayFolder) }
        for (old in contentResolver.persistedUriPermissions) {
            if (old.uri.toString() in used) continue
            runCatching { contentResolver.releasePersistableUriPermission(old.uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
    }

    override fun addCurrentWifi() {
        val name = WifiWatcher.readSsid(this)
        if (name != null) Settings.update { it.copy(homeNetworks = it.homeNetworks + name) }
        refresh()
    }

    override fun changeNow() {
        val name = WifiWatcher.readSsid(this)
        val place = Rotator.status.value.place
            ?: if (name != null && name in Settings.config.value.homeNetworks) Place.HOME else Place.AWAY
        lifecycleScope.launch { Rotator.change(this@MainActivity, place, "manual") }
    }

    // --- Permissions ------------------------------------------------------

    private fun granted(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private fun packageUri() = Uri.fromParts("package", packageName, null)

    private fun needs() = buildList {
        val location = granted(Manifest.permission.ACCESS_FINE_LOCATION)
        if (!location) add(Need.LOCATION)
        val manager = getSystemService(LocationManager::class.java)
        if (location && Build.VERSION.SDK_INT >= 28 && !LocationManagerCompat.isLocationEnabled(manager)) add(Need.LOCATION_ON)
        if (location && Build.VERSION.SDK_INT >= 29 && !granted(Manifest.permission.ACCESS_BACKGROUND_LOCATION)) add(Need.BACKGROUND)
        if (Build.VERSION.SDK_INT >= 33 && !granted(Manifest.permission.POST_NOTIFICATIONS)) add(Need.NOTIFICATIONS)
        if (!getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)) add(Need.BATTERY)
    }

    // The app is sideloaded, and it cannot do its job if the system stops it.
    @SuppressLint("BatteryLife", "InlinedApi")
    override fun allow(need: Need) {
        if (asked != null) return
        when (need) {
            Need.LOCATION -> ask(need, Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            Need.BACKGROUND -> ask(need, Manifest.permission.ACCESS_BACKGROUND_LOCATION)
            Need.NOTIFICATIONS -> ask(need, Manifest.permission.POST_NOTIFICATIONS)
            Need.LOCATION_ON -> open(Intent(ACTION_LOCATION_SOURCE_SETTINGS))
            Need.BATTERY -> open(Intent(ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, packageUri()))
        }
    }

    private fun ask(need: Need, vararg permissions: String) {
        asked = need
        askedAt = SystemClock.elapsedRealtime()
        askPermission.launch(arrayOf(*permissions))
    }

    private fun open(intent: Intent) {
        runCatching { startActivity(intent) }.onFailure { Log.w(TAG, "Cannot open $intent", it) }
    }

    private companion object {
        /** A refusal faster than this (in ms) did not come from a person. */
        const val NOT_ASKED = 400L

        val device = MutableStateFlow(Device())
    }
}
