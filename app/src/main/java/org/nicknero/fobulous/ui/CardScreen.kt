package org.nicknero.fobulous.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.nicknero.fobulous.AppViewModel
import org.nicknero.fobulous.Screen
import org.nicknero.fobulous.brand
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun CardScreen(vm: AppViewModel, id: String) {
    val cards by vm.store.cards.collectAsStateWithLifecycle()
    val card = cards.firstOrNull { it.id == id && it.deletedAt == null }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var menu by remember { mutableStateOf(false) }

    LaunchedEffect(card == null) { if (card == null) { vm.endCardTransition(); vm.back() } }
    if (card == null) return

    // Full brightness and screen stays on while a card is showing.
    DisposableEffect(Unit) {
        val window = (context as? Activity)?.window
        val before = window?.attributes?.screenBrightness
        window?.let {
            it.attributes = it.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL }
            it.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.let {
                it.attributes = it.attributes.apply {
                    screenBrightness = before ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                }
                it.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }

    fun copyNumber() {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(card.name, card.number))
        Toast.makeText(context, "Number copied", Toast.LENGTH_SHORT).show()
    }

    // p runs 0 to 1: 0 is the card sitting on the wheel, 1 is the card up on this screen.
    val p = remember { Animatable(if (vm.consumeEntry()) 0f else 1f) }
    // How far the card is being dragged by a finger, in pixels. Up is negative.
    val drag = remember { Animatable(0f) }
    var target by remember { mutableStateOf<Rect?>(null) }
    var closing by remember { mutableStateOf(false) }

    // Zoom up from the wheel once we know where the card lands.
    LaunchedEffect(Unit) {
        if (p.value < 1f) {
            snapshotFlow { target }.first { it != null }
            p.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 260f))
        }
        vm.endCardTransition()
    }

    /** Fly the card back onto the wheel, then go back to Home. */
    fun close() {
        if (closing) return
        closing = true
        vm.beginCardClose(id)
        scope.launch {
            p.animateTo(0f, tween(430, easing = FastOutSlowInEasing))
            vm.finishCardClose()
        }
    }
    BackHandler { close() }

    Box(
        Modifier
            .fillMaxSize()
            // Touches stop here, so the wheel underneath can't be turned mid-flight.
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
    ) {
        // The dark page fades in over the wheel as the card rises.
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer { alpha = (p.value * 1.6f).coerceIn(0f, 1f) }
                .background(Fob.Ink),
        )
        // Everything but the card waits for the card to land, then fades and slides up.
        val extras = Modifier.graphicsLayer {
            val h = target?.height ?: 1f
            val landed = ((p.value - 0.55f) / 0.45f).coerceIn(0f, 1f)
            val pulled = (1f + drag.value / h).coerceIn(0f, 1f)
            val a = landed * pulled
            alpha = a
            translationY = 24f * density * (1f - a)
        }

        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            Row(
                extras.padding(start = 20.dp, end = 4.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Flick the card up to put it back",
                    color = Fob.Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { vm.togglePin(id) }) {
                    Icon(
                        Icons.Filled.Star,
                        contentDescription = if (card.pinned) "Unpin from top" else "Pin to top",
                        tint = if (card.pinned) Color(0xFFFCD34D) else Fob.Muted,
                    )
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More options") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Back to wallet") }, onClick = { menu = false; close() })
                        DropdownMenuItem(
                            text = { Text(if (card.pinned) "Unpin from top" else "Pin to top") },
                            onClick = { menu = false; vm.togglePin(id) },
                        )
                        DropdownMenuItem(
                            text = { Text("Delete") },
                            onClick = { menu = false; vm.endCardTransition(); vm.delete(id); vm.back() },
                        )
                    }
                }
            }

            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
            ) {
                Spacer(Modifier.height(12.dp))
                CardFace(
                    name = card.name, color = card.color, logo = rememberCardLogo(card), number = card.number,
                    meta = if (card.pinned) "★ Pinned" else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { target = it.boundsInWindow() }
                        .pointerInput(Unit) {
                            val tracker = VelocityTracker()
                            var raw = 0f
                            detectVerticalDragGestures(
                                onDragStart = { tracker.resetTracking(); raw = drag.value },
                                onVerticalDrag = { change, dy ->
                                    if (closing) return@detectVerticalDragGestures
                                    change.consume()
                                    tracker.addPosition(change.uptimeMillis, change.position)
                                    raw += dy
                                    // Up follows the finger; down only gives a little.
                                    scope.launch { drag.snapTo(if (raw > 0f) raw * 0.25f else raw) }
                                },
                                onDragEnd = {
                                    val vy = tracker.calculateVelocity().y
                                    if (vy < -700.dp.toPx() || drag.value < -size.height * 0.3f) close()
                                    else scope.launch { drag.animateTo(0f, spring(dampingRatio = 0.6f, stiffness = 400f)) }
                                },
                                onDragCancel = { scope.launch { drag.animateTo(0f, spring(dampingRatio = 0.6f)) } },
                            )
                        }
                        .graphicsLayer {
                            val t = target
                            if (t == null) { alpha = 0f; return@graphicsLayer }
                            // Where the card sits on the wheel. Without one, it flies off the top.
                            val from = vm.cardOrigin ?: t.translate(0f, -t.bottom - t.height * 0.2f)
                            val k = p.value
                            val arc = sin(PI.toFloat() * k.coerceIn(0f, 1f)) // 0 at both ends, 1 mid-flight
                            val s0 = from.width / t.width
                            val sc = s0 + (1f - s0) * k + 0.08f * arc
                            scaleX = sc; scaleY = sc
                            translationX = (from.center.x - t.center.x) * (1f - k)
                            translationY = (from.center.y - t.center.y) * (1f - k) + drag.value * k
                            // Tips back in 3D as it flies, and leans as you pull it.
                            rotationX = 22f * arc + 14f * (drag.value / t.height).coerceIn(-1f, 1f)
                            cameraDistance = 12f * density
                            shadowElevation = (6f + 26f * arc) * density
                            shape = RoundedCornerShape(18.dp)
                            clip = true
                        },
                )
                Column(
                    extras
                        .padding(top = 16.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.White)
                        .padding(horizontal = 18.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    BarcodeView(card.number, card.type, onError = "This number can't be drawn as ${card.type.label}. Tap Edit to fix it.")
                    SelectionContainer {
                        Text(
                            card.number, color = Color(0xFF111827),
                            fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold,
                            fontSize = 20.sp, letterSpacing = 2.sp, textAlign = TextAlign.Center,
                        )
                    }
                }
                if (card.note.isNotBlank()) {
                    Text(
                        card.note, color = Fob.Text, style = MaterialTheme.typography.bodyMedium,
                        modifier = extras.padding(top = 14.dp, start = 4.dp, end = 4.dp),
                    )
                }
                Text(
                    "Full brightness is on. Hold the phone flat under the scanner.",
                    color = Fob.Muted, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                    modifier = extras
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                )
            }

            Row(
                extras.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                BigAction("Copy number", Modifier.weight(1f)) { copyNumber() }
                BigAction("Edit", Modifier.weight(1f)) { vm.go(Screen.Edit(id)) }
                BigAction("Add to home screen", Modifier.weight(1f)) {
                    if (!vm.pinToHomeScreen(id)) {
                        Toast.makeText(context, "Your home screen doesn't allow adding shortcuts.", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }
}

@Composable
private fun BigAction(label: String, modifier: Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Fob.Surface, contentColor = Fob.Text),
        modifier = modifier.height(64.dp),
    ) { Text(label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, maxLines = 2) }
}
