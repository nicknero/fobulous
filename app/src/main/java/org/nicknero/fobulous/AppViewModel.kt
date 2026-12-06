package org.nicknero.fobulous

import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.AndroidViewModel

/** Where the user is. A simple back stack; Home is always at the bottom. */
sealed interface Screen {
    data object Home : Screen
    data class Show(val id: String) : Screen
    /** [id] null means a new card. [draft] prefills the form, for example after a scan. */
    data class Edit(val id: String?, val draft: Draft? = null) : Screen
    data object Deleted : Screen
    data object HowItWorks : Screen
    data object WhatsNew : Screen
    data object Backup : Screen
}

data class Draft(val number: String, val type: CodeType, val note: String? = null)

enum class SortOrder(val label: String) { MOST_USED("Most used"), A_TO_Z("A to Z"), RECENT("Recently used") }

/** A message for the snackbar, with an optional action such as Undo. */
data class Notice(val text: String, val action: String? = null, val onAction: (() -> Unit)? = null)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    val store = CardStore(app)
    private val prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE)

    val stack = mutableStateListOf<Screen>(Screen.Home)
    val screen: Screen get() = stack.last()

    var sort by mutableStateOf(
        SortOrder.entries.firstOrNull { it.name == prefs.getString("sort", null) } ?: SortOrder.MOST_USED
    )
        private set

    var notice by mutableStateOf<Notice?>(null)

    fun go(s: Screen) {
        stack.add(s)
    }

    fun back(): Boolean {
        if (stack.size <= 1) return false
        stack.removeAt(stack.lastIndex)
        return true
    }

    /** Replace the current screen, for example Edit to Show after saving. */
    fun replace(s: Screen) {
        stack[stack.lastIndex] = s
    }

    fun home() {
        stack.clear(); stack.add(Screen.Home)
    }

    fun setSortOrder(s: SortOrder) {
        sort = s
        prefs.edit().putString("sort", s.name).apply()
    }

    fun card(id: String): Card? = store.cards.value.firstOrNull { it.id == id }

    // ---- The 3D flight between the wheel and the card screen ----

    /** The card the wheel faces, kept so the wheel comes back to it even after re-sorting. */
    var carouselFocusId by mutableStateOf<String?>(null)

    /** Where the front card of the wheel sits, in window pixels. The card flies from and to here. */
    var cardOrigin by mutableStateOf<androidx.compose.ui.geometry.Rect?>(null)

    /** True while a card is flying in or out, so Home stays drawn underneath. */
    var cardTransition by mutableStateOf(false)
        private set

    /** The card that is in flight. The wheel leaves its spot empty. */
    var flyingId by mutableStateOf<String?>(null)
        private set

    private var animateEntry = false

    /** Opens a card. With [from], the card zooms up from that spot on the wheel. */
    fun open(id: String, from: androidx.compose.ui.geometry.Rect? = null) {
        carouselFocusId = id
        cardOrigin = from
        animateEntry = from != null
        cardTransition = from != null
        flyingId = if (from != null) id else null
        store.change(id) { it.copy(useCount = it.useCount + 1, lastUsedAt = System.currentTimeMillis()) }
        go(Screen.Show(id))
        refreshShortcuts()
    }

    /** True once per open: whether the card screen should play the zoom-up. */
    fun consumeEntry(): Boolean = animateEntry.also { animateEntry = false }

    fun endCardTransition() {
        cardTransition = false
        flyingId = null
    }

    fun beginCardClose(id: String) {
        carouselFocusId = id
        cardTransition = true
        flyingId = id
    }

    fun finishCardClose() {
        back()
        endCardTransition()
    }

    /** From a home-screen shortcut: show the card on top of Home. */
    fun openFromShortcut(id: String) {
        val c = card(id)
        home()
        if (c == null || c.deletedAt != null) {
            notice = Notice("That card isn't in Fobulous anymore.")
        } else open(id)
    }

    fun save(card: Card) {
        store.upsert(card)
        refreshShortcuts()
    }

    fun togglePin(id: String) = store.change(id) { it.copy(pinned = !it.pinned) }

    fun delete(id: String) {
        val c = card(id) ?: return
        store.change(id) { it.copy(deletedAt = System.currentTimeMillis()) }
        refreshShortcuts()
        ShortcutManagerCompat.disableShortcuts(getApplication(), listOf(id), "This card was deleted.")
        notice = Notice("Moved ${c.name} to Recently deleted", "Undo") { restore(id) }
    }

    fun restore(id: String) {
        store.change(id) { it.copy(deletedAt = null) }
        ShortcutManagerCompat.enableShortcuts(getApplication(), listOf(shortcutFor(card(id) ?: return)))
        refreshShortcuts()
    }

    fun deleteForever(id: String) {
        store.purge(id)
        CustomLogos.delete(getApplication(), id)
        ShortcutManagerCompat.removeLongLivedShortcuts(getApplication(), listOf(id))
    }

    // ---- Home screen shortcuts ----

    private fun shortcutFor(c: Card): ShortcutInfoCompat {
        val ctx: Context = getApplication()
        val intent = Intent(ctx, MainActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .putExtra(MainActivity.EXTRA_CARD_ID, c.id)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return ShortcutInfoCompat.Builder(ctx, c.id)
            .setShortLabel(c.name.take(24).ifBlank { "Card" })
            .setLongLabel(c.name.ifBlank { "Card" })
            .setIcon(IconCompat.createWithAdaptiveBitmap(initialIcon(c)))
            .setIntent(intent)
            .build()
    }

    /** Long-press the app icon: the four most used cards. */
    fun refreshShortcuts() {
        val ctx: Context = getApplication()
        val top = store.cards.value
            .filter { it.deletedAt == null && it.useCount > 0 }
            .sortedWith(compareByDescending<Card> { it.useCount }.thenByDescending { it.lastUsedAt })
            .take(4)
        try {
            ShortcutManagerCompat.setDynamicShortcuts(ctx, top.map(::shortcutFor))
        } catch (_: Exception) {
            // Launchers may rate-limit; shortcuts are a convenience only.
        }
    }

    /** Returns false if the launcher can't pin shortcuts. */
    fun pinToHomeScreen(id: String): Boolean {
        val c = card(id) ?: return false
        val ctx: Context = getApplication()
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(ctx)) return false
        return ShortcutManagerCompat.requestPinShortcut(ctx, shortcutFor(c), null)
    }

    private fun initialIcon(c: Card): Bitmap {
        val size = 216 // adaptive icon: 108dp at 2x, safe zone is the middle 66%
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(c.color.toInt())
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = size * 0.36f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val letter = c.name.trim().firstOrNull()?.uppercase() ?: "#"
        val y = size / 2f - (p.descent() + p.ascent()) / 2f
        canvas.drawText(letter, size / 2f, y, p)
        return bmp
    }
}
