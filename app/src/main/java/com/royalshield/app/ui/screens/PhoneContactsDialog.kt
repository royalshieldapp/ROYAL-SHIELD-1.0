package com.royalshield.app.ui.screens

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.royalshield.app.emergencyNumber
import com.royalshield.app.ui.theme.RoyalGold
import kotlinx.coroutines.*

data class PhoneEntry(val name: String, val number: String, val thumbnail: Uri?)

class PhoneContactsViewModel(app: Application) : AndroidViewModel(app) {
    var entries by mutableStateOf<List<PhoneEntry>>(emptyList())
        private set
    var status by mutableStateOf("")
        private set
    private var job: Job? = null

    fun clear() {
        job?.cancel()
        entries = emptyList()
        status = ""
    }

    fun load(uri: Uri = Phone.CONTENT_URI) {
        clear()
        status = "Loading contacts…"
        job = viewModelScope.launch {
            try {
                entries = withContext(Dispatchers.IO) {
                    val context = getApplication<Application>()
                    val columns = arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER, Phone.PHOTO_THUMBNAIL_URI)
                    val rows = linkedMapOf<String, PhoneEntry>()
                    context.contentResolver.query(uri, columns, null, null, null)?.use { cursor ->
                        while (cursor.moveToNext()) {
                            ensureActive()
                            val number = emergencyNumber(context, cursor.getString(1).orEmpty()) ?: continue
                            val name = cursor.getString(0)?.trim().orEmpty().ifEmpty { number }
                            val photo = cursor.getString(2)?.let(Uri::parse)?.takeIf {
                                it.scheme == "content" && it.authority == Phone.CONTENT_URI.authority
                            }
                            rows.putIfAbsent(number, PhoneEntry(name, number, photo))
                        }
                    }
                    rows.values.sortedBy { it.name.lowercase() }
                }
                status = if (entries.isEmpty()) "No compatible phone numbers found." else ""
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                status = "Could not read contacts. Try the Android picker or add manually."
            }
        }
    }
}

@Composable
internal fun PhoneContactsDialog(
    saved: Set<String>,
    onClose: () -> Unit,
    onAdd: (List<PhoneEntry>) -> Unit,
    vm: PhoneContactsViewModel = viewModel()
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var notice by remember { mutableStateOf("") }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) { notice = ""; vm.load() } else notice = "Access denied. You can still pick one number."
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            result.data?.data?.takeIf { it.scheme == "content" }?.let {
                selected = emptySet()
                notice = ""
                vm.load(it)
            }
        }
    }
    DisposableEffect(vm) {
        if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) vm.load()
        onDispose { vm.clear() }
    }
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = Color(0xFF141414),
        title = { Text("Phone contacts", color = RoyalGold) },
        text = {
            Column {
                Text("Only selected numbers receive SOS alerts and your available location. Your address book stays on this device.", color = Color.White)
                if (vm.entries.isEmpty()) {
                    TextButton(onClick = { permission.launch(Manifest.permission.READ_CONTACTS) }) {
                        Text("Browse my contacts", color = RoyalGold)
                    }
                    TextButton(onClick = {
                        runCatching { picker.launch(Intent(Intent.ACTION_PICK, Phone.CONTENT_URI)) }
                            .onFailure { notice = "Picker unavailable. Add a number manually." }
                    }) { Text("Pick one with Android", color = RoyalGold) }
                }
                if (notice.isNotEmpty() || vm.status.isNotEmpty()) Text(notice.ifEmpty { vm.status }, color = Color.LightGray)
                if (vm.entries.isNotEmpty()) {
                    OutlinedTextField(query, { query = it }, singleLine = true, placeholder = { Text("Name or number") },
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White))
                    val filtered = remember(query, vm.entries) {
                        vm.entries.filter { it.name.contains(query, true) || it.number.contains(query.filterNot(Char::isWhitespace)) }
                    }
                    LazyColumn(Modifier.heightIn(max = 320.dp)) {
                        items(filtered, key = { it.number }) { row ->
                            val added = row.number in saved
                            val checked = row.number in selected
                            Row(Modifier.fillMaxWidth().clickable(enabled = !added) {
                                selected = if (checked) selected - row.number else selected + row.number
                            }.padding(vertical = 10.dp)) {
                                row.thumbnail?.let { AsyncImage(it, null, Modifier.size(32.dp).clip(CircleShape)) }
                                Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
                                    Text(row.name, color = Color.White)
                                    Text(row.number, color = Color.LightGray)
                                }
                                Checkbox(added || checked, null, enabled = !added, colors = CheckboxDefaults.colors(checkedColor = RoyalGold))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = selected.isNotEmpty(), onClick = { onAdd(vm.entries.filter { it.number in selected }) }) {
                Text("Add (${selected.size})", color = RoyalGold)
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel", color = Color.White) } }
    )
}
