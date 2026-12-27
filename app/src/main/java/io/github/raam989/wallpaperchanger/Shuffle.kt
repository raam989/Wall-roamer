package io.github.raam989.wallpaperchanger

import kotlin.random.Random

/** The image to show next, and the images shown so far in this round. */
data class Pick(val image: String, val shown: Set<String>)

/**
 * Picks a random image that has not been shown in this round. When every image
 * had its turn a new round starts, never repeating [last] back to back.
 */
fun pickNext(all: List<String>, shown: Set<String>, last: String?, random: Random = Random): Pick? {
    if (all.isEmpty()) return null
    val known = shown.intersect(all.toSet())
    val fresh = all.filterNot { it in known }
    if (fresh.isNotEmpty()) {
        val image = fresh.random(random)
        return Pick(image, known + image)
    }
    val image = all.filter { it != last }.ifEmpty { all }.random(random)
    return Pick(image, setOf(image))
}
