package org.nicknero.fobulous

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory

/**
 * Stores Fobulous knows. A card whose name matches one gets the store's color and, where we have
 * one, its logo. Logos ship inside the app (no internet). [key] is the stable id saved on cards.
 *
 * To add a store: add a line here, and optionally a PNG at assets/brands/<key>.png
 * (transparent background, about 960 px wide). Then add it to README's logo credits.
 */
data class Brand(
    val key: String,
    val name: String,
    val color: Long,
    val aliases: List<String> = emptyList(),
    val hasLogo: Boolean = false,
)

object Brands {
    val all: List<Brand> = listOf(
        Brand("kroger", "Kroger", 0xFF0868B3, listOf("kroger plus", "kroger"), hasLogo = true),
        Brand("target", "Target", 0xFFCC0000, listOf("target circle", "super target", "target"), hasLogo = true),
        Brand("wegmans", "Wegmans", 0xFF5C3A1E, listOf("wegmans shoppers club", "wegmans"), hasLogo = true),
        Brand("amc", "AMC Theatres", 0xFF1F1F1F, listOf("amc stubs", "amc theatres", "amc theaters", "amc"), hasLogo = true),
        Brand("crunch", "Crunch Fitness", 0xFF6D28D9, listOf("crunch fitness", "crunch gym", "crunch")),
    )

    fun byKey(key: String?): Brand? = all.firstOrNull { it.key == key }

    /** Best store for a card name, matching whole words: "AMC Stubs" finds AMC, "Macarons" doesn't. */
    fun match(name: String): Brand? {
        val n = " " + name.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim() + " "
        if (n.isBlank()) return null
        return all
            .flatMap { b -> b.aliases.map { a -> b to a } }
            .filter { (_, a) -> n.contains(" $a ") }
            .maxByOrNull { (_, a) -> a.length }
            ?.first
    }

    private val cache = HashMap<String, Bitmap?>()

    fun logo(context: Context, brand: Brand?): Bitmap? {
        if (brand == null || !brand.hasLogo) return null
        return synchronized(cache) {
            cache.getOrPut(brand.key) {
                try {
                    context.assets.open("brands/${brand.key}.png").use { BitmapFactory.decodeStream(it) }
                } catch (e: Exception) {
                    null
                }
            }
        }
    }
}

/** The store this card shows, unless the user turned the logo off. */
val Card.brand: Brand? get() = if (noLogo) null else Brands.byKey(brandKey)

/** Fills in the store for a card that has none yet. Leaves the user's own choices alone. */
fun Card.withBrandMatched(): Card {
    if (noLogo || brandKey != null) return this
    val b = Brands.match(name) ?: return this
    return copy(brandKey = b.key)
}

/**
 * Logos the user picked from their own pictures (for example one saved from a website).
 * Stored as PNG files in app storage, one per card, and carried inside backup files.
 */
object CustomLogos {
    private const val MAX_SIDE = 480
    private val cache = HashMap<String, Pair<Long, Bitmap?>>()

    private fun file(context: Context, id: String) = java.io.File(context.filesDir, "logos/$id.png")

    /** Shrinks the picture and saves it as this card's logo. */
    fun save(context: Context, id: String, picture: Bitmap) {
        val scale = MAX_SIDE.toFloat() / maxOf(picture.width, picture.height)
        val bmp = if (scale < 1f) {
            Bitmap.createScaledBitmap(picture, (picture.width * scale).toInt().coerceAtLeast(1), (picture.height * scale).toInt().coerceAtLeast(1), true)
        } else picture
        val f = file(context, id)
        f.parentFile?.mkdirs()
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        synchronized(cache) { cache.remove(id) }
    }

    fun load(context: Context, id: String): Bitmap? {
        val f = file(context, id)
        if (!f.exists()) return null
        val stamp = f.lastModified()
        return synchronized(cache) {
            cache[id]?.takeIf { it.first == stamp }?.second
                ?: BitmapFactory.decodeFile(f.path).also { cache[id] = stamp to it }
        }
    }

    fun delete(context: Context, id: String) {
        file(context, id).delete()
        synchronized(cache) { cache.remove(id) }
    }

    fun toBase64(context: Context, id: String): String? {
        val f = file(context, id)
        return if (f.exists()) android.util.Base64.encodeToString(f.readBytes(), android.util.Base64.NO_WRAP) else null
    }

    fun fromBase64(context: Context, id: String, data: String) {
        val bytes = android.util.Base64.decode(data, android.util.Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return // not a picture: skip it
        val f = file(context, id)
        f.parentFile?.mkdirs()
        f.writeBytes(bytes)
        synchronized(cache) { cache.remove(id) }
    }
}

/** The logo a card shows: the user's own picture first, then the known store's, unless logos are off. */
fun Card.logoBitmap(context: Context): Bitmap? = when {
    noLogo -> null
    customLogo -> CustomLogos.load(context, id) ?: Brands.logo(context, brand)
    else -> Brands.logo(context, brand)
}
