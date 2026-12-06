package org.nicknero.fobulous.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.nicknero.fobulous.AppViewModel
import org.nicknero.fobulous.BIN_DAYS
import org.nicknero.fobulous.BuildConfig
import org.nicknero.fobulous.Card
import org.nicknero.fobulous.CodeType
import org.nicknero.fobulous.daysUntilPurge
import java.time.LocalDate

// ---------------------------------------------------------------- Recently deleted

@Composable
fun DeletedScreen(vm: AppViewModel) {
    val all by vm.store.cards.collectAsStateWithLifecycle()
    val bin = all.filter { it.deletedAt != null }.sortedByDescending { it.deletedAt }
    var forever by remember { mutableStateOf<Card?>(null) }

    Scaffold(topBar = { BackBar("Recently deleted", onBack = { vm.back() }) }) { pad ->
        LazyColumn(contentPadding = PaddingValues(16.dp), modifier = Modifier.padding(pad)) {
            item {
                Text(
                    "Deleted cards stay here for $BIN_DAYS days, then Fobulous removes them for good.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 12.dp),
                )
            }
            if (bin.isEmpty()) item { Text("Nothing here.", modifier = Modifier.padding(vertical = 24.dp)) }
            items(bin, key = { it.id }) { c ->
                Row(Modifier.padding(vertical = 8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    CardFace(c.name, c.color, Modifier.width(96.dp), compact = true)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.name, fontWeight = FontWeight.SemiBold)
                        val d = c.daysUntilPurge()
                        Text(
                            if (d <= 1) "Removed for good tomorrow" else "Removed for good in $d days",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row {
                            TextButton(onClick = { vm.restore(c.id) }) { Text("Restore") }
                            TextButton(onClick = { forever = c }) { Text("Delete forever", color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
                HorizontalDivider()
            }
        }
    }

    forever?.let { c ->
        var typed by rememberSaveable(c.id) { mutableStateOf("") }
        val ok = typed.trim().equals(c.name.trim(), ignoreCase = true)
        AlertDialog(
            onDismissRequest = { forever = null },
            title = { Text("Delete ${c.name} forever?") },
            text = {
                Column {
                    Text("This can't be undone. Type the card name to confirm.")
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(value = typed, onValueChange = { typed = it }, singleLine = true, label = { Text(c.name) })
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.deleteForever(c.id); forever = null }, enabled = ok) {
                    Text("Delete forever", color = if (ok) MaterialTheme.colorScheme.error else Color.Unspecified)
                }
            },
            dismissButton = { TextButton(onClick = { forever = null }) { Text("Close") } },
        )
    }
}

// ---------------------------------------------------------------- Back up and restore

@Composable
fun BackupScreen(vm: AppViewModel) {
    val context = LocalContext.current
    var result by rememberSaveable { mutableStateOf<String?>(null) }
    val count = vm.store.cards.collectAsStateWithLifecycle().value.count { it.deletedAt == null }

    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        result = try {
            context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(vm.store.exportJson().toByteArray()) }
            "Saved $count ${if (count == 1) "card" else "cards"} to the backup file."
        } catch (e: Exception) {
            "Couldn't save the backup file. Try another folder."
        }
    }
    val opener = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        result = try {
            val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } ?: ""
            val r = vm.store.importJson(text)
            vm.refreshShortcuts()
            buildString {
                append("Added ${r.added} ${if (r.added == 1) "card" else "cards"}.")
                if (r.skipped > 0) append(" Skipped ${r.skipped} already on this phone.")
            }
        } catch (e: Exception) {
            "That file isn't a Fobulous backup."
        }
    }

    Scaffold(topBar = { BackBar("Back up and restore", onBack = { vm.back() }) }) { pad ->
        Column(
            Modifier
                .padding(pad)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Fobulous never goes online, so your cards live only on this phone. A backup file lets you keep a copy and move your cards to a new phone.")
            Button(
                onClick = { saver.launch("Fobulous-backup_${LocalDate.now()}.json") },
                enabled = count > 0,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Save a backup file") }
            OutlinedButton(
                onClick = { opener.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Restore from a backup file") }
            result?.let { Text(it, color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.SemiBold) }
            Text(
                "Restoring adds cards from the file and leaves the cards already here alone. " +
                    "Backup files are plain text: anyone who has the file can read your card numbers.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// ---------------------------------------------------------------- How it works

private data class Step(val who: String, val title: String, val body: String, val picture: @Composable () -> Unit)

private const val SAMPLE_NAME = "Maple Street Market"
private const val SAMPLE_NUMBER = "0412778933"
private const val SAMPLE_COLOR = 0xFF15803D

@Composable
fun HowItWorksScreen(vm: AppViewModel) {
    val steps = listOf(
        Step(
            "You, once per card", "Add a card",
            "Tap **Add a card**, then **Scan with camera** and point it at the barcode on the back of your Maple Street Market card. " +
                "Fobulous reads the number and the barcode type for you. Give the card a name you'll recognize and tap **Save card**. " +
                "For well-known stores like Kroger, Target, Wegmans or AMC, Fobulous adds the store's logo and color. For any other store, save its logo from the web to your phone and tap **Use my own picture**.",
        ) { CardFace(SAMPLE_NAME, SAMPLE_COLOR, Modifier.width(260.dp), meta = "New", number = SAMPLE_NUMBER) },
        Step(
            "You, when there's no plastic card", "No card? Use a screenshot",
            "Many stores show your barcode in their app or in an email. Take a screenshot of it, then tap **Pick a screenshot**. " +
                "If neither works, type the number printed under the barcode and choose the **Barcode type**. The **Preview** shows exactly what the register will see.",
        ) { SamplePanel() },
        Step(
            "You, at the register", "Show it at checkout",
            "Tap the card in your stack. The screen jumps to full brightness and stays on so the scanner can read it. " +
                "Hold the phone flat, about a hand's width from the scanner. **Copy number** is there if the cashier needs to type it. When you're through, flick the card up and it flies back onto the wheel.",
        ) { SamplePanel(showNumber = true) },
        Step(
            "Fobulous, on its own", "Your favorites rise to the top",
            "Your cards sit on a wheel that turns. Drag up or down to turn it, or flick it to spin; it slows down and stops with one card facing you. Tap a card above or below to turn it to the front. " +
                "Each time you open a card, Fobulous counts it, so with **Sort: Most used** Maple Street Market moves up as you shop there. " +
                "Tap the star on a card to pin it above the rest. Long-press the Fobulous icon to jump to your four most used cards, or use **Add to home screen** for one-tap access.",
        ) { CardFace(SAMPLE_NAME, SAMPLE_COLOR, Modifier.width(260.dp), meta = "★ Pinned", number = SAMPLE_NUMBER) },
        Step(
            "Side path", "Delete, change your mind, restore",
            "**Delete** moves a card to **Recently deleted** for $BIN_DAYS days, and **Undo** brings it right back. " +
                "In Recently deleted you can **Restore** a card, or **Delete forever**, which asks you to type the card's name first.",
        ) { CardFace(SAMPLE_NAME, 0xFF4B5563, Modifier.width(260.dp), meta = "In the bin") },
        Step(
            "You, now and then", "Back up your cards",
            "Fobulous has no internet access, so your cards live only on this phone. " +
                "Open **Back up and restore** and tap **Save a backup file**. On a new phone, install Fobulous and tap **Restore from a backup file**.",
        ) { Text("Fobulous-backup_2026-01-15.json", fontFamily = FontFamily.Monospace) },
    )

    Scaffold(topBar = { BackBar("How it works", onBack = { vm.back() }) }) { pad ->
        LazyColumn(contentPadding = PaddingValues(16.dp), modifier = Modifier.padding(pad).fillMaxSize()) {
            item {
                Text(
                    "Follow one made-up card, Maple Street Market, from the first scan to the checkout line.",
                    style = MaterialTheme.typography.bodyLarge,
                )
                Spacer(Modifier.height(16.dp))
            }
            itemsIndexed(steps) { i, s ->
                Column(Modifier.padding(bottom = 28.dp)) {
                    Text(
                        s.who.uppercase(), style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text("${i + 1}. ${s.title}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    Text(bold(s.body), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(12.dp))
                    s.picture()
                }
            }
            item {
                Text("Barcode types", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    "Not sure which one your card uses? Scan it and Fobulous picks for you.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(vertical = 6.dp),
                )
            }
            items(CodeType.entries) { t ->
                Row(Modifier.padding(vertical = 6.dp)) {
                    Text(t.label, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(120.dp))
                    Text(t.hint, style = MaterialTheme.typography.bodyMedium)
                }
                HorizontalDivider()
            }
            item {
                Spacer(Modifier.height(20.dp))
                Text(
                    "Fobulous is not a payment wallet. It doesn't hold credit cards, sign in to store accounts, or use the internet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))
                Button(onClick = { vm.back() }, modifier = Modifier.fillMaxWidth()) { Text("Back to my cards") }
            }
        }
    }
}

@Composable
private fun SamplePanel(showNumber: Boolean = false) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(SAMPLE_COLOR))
            .padding(12.dp),
    ) {
        BarcodeView(
            SAMPLE_NUMBER, CodeType.CODE_128,
            Modifier.clip(RoundedCornerShape(12.dp)).background(Color.White).padding(16.dp),
        )
        if (showNumber) {
            Text(
                SAMPLE_NUMBER, color = Color.White, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

// ---------------------------------------------------------------- What's new

@Serializable
private data class Release(
    val version: String,
    val date: String,
    val title: String,
    val notes: List<String> = emptyList(),
    val thanks: String? = null,
)

@Composable
fun WhatsNewScreen(vm: AppViewModel) {
    val context = LocalContext.current
    val releases = remember {
        try {
            val raw = context.assets.open("releases.json").use { it.readBytes().decodeToString() }
            Json { ignoreUnknownKeys = true }.decodeFromString<List<Release>>(raw)
        } catch (e: Exception) {
            emptyList()
        }
    }
    Scaffold(topBar = { BackBar("What's new", onBack = { vm.back() }) }) { pad ->
        LazyColumn(contentPadding = PaddingValues(16.dp), modifier = Modifier.padding(pad)) {
            items(releases) { r ->
                val current = r.version == BuildConfig.VERSION_NAME.removeSuffix("-debug")
                val major = r.version.endsWith(".0")
                Column(Modifier.padding(bottom = 24.dp)) {
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Text("Fobulous ${r.version}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        if (major) Tag("Major")
                        if (current) Tag("Current")
                    }
                    Text(r.date, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(r.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp))
                    r.notes.forEach { n -> Text(bold("•  $n"), modifier = Modifier.padding(top = 4.dp)) }
                    r.thanks?.let { Text("Thanks to $it", modifier = Modifier.padding(top = 6.dp), color = MaterialTheme.colorScheme.secondary) }
                }
            }
        }
    }
}

@Composable
private fun Tag(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onPrimary,
        modifier = Modifier
            .padding(start = 8.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.primary)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}
