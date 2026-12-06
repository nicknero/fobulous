package org.nicknero.fobulous.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.calculateTargetValue
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.nicknero.fobulous.AppViewModel
import org.nicknero.fobulous.BuildConfig
import org.nicknero.fobulous.Card
import org.nicknero.fobulous.Screen
import org.nicknero.fobulous.SortOrder
import org.nicknero.fobulous.brand
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

@Composable
fun HomeScreen(vm: AppViewModel) {
    val all by vm.store.cards.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val snack = remember { SnackbarHostState() }
    val focus = remember { FocusRequester() }

    LaunchedEffect(vm.notice) {
        val n = vm.notice ?: return@LaunchedEffect
        val r = snack.showSnackbar(n.text, actionLabel = n.action, duration = SnackbarDuration.Long)
        if (r == SnackbarResult.ActionPerformed) n.onAction?.invoke()
        vm.notice = null
    }
    LaunchedEffect(searching) { if (searching) focus.requestFocus() }

    val active = all.filter { it.deletedAt == null }
    val shown = active
        .filter { query.isBlank() || it.name.contains(query.trim(), true) || it.note.contains(query.trim(), true) }
        .sortedWith(sorter(vm.sort))

    Scaffold(containerColor = Fob.Ink, snackbarHost = { SnackbarHost(snack) }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            Row(Modifier.padding(start = 20.dp, end = 4.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { Wordmark(26.dp) }
                IconButton(
                    onClick = { searching = !searching; if (!searching) query = "" },
                    modifier = Modifier.clip(CircleShape).background(Fob.Surface),
                ) { Icon(if (searching) Icons.Filled.Clear else Icons.Filled.Search, if (searching) "Close search" else "Find a card") }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More options") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        SortOrder.entries.forEach { s ->
                            DropdownMenuItem(
                                text = { Text("Sort: ${s.label}") },
                                leadingIcon = { if (vm.sort == s) Icon(Icons.Filled.Check, null) else Spacer(Modifier.size(24.dp)) },
                                onClick = { menu = false; vm.setSortOrder(s) },
                            )
                        }
                        HorizontalDivider()
                        DropdownMenuItem(text = { Text("How it works") }, onClick = { menu = false; vm.go(Screen.HowItWorks) })
                        DropdownMenuItem(text = { Text("Back up and restore") }, onClick = { menu = false; vm.go(Screen.Backup) })
                        DropdownMenuItem(text = { Text("Recently deleted") }, onClick = { menu = false; vm.go(Screen.Deleted) })
                        DropdownMenuItem(text = { Text("What's new") }, onClick = { menu = false; vm.go(Screen.WhatsNew) })
                    }
                }
            }
            Row(Modifier.padding(start = 24.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    subtitle(active.size, vm.sort),
                    style = MaterialTheme.typography.bodyMedium, color = Fob.Muted, modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { vm.go(Screen.HowItWorks) }) { Text("How it works") }
            }
            if (searching) {
                OutlinedTextField(
                    value = query, onValueChange = { query = it },
                    placeholder = { Text("Find a card") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .focusRequester(focus),
                )
            }

            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    active.isEmpty() -> EmptyState(vm)
                    shown.isEmpty() -> Text(
                        "No cards match \"$query\".", color = Fob.Muted, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(32.dp),
                    )
                    else -> WalletCarousel(
                        shown,
                        focusId = vm.carouselFocusId,
                        hiddenId = vm.flyingId,
                        onFocus = { vm.carouselFocusId = it },
                        onFrontBounds = { vm.cardOrigin = it },
                    ) { c, from -> vm.open(c.id, from) }
                }
            }

            Button(
                onClick = { vm.go(Screen.Edit(null)) },
                colors = ButtonDefaults.buttonColors(containerColor = Fob.Mint, contentColor = Fob.OnMint),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .height(56.dp),
            ) { Text("Add a card", style = MaterialTheme.typography.titleMedium) }
            Text(
                "fobulous ${BuildConfig.VERSION_NAME}  ·  What's new",
                style = MaterialTheme.typography.bodySmall, color = Fob.Muted, textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { vm.go(Screen.WhatsNew) }
                    .padding(vertical = 12.dp),
            )
        }
    }
}

private fun subtitle(count: Int, sort: SortOrder): String {
    val cards = if (count == 1) "1 card" else "$count cards"
    return when (sort) {
        SortOrder.MOST_USED -> "$cards, most used first"
        SortOrder.A_TO_Z -> "$cards, A to Z"
        SortOrder.RECENT -> "$cards, recently used first"
    }
}

private fun sorter(s: SortOrder): Comparator<Card> {
    val pinnedFirst = compareByDescending<Card> { it.pinned }
    return when (s) {
        SortOrder.MOST_USED -> pinnedFirst.thenByDescending { it.useCount }.thenBy { it.name.lowercase() }
        SortOrder.A_TO_Z -> pinnedFirst.thenBy { it.name.lowercase() }
        SortOrder.RECENT -> pinnedFirst.thenByDescending { it.lastUsedAt }.thenBy { it.name.lowercase() }
    }
}

private fun meta(c: Card): String = when {
    c.pinned -> "★ Pinned"
    c.useCount == 0 -> "New"
    c.useCount == 1 -> "1 use"
    else -> "${c.useCount} uses"
}

@Composable
private fun EmptyState(vm: AppViewModel) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Your wallet is empty", style = MaterialTheme.typography.headlineSmall)
        Text(
            bold("Tap **Add a card** and scan the barcode on the back of a loyalty or membership card."),
            textAlign = TextAlign.Center, color = Fob.Muted,
        )
        TextButton(onClick = { vm.go(Screen.Backup) }) { Text("Restore from a backup file") }
    }
}
