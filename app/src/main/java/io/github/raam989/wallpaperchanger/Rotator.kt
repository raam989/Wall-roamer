package io.github.raam989.wallpaperchanger

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

const val TAG = "WallpaperChanger"

enum class Problem { NO_FOLDER, FOLDER_LOST, FOLDER_EMPTY, ALL_EXCLUDED, NO_TARGET, IMAGE_FAILED }

/** What the app is doing right now, shown on the main screen. */
data class Status(
    val place: Place? = null,
    /** On Wi-Fi, but Android does not reveal which one. */
    val networkHidden: Boolean = false,
    val problem: Problem? = null,
    /** Grows with every successful change. */
    val changes: Int = 0,
)

/** Chooses the next image and sets it. Shared by the service and the screen. */
object Rotator {
    private const val MAX_TRIES = 5
    private val mutex = Mutex()
    private val state = MutableStateFlow(Status())
    val status: StateFlow<Status> = state.asStateFlow()

    fun setNetwork(place: Place?, hidden: Boolean) =
        state.update { it.copy(place = place, networkHidden = hidden) }

    suspend fun change(context: Context, place: Place, reason: String) = mutex.withLock {
        withContext(Dispatchers.IO) {
            val problem = changeNow(context.applicationContext, place, reason)
            state.update { it.copy(problem = problem, changes = if (problem == null) it.changes + 1 else it.changes) }
        }
    }

    /** Sets the current picture again, after its look or the orientation changed. */
    suspend fun reapply(context: Context, reason: String): Int = mutex.withLock {
        withContext(Dispatchers.IO) {
            val current = Settings.current.value
            val done = current != null && set(context.applicationContext, current)
            Log.i(TAG, "reapplied ${current?.name} reason=$reason done=$done")
        }
    }

    private fun changeNow(context: Context, place: Place, reason: String): Problem? {
        val config = Settings.config.value
        if (!config.homeScreen && !config.lockScreen) return Problem.NO_TARGET
        val folder = config.folder(place) ?: return Problem.NO_FOLDER
        val images = try {
            ImageFolder.list(context.contentResolver, folder)
        } catch (e: Exception) {
            Log.w(TAG, "Cannot read folder", e)
            return Problem.FOLDER_LOST
        }
        if (images.isEmpty()) return Problem.FOLDER_EMPTY
        val usable = images - Settings.look(folder).excluded
        if (usable.isEmpty()) return Problem.ALL_EXCLUDED

        // A damaged picture should not stop the rotation, so try a few others.
        repeat(MAX_TRIES) {
            val pick = pickNext(usable, Settings.shown(folder), Settings.lastImage(folder)) ?: return Problem.FOLDER_EMPTY
            Settings.setShown(folder, pick.shown)
            Settings.setLastImage(folder, pick.image)
            val next = Current(folder, pick.image)
            if (set(context, next)) {
                Settings.lastPlace = place
                Settings.setCurrent(next)
                Log.i(TAG, "applied ${next.name} place=$place reason=$reason")
                return null
            }
        }
        return Problem.IMAGE_FAILED
    }

    private fun set(context: Context, picture: Current): Boolean {
        val config = Settings.config.value
        val look = Settings.look(picture.folder).of(picture.image)
        return try {
            val uri = ImageFolder.imageUri(picture.folder, picture.image)
            WallpaperSetter.apply(context, uri, look, config.homeScreen, config.lockScreen)
            true
        } catch (e: Exception) {
            Log.w(TAG, "Cannot set image", e)
            false
        } catch (e: OutOfMemoryError) {
            Log.w(TAG, "Image too large", e)
            false
        }
    }
}
