package io.github.raam989.wallpaperchanger

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Where the device currently is, judged by the Wi-Fi network. */
enum class Place { HOME, AWAY }

enum class ThemeMode { DARK, LIGHT, SYSTEM }

/** The picture that is on the screen now. */
data class Current(val folder: String, val image: String) {
    val name get() = ImageFolder.name(image)
}

/** Everything the user can configure. */
data class Config(
    val enabled: Boolean = false,
    val homeFolder: String? = null,
    val awayFolder: String? = null,
    val homeNetworks: Set<String> = emptySet(),
    val onSleep: Boolean = true,
    val onWake: Boolean = false,
    val onTimer: Boolean = true,
    val intervalMinutes: Int = 30,
    val homeScreen: Boolean = true,
    val lockScreen: Boolean = true,
    val theme: ThemeMode = ThemeMode.SYSTEM,
) {
    fun folder(place: Place) = if (place == Place.HOME) homeFolder else awayFolder
}

/** Persists the configuration and the rotation history. */
object Settings {
    private lateinit var prefs: SharedPreferences
    private val state = MutableStateFlow(Config())

    val config: StateFlow<Config> = state.asStateFlow()

    private val lookState = MutableStateFlow<Map<String, FolderLook>>(emptyMap())

    /** The look of the pictures, by folder. */
    val looks: StateFlow<Map<String, FolderLook>> = lookState.asStateFlow()

    private val currentState = MutableStateFlow<Current?>(null)
    val current: StateFlow<Current?> = currentState.asStateFlow()

    private val latestState = MutableStateFlow<String?>(null)

    /** The newest public version GitHub reported, whether or not it is newer than this one. */
    val latestVersion: StateFlow<String?> = latestState.asStateFlow()

    @Synchronized
    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)
        val defaults = Config()
        state.value = Config(
            enabled = prefs.getBoolean("enabled", defaults.enabled),
            homeFolder = prefs.getString("homeFolder", null),
            awayFolder = prefs.getString("awayFolder", null),
            homeNetworks = prefs.getStringSet("homeNetworks", null)?.toSet().orEmpty(),
            onSleep = prefs.getBoolean("onSleep", defaults.onSleep),
            onWake = prefs.getBoolean("onWake", defaults.onWake),
            onTimer = prefs.getBoolean("onTimer", defaults.onTimer),
            intervalMinutes = prefs.getInt("intervalMinutes", defaults.intervalMinutes),
            homeScreen = prefs.getBoolean("homeScreen", defaults.homeScreen),
            lockScreen = prefs.getBoolean("lockScreen", defaults.lockScreen),
            theme = named<ThemeMode>(prefs.getString("theme", null)) ?: defaults.theme,
        )
        lookState.value = prefs.all.keys.filter { it.startsWith(LOOK) }
            .associate { it.removePrefix(LOOK) to readLook(prefs.getString(it, null).orEmpty()) }
        val folder = prefs.getString("currentFolder", null)
        val image = prefs.getString("currentImage", null)
        latestState.value = prefs.getString("latestVersion", null)
        if (folder != null && image != null) currentState.value = Current(folder, image)
    }

    @Synchronized
    fun update(change: (Config) -> Config) {
        val new = change(state.value)
        prefs.edit {
            putBoolean("enabled", new.enabled)
            putString("homeFolder", new.homeFolder)
            putString("awayFolder", new.awayFolder)
            putStringSet("homeNetworks", new.homeNetworks)
            putBoolean("onSleep", new.onSleep)
            putBoolean("onWake", new.onWake)
            putBoolean("onTimer", new.onTimer)
            putInt("intervalMinutes", new.intervalMinutes)
            putBoolean("homeScreen", new.homeScreen)
            putBoolean("lockScreen", new.lockScreen)
            putString("theme", new.theme.name)
        }
        state.value = new
    }

    fun setCurrent(new: Current) {
        prefs.edit {
            putString("currentFolder", new.folder)
            putString("currentImage", new.image)
        }
        currentState.value = new
    }

    fun setLatestVersion(version: String) {
        prefs.edit { putString("latestVersion", version) }
        latestState.value = version
    }

    var lastUpdateCheck: Long
        get() = prefs.getLong("lastUpdateCheck", 0)
        set(value) = prefs.edit { putLong("lastUpdateCheck", value) }

    fun look(folder: String): FolderLook = lookState.value[folder] ?: FolderLook()

    @Synchronized
    fun updateLook(folder: String, change: (FolderLook) -> FolderLook) {
        val new = change(look(folder))
        prefs.edit { putString(LOOK + folder, writeLook(new)) }
        lookState.value += folder to new
    }

    private fun writeLook(look: FolderLook): String = JSONObject().apply {
        put("fit", look.look.fit.name)
        put("bars", look.look.bars.name)
        put("excluded", JSONArray(look.excluded))
        put("own", JSONObject().apply {
            for ((image, own) in look.own) {
                put(image, JSONObject().putOpt("fit", own.fit?.name).putOpt("bars", own.bars?.name))
            }
        })
    }.toString()

    private fun readLook(text: String): FolderLook = try {
        val json = JSONObject(text)
        val excluded = json.optJSONArray("excluded") ?: JSONArray()
        val own = json.optJSONObject("own") ?: JSONObject()
        FolderLook(
            look = Look(named<Fit>(json.optString("fit")) ?: Fit.FILL, named<Bars>(json.optString("bars")) ?: Bars.BLUR),
            excluded = (0 until excluded.length()).map { excluded.getString(it) }.toSet(),
            own = own.keys().asSequence().associateWith { image ->
                val single = own.getJSONObject(image)
                OwnLook(named<Fit>(single.optString("fit")), named<Bars>(single.optString("bars")))
            },
        )
    } catch (e: JSONException) {
        FolderLook()
    }

    private inline fun <reified T : Enum<T>> named(name: String?): T? = enumValues<T>().find { it.name == name }

    private const val LOOK = "look:"

    /** The place the current wallpaper was chosen for, kept across restarts. */
    var lastPlace: Place?
        get() = prefs.getString("lastPlace", null)?.let { name -> Place.entries.find { it.name == name } }
        set(value) = prefs.edit { putString("lastPlace", value?.name) }

    /** Images already shown in the current round of the given folder. */
    fun shown(folder: String): Set<String> =
        prefs.getStringSet("shown:$folder", null)?.toSet().orEmpty()

    fun setShown(folder: String, images: Set<String>) =
        prefs.edit { putStringSet("shown:$folder", images) }

    fun lastImage(folder: String): String? = prefs.getString("last:$folder", null)

    fun setLastImage(folder: String, image: String) =
        prefs.edit { putString("last:$folder", image) }
}
