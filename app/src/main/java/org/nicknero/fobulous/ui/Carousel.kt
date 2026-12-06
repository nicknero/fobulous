package org.nicknero.fobulous.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.calculateTargetValue
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch
import org.nicknero.fobulous.Card
import org.nicknero.fobulous.brand
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

/**
 * Geometry of the wheel. Cards sit [STEP] degrees apart on a drum that turns around a horizontal
 * axis, so about five show at once. With [LOOP_FROM] or more cards the wheel loops forever, like a
 * date picker; with fewer it stops at the first and last card.
 */
private const val STEP = 30f
private const val LOOP_FROM = 6

private class Drum(val count: Int, val cardH: Float) {
    val step = STEP
    val loops = count >= LOOP_FROM
    /** Radius so neighboring cards just meet, with a little air. */
    val radius = cardH / (2f * tan(step / 2f * PI.toFloat() / 180f)) * 1.06f
    /** Degrees of turn per pixel dragged: the drum's surface follows the finger. */
    val degPerPx = (180f / (PI.toFloat() * radius))
    val maxRotation = (count - 1).coerceAtLeast(0) * step

    /** A card's angle from the front. Positive is below the front card. */
    fun angleOf(index: Int, rotation: Float): Float {
        var d = index - rotation / step
        if (loops) {
            d = ((d % count) + count) % count
            if (d > count / 2f) d -= count
        }
        return d * step
    }

    /** While dragging past either end of a wheel that doesn't loop, resist like a rubber band. */
    fun resist(raw: Float): Float = when {
        loops -> raw
        raw < 0f -> raw * 0.35f
        raw > maxRotation -> maxRotation + (raw - maxRotation) * 0.35f
        else -> raw
    }

    /** Where to come to rest: a card exactly at the front. */
    fun settleTarget(value: Float): Float {
        val k = (value / step).roundToInt()
        return (if (loops) k else k.coerceIn(0, (count - 1).coerceAtLeast(0))) * step
    }

    /** The rotation nearest [current] that puts card [index] at the front. */
    fun rotationFor(index: Int, current: Float): Float {
        val base = index * step
        if (!loops) return base
        val period = count * step
        return base + ((current - base) / period).roundToInt() * period
    }

    fun frontIndex(rotation: Float): Int {
        val k = (rotation / step).roundToInt()
        return if (loops) Math.floorMod(k, count) else k.coerceIn(0, (count - 1).coerceAtLeast(0))
    }
}

/**
 * Draws the drum at a given [rotation] in degrees. No gestures here, so screenshot tests can
 * render any moment of a spin.
 */
@Composable
fun CarouselFrame(
    cards: List<Card>,
    rotation: Float,
    modifier: Modifier = Modifier,
    hiddenId: String? = null,
    onFrontBounds: (Rect) -> Unit = {},
    onTap: (index: Int, angle: Float, bounds: Rect?) -> Unit = { _, _, _ -> },
) {
    val bounds = remember { HashMap<String, Rect>() }
    val density = LocalDensity.current
    BoxWithConstraints(modifier.fillMaxSize().clipToBounds(), contentAlignment = Alignment.Center) {
        val cardW = minOf(constraints.maxWidth.toFloat() - with(density) { 48.dp.toPx() }, with(density) { 380.dp.toPx() })
        val drum = Drum(cards.size, cardW / 1.586f)
        cards.forEachIndexed { i, c ->
            val a = drum.angleOf(i, rotation)
            if (abs(a) >= 88f) return@forEachIndexed // back of the drum
            val rad = a * PI.toFloat() / 180f
            val facing = cos(rad)
            key(c.id) {
                CardFace(
                    name = c.name, color = c.color, logo = rememberCardLogo(c), number = c.number,
                    meta = if (c.pinned) "★ Pinned" else null,
                    modifier = Modifier
                        .width(with(density) { cardW.toDp() })
                        .zIndex(facing * 100f)
                        .graphicsLayer {
                            translationY = drum.radius * sin(rad)
                            // Tip each card so it lies on the drum: the card below the front
                            // leans its bottom edge away, the card above leans its top away.
                            rotationX = -a
                            cameraDistance = 10f * density.density
                            val s = 0.8f + 0.2f * facing
                            scaleX = s; scaleY = s
                            shadowElevation = 8f * density.density * facing
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp)
                            clip = true
                            // The card that is flying to or from the card screen leaves a gap.
                            alpha = if (c.id == hiddenId) 0f else 1f
                        }
                        .drawWithContent {
                            drawContent()
                            // Cards turning away get darker, like they're leaving the light.
                            val dim = ((1f - facing) * 0.85f).coerceIn(0f, 0.85f)
                            if (dim > 0.01f) drawRect(Color.Black.copy(alpha = dim))
                        }
                        .onGloballyPositioned { lc ->
                            val r = lc.boundsInWindow()
                            bounds[c.id] = r
                            if (abs(a) < 1f) onFrontBounds(r)
                        }
                        .clickable(onClickLabel = if (abs(a) < drum.step / 2) "Show ${c.name}" else "Turn to ${c.name}") {
                            onTap(i, a, bounds[c.id])
                        },
                )
            }
        }
    }
}

/**
 * The wallet: a vertical 3D carousel. Drag to turn it, flick to spin it; it coasts, then settles
 * with one card facing you. Tap the front card to open it, or another card to turn to it.
 */
@Composable
fun WalletCarousel(
    cards: List<Card>,
    focusId: String? = null,
    hiddenId: String? = null,
    onFocus: (String) -> Unit = {},
    onFrontBounds: (Rect) -> Unit = {},
    onOpen: (Card, Rect?) -> Unit,
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    // Start on the card you were last looking at.
    val rotation = remember { Animatable(max(0, cards.indexOfFirst { it.id == focusId }) * STEP) }
    val latestCards by rememberUpdatedState(cards)
    val latestFocus by rememberUpdatedState(focusId)
    val latestOnFocus by rememberUpdatedState(onFocus)
    val quiet = remember { BooleanArray(1) } // skip the tick when the wheel jumps on its own

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val cardW = minOf(constraints.maxWidth.toFloat() - with(density) { 48.dp.toPx() }, with(density) { 380.dp.toPx() })
        val drum = remember(cards.size, cardW) { Drum(cards.size, cardW / 1.586f) }

        // When cards are added, removed or re-sorted, keep the same card at the front.
        val ids = cards.map { it.id }
        LaunchedEffect(ids, drum) {
            val i = ids.indexOf(latestFocus)
            val target = if (i < 0) drum.settleTarget(rotation.value) else drum.rotationFor(i, rotation.value)
            if (target != rotation.value) {
                if (drum.frontIndex(target) != drum.frontIndex(rotation.value)) quiet[0] = true
                rotation.snapTo(target)
            }
        }
        // A light tick each time a new card reaches the front.
        LaunchedEffect(drum) {
            var last = -1
            snapshotFlow { drum.frontIndex(rotation.value) }.collect { idx ->
                if (last != -1 && idx != last) {
                    if (quiet[0]) quiet[0] = false
                    else haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                last = idx
                latestCards.getOrNull(idx)?.let { latestOnFocus(it.id) }
            }
        }

        fun spin(degPerSec: Float) = scope.launch {
            val coast = exponentialDecay<Float>(frictionMultiplier = 0.9f).calculateTargetValue(rotation.value, degPerSec)
            rotation.animateTo(
                drum.settleTarget(coast),
                spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessVeryLow),
                initialVelocity = degPerSec,
            )
        }

        val tracker = remember { VelocityTracker() }
        var raw = 0f
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(drum) {
                    detectVerticalDragGestures(
                        onDragStart = {
                            tracker.resetTracking()
                            raw = rotation.value
                            scope.launch { rotation.stop() }
                        },
                        onVerticalDrag = { change, dy ->
                            change.consume()
                            tracker.addPosition(change.uptimeMillis, change.position)
                            // Finger up turns the drum so lower cards come to the front.
                            raw -= dy * drum.degPerPx
                            scope.launch { rotation.snapTo(drum.resist(raw)) }
                        },
                        onDragEnd = { spin(-tracker.calculateVelocity().y * drum.degPerPx) },
                        onDragCancel = { spin(0f) },
                    )
                },
        ) {
            CarouselFrame(cards, rotation.value, hiddenId = hiddenId, onFrontBounds = onFrontBounds) { i, a, r ->
                if (abs(a) < drum.step / 2) {
                    scope.launch { rotation.snapTo(drum.settleTarget(rotation.value)) }
                    onOpen(cards[i], r)
                } else scope.launch {
                    rotation.animateTo(rotation.value + a, spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow))
                }
            }
        }
    }
}

/** Rotation that puts card [index] at the front. For tests and previews. */
fun carouselRotationFor(index: Int): Float = index * STEP
