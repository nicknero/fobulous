package org.nicknero.fobulous

import android.content.Context
import androidx.core.util.AtomicFile
import com.google.zxing.BarcodeFormat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/**
 * Barcode types Fobulous can draw. The enum name is the stable key stored in data and
 * backups; [label] is display text and can change freely.
 */
@Serializable
enum class CodeType(val label: String, val hint: String, val zx: BarcodeFormat, val twoD: Boolean) {
    CODE_128("Code 128", "Most loyalty cards and gym tags", BarcodeFormat.CODE_128, false),
    QR_CODE("QR code", "Store apps and newer cards", BarcodeFormat.QR_CODE, true),
    EAN_13("EAN-13", "13 digits, grocery style", BarcodeFormat.EAN_13, false),
    UPC_A("UPC-A", "12 digits, grocery style", BarcodeFormat.UPC_A, false),
    EAN_8("EAN-8", "8 digits", BarcodeFormat.EAN_8, false),
    UPC_E("UPC-E", "Short 8 digit UPC", BarcodeFormat.UPC_E, false),
    CODE_39("Code 39", "Letters and digits, older cards", BarcodeFormat.CODE_39, false),
    CODE_93("Code 93", "Letters and digits", BarcodeFormat.CODE_93, false),
    CODABAR("Codabar", "Libraries and some memberships", BarcodeFormat.CODABAR, false),
    ITF("ITF", "Interleaved 2 of 5, even number of digits", BarcodeFormat.ITF, false),
    PDF_417("PDF417", "Wide stacked code, some memberships", BarcodeFormat.PDF_417, true),
    AZTEC("Aztec", "Square code, some transit and tickets", BarcodeFormat.AZTEC, true),
    DATA_MATRIX("Data Matrix", "Small square code", BarcodeFormat.DATA_MATRIX, true);

    companion object {
        fun fromZx(format: BarcodeFormat?): CodeType? = entries.firstOrNull { it.zx == format }
        fun fromZxName(name: String?): CodeType? = entries.firstOrNull { it.zx.name == name }
    }
}

@Serializable
data class Card(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val number: String,
    val type: CodeType = CodeType.CODE_128,
    /** ARGB color for the card tile. */
    val color: Long = CardColors.first(),
    val note: String = "",
    /** Store key from [Brands], for the logo. Null means no known store. */
    val brandKey: String? = null,
    /** The user turned the store logo off for this card. */
    val noLogo: Boolean = false,
    /** The user picked their own logo picture; it lives in app storage under this card's id. */
    val customLogo: Boolean = false,
    /** Goes up each time the user's own logo picture changes, so screens redraw it. */
    val logoVersion: Int = 0,
    val pinned: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val lastUsedAt: Long = 0,
    val useCount: Int = 0,
    /** Set when the card is in Recently deleted. */
    val deletedAt: Long? = null,
)

@Serializable
data class Library(
    val app: String = "Fobulous",
    val format: Int = 1,
    val cards: List<Card> = emptyList(),
    /** Users' own logo pictures, by card id, as base64 PNG. */
    val logos: Map<String, String> = emptyMap(),
)

val CardColors: List<Long> = listOf(
    0xFF0F766E, // teal
    0xFF1D4ED8, // blue
    0xFF4338CA, // indigo
    0xFF7E22CE, // purple
    0xFFBE185D, // pink
    0xFFB91C1C, // red
    0xFFC2410C, // orange
    0xFFA16207, // amber
    0xFF15803D, // green
    0xFF334155, // slate
)

fun colorForName(name: String): Long =
    CardColors[Math.floorMod(name.trim().lowercase().hashCode(), CardColors.size)]

const val BIN_DAYS = 90
private const val DAY_MS = 24L * 60 * 60 * 1000

fun Card.daysUntilPurge(now: Long = System.currentTimeMillis()): Int {
    val at = deletedAt ?: return BIN_DAYS
    return (BIN_DAYS - ((now - at) / DAY_MS).toInt()).coerceAtLeast(0)
}

val FobJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    prettyPrint = true
    coerceInputValues = true
}

/** All cards, kept in one JSON file in app storage. Small enough to rewrite on every change. */
class CardStore(context: Context) {
    private val appContext = context.applicationContext
    private val file = AtomicFile(File(context.filesDir, "cards.json"))
    private val _cards = MutableStateFlow(load())
    val cards: StateFlow<List<Card>> = _cards.asStateFlow()

    private fun load(): List<Card> {
        val raw = try {
            file.readFully().decodeToString()
        } catch (e: Exception) {
            return emptyList()
        }
        val lib = try {
            FobJson.decodeFromString<Library>(raw)
        } catch (e: Exception) {
            // Keep the unreadable file aside rather than overwrite it.
            File(file.baseFile.parentFile, "cards.unreadable.json").writeText(raw)
            return emptyList()
        }
        val now = System.currentTimeMillis()
        return lib.cards.filter { it.deletedAt == null || now - it.deletedAt < BIN_DAYS * DAY_MS }
    }

    @Synchronized
    fun update(transform: (List<Card>) -> List<Card>) {
        val next = transform(_cards.value)
        _cards.value = next
        val out = file.startWrite()
        try {
            out.write(FobJson.encodeToString(Library.serializer(), Library(cards = next)).toByteArray())
            file.finishWrite(out)
        } catch (e: Exception) {
            file.failWrite(out)
            throw e
        }
    }

    fun upsert(card: Card) = update { list ->
        if (list.any { it.id == card.id }) list.map { if (it.id == card.id) card else it } else list + card
    }

    fun change(id: String, f: (Card) -> Card) = update { list -> list.map { if (it.id == id) f(it) else it } }

    fun purge(id: String) = update { list -> list.filterNot { it.id == id } }

    /** Backup of the cards that aren't in Recently deleted. */
    fun exportJson(): String {
        val cards = _cards.value.filter { it.deletedAt == null }
        val logos = cards.filter { it.customLogo }
            .mapNotNull { c -> CustomLogos.toBase64(appContext, c.id)?.let { c.id to it } }
            .toMap()
        return FobJson.encodeToString(Library.serializer(), Library(cards = cards, logos = logos))
    }

    data class ImportResult(val added: Int, val skipped: Int)

    /** Adds cards from a backup. Cards already on this phone (same id) are left alone. */
    fun importJson(json: String): ImportResult {
        val lib = FobJson.decodeFromString<Library>(json)
        var added = 0
        var skipped = 0
        update { list ->
            val have = list.associateBy { it.id }
            val incoming = lib.cards.filter { it.deletedAt == null }.mapNotNull { c ->
                if (have[c.id]?.deletedAt == null && have.containsKey(c.id)) {
                    skipped++; null
                } else {
                    added++; c.withBrandMatched()
                }
            }
            incoming.forEach { c -> lib.logos[c.id]?.let { CustomLogos.fromBase64(appContext, c.id, it) } }
            val incomingIds = incoming.map { it.id }.toSet()
            list.filterNot { it.id in incomingIds } + incoming
        }
        return ImportResult(added, skipped)
    }
}
