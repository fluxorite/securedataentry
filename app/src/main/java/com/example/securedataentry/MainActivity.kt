package com.dataentry.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.CardDefaults
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.clickable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val vault = Vault(File(filesDir, DB_FILE))
        setContent {
            MaterialTheme(
                colorScheme = androidx.compose.material3.lightColorScheme(
                    primary = androidx.compose.ui.graphics.Color(0xFFE65100),
                    onPrimary = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
                    secondary = androidx.compose.ui.graphics.Color(0xFFFFB74D),
                    onSecondary = androidx.compose.ui.graphics.Color(0xFF3E2723),
                    background = androidx.compose.ui.graphics.Color(0xFFFFF8EE),
                    onBackground = androidx.compose.ui.graphics.Color(0xFF3E2723),
                    surface = androidx.compose.ui.graphics.Color(0xFFFFFBF5),
                    onSurface = androidx.compose.ui.graphics.Color(0xFF3E2723),
                    surfaceContainerLow = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
                    outline = androidx.compose.ui.graphics.Color(0xFFFFB74D),
                    error = androidx.compose.ui.graphics.Color(0xFFB71C1C)
                ),
                typography = androidx.compose.material3.Typography(
                    headlineMedium = androidx.compose.ui.text.TextStyle(
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                        fontSize = 26.sp
                    ),
                    titleMedium = androidx.compose.ui.text.TextStyle(
                        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                        fontSize = 17.sp
                    ),
                    bodySmall = androidx.compose.ui.text.TextStyle(
                        fontSize = 13.sp
                    )
                ),
                shapes = androidx.compose.material3.Shapes(
                    small = RoundedCornerShape(12.dp),
                    medium = RoundedCornerShape(16.dp),
                    large = RoundedCornerShape(24.dp)
                )
            ) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    App(vault)
                }
            }
        }
    }
}

// ---------- Root: locked -> unlock screen, unlocked -> home screen ----------

@Composable
fun App(vault: Vault) {
    var password by remember { mutableStateOf<CharArray?>(null) }
    val rows = remember { mutableStateListOf<List<String>>() }
    val pw = password

    if (pw == null) {
        UnlockScreen(vault) { newPw, loaded ->
            rows.clear()
            rows.addAll(loaded)
            password = newPw
        }
    } else {
        HomeScreen(
            vault = vault,
            rows = rows,
            password = pw,
            onPasswordChange = { password = it },
            onLock = { rows.clear(); password = null }
        )
    }
}

@Composable
fun PasswordField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()
    )
}

// ---------- Unlock / create password ----------

@Composable
fun UnlockScreen(vault: Vault, onDone: (CharArray, List<List<String>>) -> Unit) {
    val creating = remember { !vault.exists() }
    var pw by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var attempts by remember { mutableStateOf(0) }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Secure Data Entry", style = MaterialTheme.typography.headlineMedium)
        Text("✨ Author: HANSRAJ BHOLA", style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(24.dp))

        PasswordField(if (creating) "Set password (min $MIN_PASSWORD_LENGTH chars)" else "Password", pw) {
            pw = it; error = null
        }
        if (creating) {
            Spacer(Modifier.height(8.dp))
            PasswordField("Confirm password", confirm) { confirm = it; error = null }
        }
        error?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.height(16.dp))

        Button(
            onClick = {
                if (creating) {
                    when {
                        pw.length < MIN_PASSWORD_LENGTH -> error = "Password must be at least $MIN_PASSWORD_LENGTH characters."
                        pw != confirm -> error = "Passwords do not match."
                        else -> {
                            val c = pw.toCharArray()
                            vault.save(emptyList(), c)
                            onDone(c, emptyList())
                        }
                    }
                } else {
                    val c = pw.toCharArray()
                    val loaded = vault.load(c)
                    if (loaded == null) {
                        attempts++
                        error = "Wrong password (attempt $attempts)."
                    } else onDone(c, loaded)
                }
            },
            shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()
        ) { Text(if (creating) "Create database" else "Unlock") }
    }
}

// ---------- Home: search, list, add / edit / delete, menu ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    vault: Vault,
    rows: SnapshotStateList<List<String>>,
    password: CharArray,
    onPasswordChange: (CharArray) -> Unit,
    onLock: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var query by remember { mutableStateOf("") }
    var form by remember { mutableStateOf<Int?>(null) }          // null = list, -1 = new entry, >= 0 = edit index
    var deleteIndex by remember { mutableStateOf<Int?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var showStats by remember { mutableStateOf(false) }
    var showPassword by remember { mutableStateOf(false) }
    var showExportWarning by remember { mutableStateOf(false) }
    val recentChanges = remember { mutableStateListOf<String>() }
    var showRecent by remember { mutableStateOf(false) }

    fun toast(msg: String) { scope.launch { snackbar.showSnackbar(msg) } }
    fun persist() = vault.save(rows, password)

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = try {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            } catch (e: Exception) { null }
            if (text == null) {
                toast("Could not read the file.")
            } else {
                val beforeCount = rows.size
                val (added, problems) = importRows(text, rows)
                val importedNames = rows.drop(beforeCount).map { it[0] }
                if (added > 0) addRecentChange(recentChanges, "Imported $added record(s)" + importedNames.joinToString("") { "\n  " + it })
                if (added > 0) persist()
                toast(
                    "Imported $added record(s)." +
                        if (problems.isNotEmpty()) " Skipped ${problems.size}: ${problems.first()}" else ""
                )
            }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use {
                    it.write(toCsv(rows).toByteArray(Charsets.UTF_8))
                }
                toast("Exported ${rows.size} record(s).")
            } catch (e: Exception) {
                toast("Export failed.")
            }
        }
    }

    BackHandler(enabled = form != null) { form = null }

    val editing = form
    if (editing != null) {
        EntryForm(
            rows = rows,
            index = editing,
            onSave = { row ->
                addRecentChange(recentChanges, (if (editing == -1) "Added: " else "Edited: ") + row[0])
                if (editing == -1) rows.add(row) else rows[editing] = row
                persist()
                form = null
                toast(if (editing == -1) "Entry saved." else "Entry updated.")
            },
            onCancel = { form = null }
        )
    } else {
        val q = query.trim().lowercase()
        val shown = rows.withIndex().filter { iv ->
            q.isEmpty() || (if (q.length <= 3 && q.all { it.isDigit() }) iv.value.getOrNull(1) == q else iv.value.any { it.lowercase().contains(q) })
        }

        Scaffold(
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                TopAppBar(
                    title = { Text("Last 5 changes ›", modifier = Modifier.clickable { showRecent = true }) },
                    actions = {
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "Menu")
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(text = { Text("Statistics") },
                                    onClick = { menuOpen = false; showStats = true })
                                DropdownMenuItem(text = { Text("Import CSV") },
                                    onClick = { menuOpen = false; importLauncher.launch(arrayOf("*/*")) })
                                DropdownMenuItem(text = { Text("Export CSV (not encrypted)") },
                                    onClick = { menuOpen = false; showExportWarning = true })
                                DropdownMenuItem(text = { Text("Change password") },
                                    onClick = { menuOpen = false; showPassword = true })
                                DropdownMenuItem(text = { Text("Lock") },
                                    onClick = { menuOpen = false; onLock() })
                            }
                        }
                    }
                )
            },
            floatingActionButton = {
                FloatingActionButton(onClick = { form = -1 }) {
                    Icon(Icons.Default.Add, contentDescription = "Add entry")
                }
            }
        ) { padding ->
            Column(modifier = Modifier.padding(padding).padding(horizontal = 12.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Search name, mobile, mail, address...") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "${shown.size} of ${rows.size} record(s)",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(vertical = 6.dp)
                )
                if (shown.isEmpty()) Text("No records found.")
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 88.dp)
                ) {
                    items(shown) { iv ->
                        RecordCard(
                            row = iv.value,
                            onEdit = { form = iv.index },
                            onDelete = { deleteIndex = iv.index }
                        )
                    }
                }
            }
        }
    }

    // ----- Dialogs -----

    deleteIndex?.let { idx ->
        AlertDialog(
            onDismissRequest = { deleteIndex = null },
            title = { Text("Delete entry?") },
            text = { Text("${rows[idx][0]} will be deleted permanently.") },
            confirmButton = {
                TextButton(onClick = {
                    addRecentChange(recentChanges, "Deleted: " + rows[idx][0])
                    rows.removeAt(idx)
                    persist()
                    deleteIndex = null
                    toast("Entry deleted.")
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleteIndex = null }) { Text("Cancel") } }
        )
    }

    if (showExportWarning) {
        AlertDialog(
            onDismissRequest = { showExportWarning = false },
            title = { Text("Export CSV") },
            text = { Text("The exported file will NOT be encrypted. Anyone with the file can read it.") },
            confirmButton = {
                TextButton(onClick = {
                    showExportWarning = false
                    exportLauncher.launch("data_export.csv")
                }) { Text("Continue") }
            },
            dismissButton = { TextButton(onClick = { showExportWarning = false }) { Text("Cancel") } }
        )
    }

    if (showRecent) RecentChangesDialog(changes = recentChanges) { showRecent = false }
    if (showStats) {
        val ages = rows.mapNotNull { it[1].toIntOrNull() }
        val domains = rows.map { it[4].substringAfter("@", "") }.filter { it.isNotEmpty() }
            .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(3)
        AlertDialog(
            modifier = Modifier.fillMaxWidth(0.95f),
            onDismissRequest = { showStats = false },
            title = { Text("Statistics") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text("Total records: ${rows.size}")
                    if (ages.isNotEmpty()) {
                        Text("Average age: ${"%.1f".format(ages.average())}")
                        Text("Youngest: ${ages.min()}")
                        Text("Oldest: ${ages.max()}")
                    }
                    if (domains.isNotEmpty()) {
                        Text("Top mail domains: " + domains.joinToString(", ") { "${it.key} (${it.value})" })
                    }
                    Text("Database file : $DB_FILE (${File(context.filesDir, DB_FILE).length()} bytes)")
                    Text("Last saved: ${savedTimeText(File(context.filesDir, DB_FILE), password)}")
                }
            },
            confirmButton = { TextButton(onClick = { showStats = false }) { Text("Close") } }
        )
    }

    if (showPassword) {
        ChangePasswordDialog(
            current = password,
            onDismiss = { showPassword = false },
            onChange = { newPw ->
                vault.save(rows, newPw)
                deleteBackupFile(File(context.filesDir, "$DB_FILE.bak"))
                onPasswordChange(newPw)
                showPassword = false
                toast("Password changed.")
            }
        )
    }
}

@Composable
fun RecordCard(row: List<String>, onEdit: () -> Unit, onDelete: () -> Unit) {
    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(row[0], style = MaterialTheme.typography.titleMedium)
            Text("Age: ${row[1]}")
            Text("Address: ${row[2]}")
            Text("Mobile: ${row[3]}")
            Text("Mail: ${row[4]}")
            if (row[5].isNotEmpty()) Text("Others: ${row[5]}")
            Row {
                TextButton(onClick = onEdit) { Text("Edit") }
                TextButton(onClick = onDelete) { Text("Delete") }
            }
        }
    }
}

// ---------- Add / edit form with validation ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryForm(
    rows: List<List<String>>,
    index: Int,
    onSave: (List<String>) -> Unit,
    onCancel: () -> Unit
) {
    // Duplicate checks ignore the entry being edited
    val fields = remember { entryFields(rows.filterIndexed { i, _ -> i != index }) }
    val values = remember {
        mutableStateListOf<String>().apply {
            addAll(if (index >= 0) rows[index] else List(HEADERS.size) { "" })
        }
    }
    val errors = remember { mutableStateListOf<String>().apply { addAll(List(HEADERS.size) { "" }) } }
    val keyboards = listOf(
        KeyboardType.Text, KeyboardType.Number, KeyboardType.Text,
        KeyboardType.Phone, KeyboardType.Email, KeyboardType.Text
    )

    BackHandler { onCancel() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (index >= 0) "Edit entry" else "New entry") },
                navigationIcon = { TextButton(onClick = onCancel) { Text("Cancel") } }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            fields.forEachIndexed { i, f ->
                OutlinedTextField(
                    value = values[i],
                    onValueChange = { values[i] = it; errors[i] = "" },
                    label = { Text(f.label) },
                    supportingText = { Text(if (errors[i].isNotEmpty()) errors[i] else f.hint) },
                    isError = errors[i].isNotEmpty(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = keyboards[i]),
                    shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()
                )
            }
            Button(
                onClick = {
                    val cleaned = mutableListOf<String>()
                    var ok = true
                    fields.forEachIndexed { i, f ->
                        val v = f.clean(values[i])
                        val err = f.check(v)
                        if (err != null) { errors[i] = err; ok = false } else errors[i] = ""
                        cleaned.add(v)
                    }
                    if (ok) onSave(cleaned)
                },
                shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()
            ) { Text("Save") }
        }
    }
}

// ---------- Change password ----------

@Composable
fun ChangePasswordDialog(current: CharArray, onDismiss: () -> Unit, onChange: (CharArray) -> Unit) {
    var cur by remember { mutableStateOf("") }
    var newPw by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        shape = RoundedCornerShape(24.dp),
        onDismissRequest = onDismiss,
        title = { Text("Change password") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PasswordField("Current password", cur) { cur = it; error = null }
                PasswordField("New password (min $MIN_PASSWORD_LENGTH chars)", newPw) { newPw = it; error = null }
                PasswordField("Confirm new password", confirm) { confirm = it; error = null }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                when {
                    !cur.toCharArray().contentEquals(current) -> error = "Wrong current password."
                    newPw.length < MIN_PASSWORD_LENGTH -> error = "Password must be at least $MIN_PASSWORD_LENGTH characters."
                    newPw != confirm -> error = "Passwords do not match."
                    else -> onChange(newPw.toCharArray())
                }
            }) { Text("Change") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
