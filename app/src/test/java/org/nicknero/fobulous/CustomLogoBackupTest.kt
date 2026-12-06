package org.nicknero.fobulous

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class CustomLogoBackupTest {
    @Test
    fun ownLogoTravelsInBackup() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val store = CardStore(ctx)
        val card = Card(name = "Crunch Fitness", number = "2207", customLogo = true)
        val pic = Bitmap.createBitmap(1200, 600, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.MAGENTA) }
        CustomLogos.save(ctx, card.id, pic)
        store.upsert(card)

        val saved = CustomLogos.load(ctx, card.id)
        assertNotNull(saved)
        assertEquals(480, saved!!.width) // shrunk to keep storage and backups small

        val backup = store.exportJson()

        // Simulate a new phone: the card and its picture are gone, then restore.
        store.purge(card.id)
        CustomLogos.delete(ctx, card.id)
        assertNull(CustomLogos.load(ctx, card.id))

        val r = store.importJson(backup)
        assertEquals(1, r.added)
        val back = CustomLogos.load(ctx, card.id)
        assertNotNull(back)
        assertEquals(Color.MAGENTA, back!!.getPixel(10, 10))
        assertNotNull(store.cards.value.first { it.id == card.id }.logoBitmap(ctx))
    }
}
