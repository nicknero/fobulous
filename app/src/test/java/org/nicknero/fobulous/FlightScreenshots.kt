package org.nicknero.fobulous

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.nicknero.fobulous.ui.FobTheme
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Pictures of a card zooming up from the wheel and flying back. Saved to app/build/shots/. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w392dp-h850dp-xxhdpi")
class FlightScreenshots {
    @get:Rule val rule = createComposeRule()

    @Test fun zoomUpAndBack() {
        val vm = AppViewModel(ApplicationProvider.getApplicationContext<Application>())
        listOf(
            Card(name = "Kroger", number = "0412778933", color = 0xFF0868B3, brandKey = "kroger", useCount = 5),
            Card(name = "Crunch Fitness", number = "220719", color = 0xFF6D28D9, brandKey = "crunch", useCount = 4),
            Card(name = "Target Circle", number = "091544", color = 0xFFCC0000, brandKey = "target", useCount = 3),
            Card(name = "AMC Stubs", number = "441022", color = 0xFF1F1F1F, brandKey = "amc", useCount = 2),
        ).forEach { vm.store.upsert(it) }

        rule.setContent { FobTheme { FobApp(vm) } }
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        val front = vm.store.cards.value.first { it.name == "Kroger" }
        rule.runOnIdle { vm.open(front.id, vm.cardOrigin) }
        listOf(16L to "f1-lift", 120L to "f2-flight", 200L to "f3-landing", 900L to "f4-landed").forEach { (ms, name) ->
            rule.mainClock.advanceTimeBy(ms)
            rule.onRoot().captureRoboImage("build/shots/$name.png")
        }
        // Back gesture: fly home.
        rule.runOnIdle { }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
    }
}
