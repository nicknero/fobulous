package org.nicknero.fobulous

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.nicknero.fobulous.ui.CarouselFrame
import org.nicknero.fobulous.ui.Fob
import org.nicknero.fobulous.ui.FobTheme
import org.nicknero.fobulous.ui.Wordmark
import org.nicknero.fobulous.ui.carouselRotationFor
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Pictures of the home screen carousel at a few moments of a spin. Saved to app/build/shots/. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w392dp-h850dp-xxhdpi")
class CarouselScreenshots {
    @get:Rule val rule = createComposeRule()

    private val cards = listOf(
        Card(name = "Kroger", number = "0412778933", color = 0xFF0868B3, brandKey = "kroger", pinned = true),
        Card(name = "Crunch Fitness", number = "2207", color = 0xFF6D28D9, brandKey = "crunch"),
        Card(name = "Target Circle", number = "0915", color = 0xFFCC0000, brandKey = "target"),
        Card(name = "AMC Stubs", number = "4410", color = 0xFF1F1F1F, brandKey = "amc"),
        Card(name = "Wegmans", number = "7731", color = 0xFF5C3A1E, brandKey = "wegmans"),
        Card(name = "Riverside Library", number = "5562", color = 0xFF4338CA),
        Card(name = "Pet Pantry", number = "1188", color = 0xFF1D4ED8),
    )

    private fun shot(name: String, rotation: Float) {
        rule.setContent {
            FobTheme {
                Column(Modifier.fillMaxSize().background(Fob.Ink)) {
                    Box(Modifier.padding(20.dp)) { Wordmark(26.dp) }
                    Text("7 cards, most used first", color = Fob.Muted, modifier = Modifier.padding(horizontal = 24.dp))
                    CarouselFrame(cards, rotation, Modifier.weight(1f))
                }
            }
        }
        rule.onRoot().captureRoboImage("build/shots/$name.png")
    }

    @Test fun restingOnFirstCard() = shot("1-resting", carouselRotationFor(0))
    @Test fun restingOnThirdCard() = shot("2-third-card", carouselRotationFor(2))
    @Test fun loopsPastTheEnd() = shot("4-looping", carouselRotationFor(6) + 15f)
    @Test fun midSpin() = shot("3-mid-spin", carouselRotationFor(2) + 17f)
}
