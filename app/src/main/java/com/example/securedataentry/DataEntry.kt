package com.dataentry.app

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlin.system.exitProcess

// ANSI color codes
const val RESET = "\u001B[0m"
const val BOLD = "\u001B[1m"
const val RED = "\u001B[31m"
const val GREEN = "\u001B[32m"
const val YELLOW = "\u001B[33m"
const val BLUE = "\u001B[34m"
const val MAGENTA = "\u001B[35m"
const val CYAN = "\u001B[36m"

const val DB_FILE = "data_entry.enc"
const val MIN_PASSWORD_LENGTH = 8
val HEADERS = listOf("Name", "Age", "Address", "Mobile", "Mail", "Others")

// Menu option -> text shown in the "What next?" prompt for repeating that option
val ACTION_NAMES = mapOf(
    "1" to "Add another entry",
    "2" to "Back to menu",
    "3" to "View another column",
    "4" to "Search another name",
    "5" to "Search another mobile number",
    "6" to "Open another CSV file",
    "7" to "Export again",
    "8" to "Delete another entry",
    "9" to "Search again",
    "10" to "Edit another entry",
    "11" to "Change password again",
    "12" to "Back to menu"
)

enum class Next { AGAIN, MENU, EXIT }

class Session(var password: CharArray, val rows: MutableList<List<String>>)

// ---------- Encryption (AES-256-GCM + PBKDF2) ----------

fun deriveKey(password: CharArray, salt: ByteArray): SecretKeySpec {
    val spec = PBEKeySpec(password, salt, 65536, 256)
    val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    return SecretKeySpec(bytes, "AES")
}

fun encrypt(plain: String, password: CharArray): ByteArray {
    val rnd = SecureRandom()
    val salt = ByteArray(16).also { rnd.nextBytes(it) }
    val iv = ByteArray(12).also { rnd.nextBytes(it) }
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, deriveKey(password, salt), GCMParameterSpec(128, iv))
    return salt + iv + cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
}

fun decrypt(data: ByteArray, password: CharArray): String? {
    return try {
        val salt = data.copyOfRange(0, 16)
        val iv = data.copyOfRange(16, 28)
        val body = data.copyOfRange(28, data.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, deriveKey(password, salt), GCMParameterSpec(128, iv))
        String(cipher.doFinal(body), Charsets.UTF_8)
    } catch (e: Exception) {
        null
    }
}

// ---------- CSV helpers ----------

fun escapeCsv(value: String): String {
    val safe = value.replace("\"", "\"\"")
    return if (safe.contains(",") || safe.contains("\"") || safe.contains("\n")) "\"$safe\"" else safe
}

fun toCsv(rows: List<List<String>>): String {
    val sb = StringBuilder()
    sb.append(HEADERS.joinToString(",")).append("\n")
    for (r in rows) sb.append(r.joinToString(",") { escapeCsv(it) }).append("\n")
    return sb.toString()
}

fun parseCsv(text: String): List<List<String>> {
    val rows = mutableListOf<List<String>>()
    var row = mutableListOf<String>()
    val cell = StringBuilder()
    var inQuotes = false
    var i = 0
    val src = text.removePrefix("\uFEFF")
    while (i < src.length) {
        val c = src[i]
        if (inQuotes) {
            if (c == '"') {
                if (i + 1 < src.length && src[i + 1] == '"') {
                    cell.append('"'); i++
                } else inQuotes = false
            } else cell.append(c)
        } else {
            when (c) {
                '"' -> inQuotes = true
                ',' -> { row.add(cell.toString()); cell.clear() }
                '\r' -> {}
                '\n' -> {
                    row.add(cell.toString()); cell.clear()
                    rows.add(row); row = mutableListOf()
                }
                else -> cell.append(c)
            }
        }
        i++
    }
    if (cell.isNotEmpty() || row.isNotEmpty()) {
        row.add(cell.toString()); rows.add(row)
    }
    return rows
}

fun normalizeRow(r: List<String>): List<String> =
    List(HEADERS.size) { idx -> r.getOrNull(idx)?.trim() ?: "" }

// ---------- Validation ----------

class Field(
    val label: String,
    val hint: String,
    val clean: (String) -> String,
    val check: (String) -> String?   // returns an error message, or null if valid
)

val NAME_REGEX = Regex("^[\\p{L}\\p{M}][\\p{L}\\p{M} .'\\-]+$")
val MAIL_REGEX = Regex("^[A-Za-z0-9._%+\\-]+@[A-Za-z0-9\\-]+(\\.[A-Za-z0-9\\-]+)*\\.[A-Za-z]{2,}$")
val MOBILE_REGEX = Regex("^[6-9][0-9]{9}$")

fun normalizeMobile(v: String): String {
    var d = v.replace(Regex("[\\s\\-]"), "")
    if (d.startsWith("+91")) d = d.substring(3)
    else if (d.startsWith("91") && d.length == 12) d = d.substring(2)
    else if (d.startsWith("0") && d.length == 11) d = d.substring(1)
    return d
}

// 'rows' = the records to check duplicates against
fun entryFields(rows: List<List<String>>): List<Field> = listOf(
    Field("Name", "letters only, min 2 characters",
        { it.trim().replace(Regex("\\s+"), " ") },
        { if (!NAME_REGEX.matches(it)) "Invalid name. Use letters only (min 2 characters)." else null }),
    Field("Age", "number between 1 and 120",
        { it.trim() },
        { val n = it.toIntOrNull(); if (n == null || n !in 1..120) "Invalid age. Enter a number between 1 and 120." else null }),
    Field("Address", "min 3 characters",
        { it.trim().replace(Regex("\\s+"), " ") },
        { if (it.length < 3) "Address is too short." else null }),
    Field("Mobile", "10 digits, starts with 6-9 (+91 is allowed)",
        { normalizeMobile(it) },
        {
            if (!MOBILE_REGEX.matches(it)) "Invalid mobile number. Enter 10 digits starting with 6, 7, 8 or 9."
            else if (rows.any { r -> r[3] == it }) "This mobile number already exists."
            else null
        }),
    Field("Mail", "example: name@gmail.com",
        { it.trim().lowercase() },
        {
            if (!MAIL_REGEX.matches(it)) "Invalid email address."
            else if (rows.any { r -> r[4].equals(it, ignoreCase = true) }) "This email already exists."
            else null
        }),
    Field("Others", "optional, press Enter to skip",
        { it.trim() },
        { null })
)

// Validates and cleans a full row (used for CSV import). Returns Pair(cleanRow, errorMessage).
fun validateRow(r: List<String>, rows: List<List<String>>): Pair<List<String>?, String?> {
    val n = normalizeRow(r)
    val fields = entryFields(rows)
    val out = mutableListOf<String>()
    for (i in fields.indices) {
        val v = fields[i].clean(n[i])
        val err = fields[i].check(v)
        if (err != null) return Pair(null, "${fields[i].label}: $err")
        out.add(v)
    }
    return Pair(out, null)
}

// ---------- UI helpers ----------

fun ask(label: String): String {
    print("$CYAN$label$RESET")
    val line = readlnOrNull()
    if (line == null) {
        println("\n${RED}Input closed. Exiting.$RESET")
        exitProcess(0)
    }
    return line.trim()
}

fun isBack(s: String): Boolean = s.equals("b", ignoreCase = true)

fun readSecret(label: String): CharArray {
    val console = System.console()
    print("$CYAN$label$RESET")
    if (console != null) return console.readPassword() ?: CharArray(0)
    val line = readlnOrNull()
    if (line == null) {
        println("\n${RED}Input closed. Exiting.$RESET")
        exitProcess(0)
    }
    return line.toCharArray()
}

fun printTable(headers: List<String>, rows: List<List<String>>) {
    if (rows.isEmpty()) {
        println("${YELLOW}No records found.$RESET")
        return
    }
    val widths = headers.indices.map { c ->
        maxOf(headers[c].length, rows.maxOf { it.getOrNull(c)?.length ?: 0 })
    }
    val line = "+" + widths.joinToString("+") { "-".repeat(it + 2) } + "+"
    println("$BLUE$line$RESET")
    println(
        "$BLUE|$RESET" + headers.indices.joinToString("$BLUE|$RESET") {
            " $BOLD$MAGENTA${headers[it].padEnd(widths[it])}$RESET "
        } + "$BLUE|$RESET"
    )
    println("$BLUE$line$RESET")
    for (r in rows) {
        println(
            "$BLUE|$RESET" + headers.indices.joinToString("$BLUE|$RESET") {
                " ${(r.getOrNull(it) ?: "").padEnd(widths[it])} "
            } + "$BLUE|$RESET"
        )
    }
    println("$BLUE$line$RESET")
    println("${GREEN}Total: ${rows.size} record(s)$RESET")
}

fun printBanner() {
    println("$CYAN$BOLD======================================$RESET")
    println("$CYAN$BOLD     SECURE DATA ENTRY TERMINAL      $RESET")
    println("$CYAN$BOLD======================================$RESET")
    println("${MAGENTA}Author: Hansraj Bhola$RESET")
    println("${MAGENTA}Repo: https://github.com/fluxorite/securedataentry$RESET\n")
}

fun printMenu() {
    println("\n$BOLD$YELLOW============ MAIN MENU ============$RESET")
    println("${GREEN} 1.$RESET Add new entry")
    println("${GREEN} 2.$RESET View all data (table)")
    println("${GREEN} 3.$RESET View a single column")
    println("${GREEN} 4.$RESET Search by name")
    println("${GREEN} 5.$RESET Search by mobile number")
    println("${GREEN} 6.$RESET Open a CSV / encrypted (.enc) file")
    println("${GREEN} 7.$RESET Export decrypted CSV")
    println("${GREEN} 8.$RESET Delete an entry")
    println("${GREEN} 9.$RESET Search in all fields (mail, address, others...)")
    println("${GREEN}10.$RESET Edit an entry")
    println("${GREEN}11.$RESET Change password")
    println("${GREEN}12.$RESET Statistics")
    println("${RED} 0.$RESET Exit")
}

// B = repeat the same option, N = main menu, E = exit
fun askNext(actionName: String, allowBack: Boolean = true): Next {
    val keys = if (allowBack) "B/N/E" else "N/E"
    println()
    if (allowBack) println("${GREEN}[B]$RESET Back  -> $actionName")
    println("${GREEN}[N]$RESET Next  -> Main menu")
    println("${RED}[E]$RESET Exit")
    while (true) {
        val a = ask("What next? [$keys]: ").lowercase()
        when {
            allowBack && (a == "b" || a == "back") -> return Next.AGAIN
            a == "n" || a == "next" -> return Next.MENU
            a == "e" || a == "exit" -> return Next.EXIT
            else -> println("${YELLOW}Please type $keys.$RESET")
        }
    }
}

fun askYes(label: String): Boolean {
    val a = ask(label).lowercase()
    return a == "y" || a == "yes"
}

// Safe save: writes a temp file, keeps a .bak of the previous version, then replaces the database
fun saveDb(rows: List<List<String>>, password: CharArray) {
    val target = File(DB_FILE)
    val tmp = File("$DB_FILE.tmp")
    tmp.writeBytes(encrypt(toCsv(rows), password))
    if (target.exists()) {
        Files.copy(target.toPath(), File("$DB_FILE.bak").toPath(), StandardCopyOption.REPLACE_EXISTING)
    }
    Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
}

fun setNewPassword(label: String = "Set a new password"): CharArray? {
    while (true) {
        val password = readSecret("$label (min $MIN_PASSWORD_LENGTH chars, empty = cancel): ")
        if (password.isEmpty()) return null
        if (password.size < MIN_PASSWORD_LENGTH) {
            println("${RED}Password must be at least $MIN_PASSWORD_LENGTH characters.$RESET")
            continue
        }
        val confirm = readSecret("Confirm password: ")
        if (!password.contentEquals(confirm)) {
            println("${RED}Passwords do not match. Try again.$RESET")
            continue
        }
        return password
    }
}

fun decryptWithAttempts(data: ByteArray, label: String): String? {
    var attempts = 0
    while (attempts < 3) {
        val pw = readSecret(label)
        val text = decrypt(data, pw)
        if (text != null) return text
        attempts++
        println("${RED}❌ Wrong password.$RESET")
    }
    return null
}

// Asks every field one by one. 'b' goes back one field; 'b' on the first field cancels.
fun collectEntry(rows: List<List<String>>): List<String>? {
    val fields = entryFields(rows)
    val values = MutableList(fields.size) { "" }
    println("${YELLOW}Type 'b' at any prompt to go back.$RESET")
    var i = 0
    while (i < fields.size) {
        val f = fields[i]
        val input = ask("Enter ${f.label} (${f.hint}): ")
        if (isBack(input)) {
            if (i == 0) return null
            i--
            continue
        }
        val v = f.clean(input)
        val err = f.check(v)
        if (err != null) {
            println("${RED}❌ $err$RESET")
            continue
        }
        values[i] = v
        i++
    }
    return values
}

// Shows a numbered table and returns the chosen index, or null if the user pressed 'b'
fun pickEntry(s: Session, prompt: String): Int? {
    println()
    printTable(listOf("No.") + HEADERS, s.rows.mapIndexed { i, r -> listOf("${i + 1}") + r })
    while (true) {
        val x = ask("$prompt (b = back): ")
        if (isBack(x)) return null
        val n = x.toIntOrNull()
        if (n != null && n in 1..s.rows.size) return n - 1
        println("${RED}Invalid entry number.$RESET")
    }
}

// ---------- Actions (return true = finished, false = cancelled -> main menu) ----------

fun actAdd(s: Session): Boolean {
    println("\n$BLUE$BOLD--- New Entry ---$RESET")
    val entry = collectEntry(s.rows)
    if (entry == null) {
        println("${YELLOW}↩ Cancelled.$RESET")
        return false
    }
    println()
    printTable(HEADERS, listOf(entry))
    if (askYes("Save this entry? (y/n): ")) {
        s.rows.add(entry)
        saveDb(s.rows, s.password)
        println("${GREEN}✅ Entry saved (encrypted).$RESET")
    } else {
        println("${YELLOW}Entry discarded.$RESET")
    }
    return true
}

fun actViewAll(s: Session): Boolean {
    println()
    printTable(HEADERS, s.rows)
    return true
}

fun actViewColumn(s: Session): Boolean {
    HEADERS.forEachIndexed { i, h -> println("${GREEN}${i + 1}.$RESET $h") }
    while (true) {
        val x = ask("Select column number (b = back): ")
        if (isBack(x)) return false
        val n = x.toIntOrNull()
        if (n == null || n !in 1..HEADERS.size) {
            println("${RED}Invalid column.$RESET")
            continue
        }
        println()
        printTable(listOf("No.", HEADERS[n - 1]), s.rows.mapIndexed { i, r -> listOf("${i + 1}", r[n - 1]) })
        return true
    }
}

fun actSearchName(s: Session): Boolean {
    while (true) {
        val x = ask("Enter name to search (b = back): ")
        if (isBack(x)) return false
        if (x.isEmpty()) {
            println("${YELLOW}Search text is empty.$RESET")
            continue
        }
        val q = x.lowercase()
        println()
        printTable(HEADERS, s.rows.filter { it[0].lowercase().contains(q) })
        return true
    }
}

fun actSearchMobile(s: Session): Boolean {
    while (true) {
        val x = ask("Enter mobile number to search (b = back): ")
        if (isBack(x)) return false
        val q = normalizeMobile(x)
        if (q.isEmpty()) {
            println("${YELLOW}Search text is empty.$RESET")
            continue
        }
        println()
        printTable(HEADERS, s.rows.filter { it[3].contains(q) })
        return true
    }
}

fun actSearchAll(s: Session): Boolean {
    while (true) {
        val x = ask("Enter text to search in all fields (b = back): ")
        if (isBack(x)) return false
        if (x.isEmpty()) {
            println("${YELLOW}Search text is empty.$RESET")
            continue
        }
        val q = x.lowercase()
        println()
        printTable(HEADERS, s.rows.filter { r -> r.any { it.lowercase().contains(q) } })
        return true
    }
}

fun actOpenCsv(s: Session): Boolean {
    val path = ask("Enter CSV / .enc file path (b = back): ")
    if (isBack(path)) return false
    val f = File(path)
    if (!f.exists() || !f.isFile) {
        println("${RED}❌ File not found: $path$RESET")
        return true
    }

    val text: String? = if (f.name.endsWith(".enc", ignoreCase = true)) {
        println("${YELLOW}🔒 Encrypted file detected.$RESET")
        decryptWithAttempts(f.readBytes(), "Enter password for this file: ")
    } else {
        try { f.readText() } catch (e: Exception) { null }
    }
    if (text == null) {
        println("${RED}❌ Could not open the file.$RESET")
        return true
    }

    val parsed = parseCsv(text)
    if (parsed.isEmpty()) {
        println("${YELLOW}The file is empty.$RESET")
        return true
    }
    val head = parsed[0]
    val body = parsed.drop(1).map { r -> List(head.size) { r.getOrNull(it) ?: "" } }
    println()
    printTable(head, body)

    val isSelf = f.canonicalPath == File(DB_FILE).canonicalPath
    if (isSelf || body.isEmpty()) return true

    if (askYes("Import these rows into the encrypted database? (y/n): ")) {
        // Map columns by header name when possible, otherwise by position
        val map = HEADERS.map { h -> head.indexOfFirst { it.trim().equals(h, ignoreCase = true) } }
        val useMap = map.any { it >= 0 }
        var added = 0
        val problems = mutableListOf<String>()
        body.forEachIndexed { idx, r ->
            val mapped = if (useMap) List(HEADERS.size) { i -> if (map[i] >= 0) r.getOrNull(map[i]) ?: "" else "" } else r
            val (clean, err) = validateRow(mapped, s.rows)
            if (clean == null) problems.add("Row ${idx + 1}: $err")
            else { s.rows.add(clean); added++ }
        }
        if (added > 0) saveDb(s.rows, s.password)
        println("${GREEN}✅ Imported $added record(s).$RESET")
        if (problems.isNotEmpty()) {
            println("${YELLOW}⚠️ Skipped ${problems.size} row(s):$RESET")
            problems.take(10).forEach { println("${YELLOW}  - $it$RESET") }
            if (problems.size > 10) println("${YELLOW}  ... and ${problems.size - 10} more.$RESET")
        }
    }
    return true
}

fun actExport(s: Session): Boolean {
    val out0 = ask("Export file name (default: data_export.csv, b = back): ")
    if (isBack(out0)) return false
    val out = if (out0.isEmpty()) "data_export.csv" else out0
    val outFile = File(out)
    if (outFile.exists() && !askYes("${YELLOW}'$out' already exists. Overwrite? (y/n): $RESET")) {
        println("${YELLOW}Export cancelled.$RESET")
        return true
    }
    println("${YELLOW}⚠️ The exported file will NOT be encrypted.$RESET")
    if (askYes("Continue? (y/n): ")) {
        outFile.writeText(toCsv(s.rows))
        println("${GREEN}✅ Exported ${s.rows.size} record(s) to '$out'.$RESET")
    } else {
        println("${YELLOW}Export cancelled.$RESET")
    }
    return true
}

fun actDelete(s: Session): Boolean {
    if (s.rows.isEmpty()) {
        println("${YELLOW}No records to delete.$RESET")
        return true
    }
    val idx = pickEntry(s, "Enter entry number to delete") ?: return false
    println()
    printTable(HEADERS, listOf(s.rows[idx]))
    if (askYes("${RED}Delete this entry permanently? (y/n): $RESET")) {
        s.rows.removeAt(idx)
        saveDb(s.rows, s.password)
        println("${GREEN}🗑️ Entry deleted.$RESET")
    } else {
        println("${YELLOW}Delete cancelled.$RESET")
    }
    return true
}

fun actEdit(s: Session): Boolean {
    if (s.rows.isEmpty()) {
        println("${YELLOW}No records to edit.$RESET")
        return true
    }
    val idx = pickEntry(s, "Enter entry number to edit") ?: return false
    val row = s.rows[idx].toMutableList()
    // Duplicate checks must ignore the entry being edited
    val fields = entryFields(s.rows.filterIndexed { i, _ -> i != idx })
    var changed = false

    while (true) {
        println()
        printTable(HEADERS, listOf(row))
        HEADERS.forEachIndexed { i, h -> println("${GREEN}${i + 1}.$RESET $h") }
        val c = ask("Field number to edit (s = save, b = cancel): ").lowercase()

        if (isBack(c)) {
            if (changed && !askYes("Discard your changes? (y/n): ")) continue
            println("${YELLOW}↩ Edit cancelled.$RESET")
            return false
        }
        if (c == "s") {
            if (!changed) {
                println("${YELLOW}No changes made.$RESET")
                return true
            }
            if (askYes("Save changes? (y/n): ")) {
                s.rows[idx] = row
                saveDb(s.rows, s.password)
                println("${GREEN}✅ Entry updated (encrypted).$RESET")
            } else {
                println("${YELLOW}Changes discarded.$RESET")
            }
            return true
        }
        val n = c.toIntOrNull()
        if (n == null || n !in 1..HEADERS.size) {
            println("${RED}Invalid field number.$RESET")
            continue
        }
        val f = fields[n - 1]
        while (true) {
            val input = ask("New ${f.label} (${f.hint}, b = back): ")
            if (isBack(input)) break
            val v = f.clean(input)
            val err = f.check(v)
            if (err != null) {
                println("${RED}❌ $err$RESET")
                continue
            }
            row[n - 1] = v
            changed = true
            break
        }
    }
}

fun actChangePassword(s: Session): Boolean {
    val cur = readSecret("Enter current password (empty = cancel): ")
    if (cur.isEmpty()) return false
    if (!cur.contentEquals(s.password)) {
        println("${RED}❌ Wrong current password.$RESET")
        return true
    }
    val newPw = setNewPassword("Enter new password") ?: return false
    s.password = newPw
    saveDb(s.rows, s.password)
    println("${GREEN}🔑 Password changed. Database re-encrypted.$RESET")
    return true
}

fun actStats(s: Session): Boolean {
    println("\n$BOLD$YELLOW--- Statistics ---$RESET")
    println("${GREEN}Total records :$RESET ${s.rows.size}")
    val ages = s.rows.mapNotNull { it[1].toIntOrNull() }
    if (ages.isNotEmpty()) {
        println("${GREEN}Average age   :$RESET ${"%.1f".format(ages.average())}")
        println("${GREEN}Youngest      :$RESET ${ages.min()}")
        println("${GREEN}Oldest        :$RESET ${ages.max()}")
    }
    val domains = s.rows.map { it[4].substringAfter("@", "") }.filter { it.isNotEmpty() }
        .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(3)
    if (domains.isNotEmpty()) {
        println("${GREEN}Top mail domains:$RESET " + domains.joinToString(", ") { "${it.key} (${it.value})" })
    }
    return true
}

fun runAction(choice: String, s: Session): Boolean = when (choice) {
    "1" -> actAdd(s)
    "2" -> actViewAll(s)
    "3" -> actViewColumn(s)
    "4" -> actSearchName(s)
    "5" -> actSearchMobile(s)
    "6" -> actOpenCsv(s)
    "7" -> actExport(s)
    "8" -> actDelete(s)
    "9" -> actSearchAll(s)
    "10" -> actEdit(s)
    "11" -> actChangePassword(s)
    "12" -> actStats(s)
    else -> false
}

fun goodbye() {
    println("\n${RED}🛑 Goodbye! Data is safe in '$DB_FILE'.$RESET")
}

// ---------- Main ----------

fun main() {
    printBanner()
    val dbFile = File(DB_FILE)
    val rows = mutableListOf<List<String>>()
    val password: CharArray

    if (dbFile.exists() && dbFile.length() > 0L) {
        var attempts = 0
        var pw: CharArray
        while (true) {
            pw = readSecret("Enter password: ")
            val text = decrypt(dbFile.readBytes(), pw)
            if (text != null) {
                parseCsv(text).drop(1).forEach { rows.add(normalizeRow(it)) }
                println("${GREEN}🔓 Database unlocked. ${rows.size} record(s) loaded.$RESET")
                break
            }
            attempts++
            println("${RED}❌ Wrong password.$RESET")
            if (attempts >= 3) {
                println("${RED}Too many attempts. Exiting.$RESET")
                return
            }
        }
        password = pw
    } else {
        println("${YELLOW}No database found. Creating a new encrypted database.$RESET")
        val pw = setNewPassword()
        if (pw == null) {
            println("${RED}Password is required. Exiting.$RESET")
            return
        }
        password = pw
        saveDb(rows, password)
        println("${GREEN}📁 Created encrypted database: $DB_FILE$RESET")
    }

    val session = Session(password, rows)

    while (true) {
        printMenu()
        val choice = ask("Select option: ")

        if (choice == "0") {
            goodbye()
            return
        }
        if (!ACTION_NAMES.containsKey(choice)) {
            println("${RED}Invalid option.$RESET")
            continue
        }

        var running = true
        while (running) {
            val finished = runAction(choice, session)
            if (!finished) {
                running = false   // cancelled with 'b' -> main menu
            } else {
                when (askNext(ACTION_NAMES.getValue(choice), choice != "2" && choice != "12")) {
                    // repeat the same option; options with no input (2, 12) go to the main menu
                    Next.AGAIN -> if (choice == "2" || choice == "12") running = false
                    Next.MENU -> running = false
                    Next.EXIT -> { goodbye(); return }
                }
            }
        }
    }
}

fun dbInfoLines(file: File, bakFile: File): List<String> {
    val lines = mutableListOf<String>()
    if (file.exists()) {
        lines.add("Database file : ${file.name} (${file.length()} bytes)")
        val stamp = java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a")
            .format(java.util.Date(file.lastModified()))
        lines.add("Last saved    : $stamp")
    }
    return lines
}

fun deleteBackupFile(bakFile: File) {
    if (bakFile.exists()) bakFile.delete()
}
class Vault(private val file: File) {
    private val bakFile = File("${file.path}.bak")
    private val tmpFile = File("${file.path}.tmp")

    fun exists(): Boolean = file.exists()

    fun save(rows: List<List<String>>, password: CharArray) {
        file.parentFile?.mkdirs()
        tmpFile.writeBytes(encrypt(savedHeader() + toCsv(rows), password))
        if (file.exists()) {
            Files.copy(file.toPath(), bakFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
        Files.move(tmpFile.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }

    fun load(password: CharArray): List<List<String>>? {
        if (!file.exists()) return emptyList()
        return try {
            val plain = decrypt(file.readBytes(), password) ?: return null
            parseCsv(stripSavedLine(plain)).drop(1).map { normalizeRow(it) }
        } catch (_: Exception) {
            null
        }
    }

    fun deleteBackup(): Boolean = if (bakFile.exists()) bakFile.delete() else false
}

fun importRows(text: String, existing: MutableList<List<String>>): Pair<Int, List<String>> {
    val parsed = parseCsv(text)
    if (parsed.isEmpty()) return 0 to listOf("Empty CSV file.")
    val startIdx = if (parsed.first().any { it.equals("Name", ignoreCase = true) || it.equals("Mobile", ignoreCase = true) }) 1 else 0
    val problems = mutableListOf<String>()
    var added = 0
    for (i in startIdx until parsed.size) {
        val (valid, err) = validateRow(parsed[i], existing)
        if (valid != null) {
            existing.add(valid)
            added++
        } else if (err != null) {
            problems.add("Row ${i + 1}: $err")
        }
    }
    return added to problems
}

fun savedHeader(): String = "#saved=" + System.currentTimeMillis() + "\n"

fun stripSavedLine(text: String): String =
    if (text.startsWith("#saved=")) text.substringAfter('\n') else text

fun savedTimeText(file: File, password: CharArray): String {
    if (!file.exists()) return "Unknown"
    val plain = try { decrypt(file.readBytes(), password) } catch (_: Exception) { null } ?: return "Unknown"
    val line = plain.lineSequence().firstOrNull { it.startsWith("#saved=") } ?: return "Unknown"
    val millis = line.removePrefix("#saved=").trim().toLongOrNull() ?: return "Unknown"
    return java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a").format(java.util.Date(millis))
}
