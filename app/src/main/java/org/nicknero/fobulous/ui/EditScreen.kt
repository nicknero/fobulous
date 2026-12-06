package org.nicknero.fobulous.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.nicknero.fobulous.AppViewModel
import org.nicknero.fobulous.BarcodeCore
import org.nicknero.fobulous.Barcodes
import org.nicknero.fobulous.Card
import org.nicknero.fobulous.CardColors
import org.nicknero.fobulous.CodeType
import org.nicknero.fobulous.Draft
import org.nicknero.fobulous.Screen
import org.nicknero.fobulous.Brands
import org.nicknero.fobulous.CustomLogos
import org.nicknero.fobulous.colorForName
import androidx.compose.material3.AssistChip
import androidx.compose.foundation.shape.RoundedCornerShape

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditScreen(vm: AppViewModel, id: String?, draft: Draft?) {
    val existing = remember(id) { id?.let { vm.card(it) } }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    var number by rememberSaveable { mutableStateOf(draft?.number ?: existing?.number ?: "") }
    var type by rememberSaveable { mutableStateOf(draft?.type ?: existing?.type ?: CodeType.CODE_128) }
    var color by rememberSaveable { mutableStateOf(existing?.color) } // null = follow the name
    var note by rememberSaveable { mutableStateOf(existing?.note ?: "") }
    var noLogo by rememberSaveable { mutableStateOf(existing?.noLogo ?: false) }
    val draftId = rememberSaveable { existing?.id ?: java.util.UUID.randomUUID().toString() }
    var customOn by rememberSaveable { mutableStateOf(existing?.customLogo ?: false) }
    var pickedLogo by remember { mutableStateOf<Bitmap?>(null) }
    val savedCustom = remember(draftId) { if (existing?.customLogo == true) CustomLogos.load(context, draftId) else null }
    val brandLogo = Brands.logo(context, Brands.match(name)) // cached, cheap
    val customLogo = pickedLogo ?: (if (customOn) savedCustom else null)
    val shownLogo = if (noLogo) null else customLogo ?: brandLogo
    var message by rememberSaveable { mutableStateOf(draft?.note) }
    var typePicked by rememberSaveable { mutableStateOf(existing != null || draft != null) }
    var askDiscard by remember { mutableStateOf(false) }
    var reading by remember { mutableStateOf(false) }

    val matched = Brands.match(name)
    val shownColor = color ?: matched?.color ?: colorForName(name)
    val problem = BarcodeCore.problem(number.trim(), type)
    val changed = existing?.let {
        it.name != name || it.number != number || it.type != type || it.color != shownColor || it.note != note || it.noLogo != noLogo ||
            pickedLogo != null || it.customLogo != customOn
    } ?: (name.isNotBlank() || number.isNotBlank() || note.isNotBlank())

    fun useFound(text: String, found: CodeType?, raw: String) {
        number = text
        typePicked = true
        if (found != null) {
            type = found
            message = "Found a ${found.label} barcode."
        } else {
            type = CodeType.CODE_128
            message = "Found a $raw barcode, which Fobulous can't redraw, so it will show as Code 128. " +
                "Test it at the register; if it doesn't scan, keep the plastic card."
        }
    }

    val scanner = rememberLauncherForActivityResult(ScanContract()) { r ->
        if (r.contents != null) useFound(r.contents, CodeType.fromZxName(r.formatName), r.formatName ?: "unknown")
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        reading = true
        scope.launch {
            val found = withContext(Dispatchers.Default) {
                loadBitmap(context, uri)?.let { Barcodes.findIn(it) }
            }
            reading = false
            if (found == null) {
                message = "Couldn't find a barcode in that picture. Try a closer crop, or type the number."
            } else useFound(found.text, found.type, found.rawFormat)
        }
    }

    val logoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bmp = withContext(Dispatchers.Default) { loadBitmap(context, uri) }
            if (bmp == null) message = "Couldn't open that picture. Try a PNG or JPG."
            else { pickedLogo = bmp; customOn = true; noLogo = false }
        }
    }

    fun leave() {
        if (changed) askDiscard = true else vm.back()
    }
    BackHandler { leave() }

    Scaffold(
        topBar = { BackBar(if (existing == null) "Add a card" else "Edit card", onBack = { leave() }) },
    ) { pad ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(pad)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        scanner.launch(
                            ScanOptions()
                                .setPrompt("Point the camera at the barcode on your card")
                                .setBeepEnabled(false)
                                .setOrientationLocked(false)
                                .addExtra("RETURN_CODABAR_START_END", true)
                        )
                    },
                    modifier = Modifier.weight(1f),
                ) { Text(if (number.isBlank()) "Scan with camera" else "Scan again") }
                OutlinedButton(
                    onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    enabled = !reading,
                    modifier = Modifier.weight(1f),
                ) { Text(if (reading) "Reading..." else "Pick a screenshot") }
            }
            message?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary)
            }

            OutlinedTextField(
                value = name, onValueChange = { name = it },
                label = { Text("Card name") },
                placeholder = { Text("Store, gym or library") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            if (name.isBlank()) {
                Text("Popular stores", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Brands.all.forEach { b -> AssistChip(onClick = { name = b.name }, label = { Text(b.name) }) }
                }
            }
            Text("Logo", style = MaterialTheme.typography.labelLarge)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (shownLogo != null) LogoChip(shownLogo, 36.dp, "Card logo")
                Text(
                    when {
                        noLogo -> "Logo hidden"
                        customLogo != null -> "Your picture"
                        brandLogo != null -> "${matched?.name} logo, built in"
                        matched != null -> "Using ${matched.name} colors"
                        else -> "None yet"
                    },
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { logoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                    Text(if (customLogo != null) "Choose another picture" else "Use my own picture")
                }
                if (customLogo != null && !noLogo) {
                    TextButton(onClick = { pickedLogo = null; customOn = false }) { Text("Remove my picture") }
                }
                if (customLogo != null || brandLogo != null) {
                    TextButton(onClick = { noLogo = !noLogo }) { Text(if (noLogo) "Show logo" else "Hide logo") }
                }
            }
            Text(
                "Tip: save a store's logo from its website to your phone, then tap Use my own picture. A PNG with a clear background looks best.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = number,
                onValueChange = {
                    number = it
                    if (!typePicked) type = BarcodeCore.guessType(it)
                },
                label = { Text("Number") },
                placeholder = { Text("The digits printed under the barcode") },
                singleLine = true,
                isError = number.isNotBlank() && problem != null,
                supportingText = { if (number.isNotBlank() && problem != null) Text(problem) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )

            var typeMenu by remember { mutableStateOf(false) }
            ExposedDropdownMenuBox(expanded = typeMenu, onExpandedChange = { typeMenu = it }) {
                OutlinedTextField(
                    value = type.label, onValueChange = {}, readOnly = true,
                    label = { Text("Barcode type") },
                    supportingText = { Text(type.hint) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(typeMenu) },
                    modifier = Modifier
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        .fillMaxWidth(),
                )
                ExposedDropdownMenu(expanded = typeMenu, onDismissRequest = { typeMenu = false }) {
                    CodeType.entries.forEach { t ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(t.label)
                                    Text(t.hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            },
                            onClick = { type = t; typePicked = true; typeMenu = false },
                        )
                    }
                }
            }

            Text("Color", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CardColors.forEach { c ->
                    val selected = c == shownColor
                    Box(
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(c))
                            .then(if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                            .clickable(onClickLabel = "Use this color") { color = c },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) Icon(Icons.Filled.Check, contentDescription = "Selected", tint = Color.White)
                    }
                }
            }

            OutlinedTextField(
                value = note, onValueChange = { note = it },
                label = { Text("Note (optional)") },
                placeholder = { Text("Member since, PIN hint, which location") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )

            Text("Preview", style = MaterialTheme.typography.labelLarge)
            CardFace(
                name = name.trim(), color = shownColor, logo = shownLogo,
                number = number.trim().ifBlank { null }, modifier = Modifier.fillMaxWidth(),
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(Color.White, RoundedCornerShape(14.dp))
                    .padding(16.dp),
            ) {
                BarcodeView(
                    number.trim(), type,
                    onError = if (number.isBlank()) "Scan a card or type its number to see the barcode." else (problem ?: ""),
                )
            }

            Spacer(Modifier.height(4.dp))
            Button(
                onClick = {
                    val picked = pickedLogo
                    if (picked != null) CustomLogos.save(context, draftId, picked)
                    else if (!customOn && existing?.customLogo == true) CustomLogos.delete(context, draftId)
                    val card = (existing ?: Card(id = draftId, name = "", number = "")).copy(
                        customLogo = customOn && (picked != null || savedCustom != null),
                        logoVersion = (existing?.logoVersion ?: 0) + if (picked != null) 1 else 0,
                        name = name.trim(), number = number.trim(), type = type, color = shownColor, note = note.trim(),
                        brandKey = matched?.key, noLogo = noLogo,
                    )
                    vm.save(card)
                    if (existing == null) vm.replace(Screen.Show(card.id)) else vm.back()
                },
                enabled = name.isNotBlank() && number.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Save card") }
            if (name.isBlank() || number.isBlank()) {
                Text(
                    "Add a name and a number to save.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (askDiscard) {
        AlertDialog(
            onDismissRequest = { askDiscard = false },
            title = { Text("Discard your changes?") },
            text = { Text("What you entered on this screen won't be saved.") },
            confirmButton = { TextButton(onClick = { askDiscard = false; vm.back() }) { Text("Discard") } },
            dismissButton = { TextButton(onClick = { askDiscard = false }) { Text("Keep editing") } },
        )
    }
}

/** Reads a picture at a size that's easy to scan, without loading huge photos whole. */
private fun loadBitmap(context: Context, uri: Uri): Bitmap? = try {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1600) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
} catch (e: Exception) {
    null
}
