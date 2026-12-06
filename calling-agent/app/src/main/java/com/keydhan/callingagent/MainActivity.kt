package com.keydhan.callingagent

import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Share
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.lifecycle.lifecycleScope
import com.keydhan.callingagent.data.AppDatabase
import com.keydhan.callingagent.data.ExcelCrm
import com.keydhan.callingagent.data.LeadEntity
import com.keydhan.callingagent.data.CallHistoryEntity
import com.keydhan.callingagent.data.BackupExcel
import com.keydhan.callingagent.data.CrmBackup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import org.json.JSONObject

private fun formatDobInput(value: String): String {
    val digits = value.filter(Char::isDigit).take(8)
    return buildString {
        digits.forEachIndexed { index, char ->
            if (index == 2 || index == 4) append('/')
            append(char)
        }
    }
}

private fun formattedDobValue(input: TextFieldValue): TextFieldValue {
    val digits = input.text.filter(Char::isDigit).take(8)
    val formatted = formatDobInput(digits)
    val digitsBeforeCursor = input.text.take(input.selection.start.coerceIn(0, input.text.length)).count(Char::isDigit)
    val cursor = (digitsBeforeCursor +
        (if (digitsBeforeCursor >= 2) 1 else 0) +
        (if (digitsBeforeCursor >= 4) 1 else 0)).coerceIn(0, formatted.length)
    return TextFieldValue(formatted, selection = TextRange(cursor))
}

private fun birthdayAlert(dob: String): String {
    val parts = dob.trim().split("/")
    if (parts.size != 3) return ""
    val day = parts[0].toIntOrNull() ?: return ""
    val month = parts[1].toIntOrNull() ?: return ""
    val year = parts[2].toIntOrNull() ?: return ""
    val birthDate = runCatching { java.time.LocalDate.of(year, month, day) }.getOrNull() ?: return ""
    val today = java.time.LocalDate.now()
    var nextBirthday = runCatching { birthDate.withYear(today.year) }.getOrElse {
        java.time.LocalDate.of(today.year, 2, 28)
    }
    if (nextBirthday.isBefore(today)) nextBirthday = runCatching { birthDate.withYear(today.year + 1) }.getOrElse {
        java.time.LocalDate.of(today.year + 1, 2, 28)
    }
    return when (java.time.temporal.ChronoUnit.DAYS.between(today, nextBirthday)) {
        0L -> "🎂 Birthday Today"
        1L -> "🎂 Birthday Tomorrow"
        else -> ""
    }
}

@Composable
private fun SelectionDropdown(
    label: String,
    value: String,
    options: List<String>,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(if (value.isBlank()) label else value)
                Text("▾")
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    onClick = { onSelect(option); expanded = false }
                )
            }
        }
    }
}

private fun formatCustomerName(value: String): String =
    value.trim().split(Regex("\\s+")).filter { it.isNotBlank() }.joinToString(" ") { word ->
        word.lowercase().replaceFirstChar { it.titlecase() }
    }

class MainActivity : ComponentActivity() {
    private val database by lazy { AppDatabase.get(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var importMessage by remember { mutableStateOf("") }
            var exportMessage by remember { mutableStateOf("") }
            var backupMessage by remember { mutableStateOf("") }
            val leads by database.leads().observeLeads().collectAsState(initial = emptyList())
            val calls by database.calls().observeCalls().collectAsState(initial = emptyList())
            val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
            LaunchedEffect(Unit) {
                FollowUpReminder.createChannel(this@MainActivity)
                if (android.os.Build.VERSION.SDK_INT >= 33 &&
                    checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
                ) notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            }

            var appUnlocked by remember { mutableStateOf(false) }
            if (appUnlocked) {
            KeyDhanApp(
                leads = leads,
                calls = calls,
                backupMessage = backupMessage,
                importMessage = importMessage,
                exportMessage = exportMessage,
                onSaveLead = { lead ->
                    lifecycleScope.launch {
                        val normalizedMobile = lead.mobile.filter { it.isDigit() }.takeLast(10)
                        val duplicate = database.leads().getAll().firstOrNull {
                            it.mobile.filter { ch -> ch.isDigit() }.takeLast(10) == normalizedMobile
                        }
                        if (duplicate == null) database.leads().upsert(lead.copy(mobile = lead.mobile.filter { it.isDigit() }))
                    }
                },
                onImportExcel = { uri ->
                    lifecycleScope.launch {
                        runCatching {
                            withContext(Dispatchers.IO) {
                                val imported = contentResolver.openInputStream(uri)?.use(ExcelCrm::importLeads)
                                    ?: error("Could not open selected Excel file")
                                var added = 0
                                var updated = 0
                                imported.forEach { incoming ->
                                    val existing = database.leads().get(incoming.leadId)
                                        ?: database.leads().findByMobile(incoming.mobile)
                                    val merged = if (existing == null) {
                                        added++
                                        incoming
                                    } else {
                                        updated++
                                        existing.copy(
                                            customerName = formatCustomerName(incoming.customerName.ifBlank { existing.customerName }),
                                            mobile = incoming.mobile.ifBlank { existing.mobile },
                                            customerId = incoming.customerId.ifBlank { existing.customerId },
                                            address = incoming.address.ifBlank { existing.address },
                                            customFields = runCatching { JSONObject(existing.customFields).apply { val incomingFields = JSONObject(incoming.customFields); incomingFields.keys().forEach { key -> if (incomingFields.optString(key).isNotBlank()) put(key, incomingFields.opt(key)) } }.toString() }.getOrDefault(incoming.customFields),
                                            product = incoming.product.ifBlank { existing.product },
                                            status = incoming.status.ifBlank { existing.status },
                                            remarks = incoming.remarks.ifBlank { existing.remarks },
                                            source = incoming.source.ifBlank { existing.source },
                                            ownerId = incoming.ownerId.ifBlank { existing.ownerId },
                                            priority = incoming.priority.ifBlank { existing.priority },
                                            loanAmount = if (incoming.loanAmount > 0) incoming.loanAmount else existing.loanAmount,
                                            businessType = incoming.businessType.ifBlank { existing.businessType },
                                            businessVintageMonths = if (incoming.businessVintageMonths > 0) incoming.businessVintageMonths else existing.businessVintageMonths,
                                            city = incoming.city.ifBlank { existing.city },
                                            state = incoming.state.ifBlank { existing.state },
                                            pinCode = incoming.pinCode.ifBlank { existing.pinCode },
                                            createdAt = if (existing.createdAt > 0) existing.createdAt else incoming.createdAt,
                                            followUpAt = incoming.followUpAt ?: existing.followUpAt,
                                            updatedAt = System.currentTimeMillis()
                                        )
                                    }
                                    database.leads().upsert(merged)
                                }
                                "Import complete: $added added, $updated updated. Existing records and call history were preserved."
                            }
                        }.onSuccess { importMessage = it }
                            .onFailure { importMessage = "Import failed: ${it.message ?: "Unknown error"}" }
                    }
                },
                onExportExcel = { uri, currentLeads ->
                    lifecycleScope.launch {
                        runCatching {
                            withContext(Dispatchers.IO) {
                                val output = contentResolver.openOutputStream(uri)
                                    ?: error("Could not create output file")
                                output.use { ExcelCrm.exportLeads(currentLeads, it) }
                            }
                        }.onSuccess { exportMessage = "Export complete: ${currentLeads.size} leads saved to Excel." }
                            .onFailure { exportMessage = "Export failed: ${it.message ?: "Unknown error"}" }
                    }
                },
                onUpdateLead = { lead ->
                    lifecycleScope.launch {
                        val previous = database.leads().get(lead.leadId)
                        val fields = runCatching { JSONObject(lead.customFields) }.getOrElse { JSONObject() }
                        if (previous?.followUpAt != null && previous.followUpAt != lead.followUpAt) {
                            val history = fields.optJSONArray("FollowUp_History") ?: org.json.JSONArray()
                            val event = JSONObject()
                                .put("event", if (lead.followUpAt == null) "Completed/Cleared" else "Rescheduled")
                                .put("previousAt", previous.followUpAt)
                                .put("newAt", lead.followUpAt ?: JSONObject.NULL)
                                .put("recordedAt", System.currentTimeMillis())
                            history.put(event)
                            fields.put("FollowUp_History", history)
                        } else if (previous == null && lead.followUpAt != null) {
                            val history = fields.optJSONArray("FollowUp_History") ?: org.json.JSONArray()
                            history.put(JSONObject().put("event", "Scheduled").put("newAt", lead.followUpAt).put("recordedAt", System.currentTimeMillis()))
                            fields.put("FollowUp_History", history)
                        }
                        val saved = lead.copy(customFields = fields.toString(), updatedAt = System.currentTimeMillis())
                        database.leads().upsert(saved)
                        FollowUpReminder.schedule(this@MainActivity, saved.leadId, saved.customerName, saved.mobile, saved.followUpAt)
                    }
                },
                onAutoCallStart = { lead, callId ->
                    lifecycleScope.launch {
                        database.calls().append(CallHistoryEntity(callId = callId, leadId = lead.leadId, outcome = "Call initiated - outcome pending"))
                        database.leads().upsert(lead.copy(status = "Attempted", updatedAt = System.currentTimeMillis()))
                    }
                },
                onDial = { lead ->
                    lifecycleScope.launch {
                        database.calls().append(CallHistoryEntity(callId = UUID.randomUUID().toString(), leadId = lead.leadId, outcome = "Dialer opened"))
                    }
                    startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${lead.mobile}")))
                },
                onUpdateCall = { call ->
                    lifecycleScope.launch {
                        database.calls().append(call)
                        val lead = database.leads().get(call.leadId)
                        if (lead != null) {
                            val text = listOf(call.outcome, call.customerResponse, call.summary).joinToString(" ").lowercase()
                            val nextStatus = when {
                                listOf("not interested", "do not call", "dnd").any { text.contains(it) } -> "Not Interested"
                                text.contains("disbursed") -> "Disbursed"
                                text.contains("sanction") -> "Sanctioned"
                                text.contains("underwriting") || text.contains("uw") -> "Underwriting"
                                text.contains("pd/fi") || text.contains("field verification") -> "PD/FI"
                                text.contains("document") -> "Documents Pending"
                                text.contains("login") || text.contains("attempt") -> "Login/Attempt"
                                text.contains("callback") || text.contains("call back") || text.contains("interested") || text.contains("connected") || text.contains("answered") -> "Connected"
                                text.contains("no answer") || text.contains("busy") || text.contains("unreachable") || text.contains("not connected") || text.contains("switched off") || text.contains("failed") -> "Attempted"
                                else -> lead.status
                            }
                            val callNote = listOf(call.customerResponse, call.summary).filter { it.isNotBlank() }.joinToString(" | ")
                            database.leads().upsert(lead.copy(
                                status = nextStatus,
                                remarks = if (callNote.isNotBlank()) callNote else lead.remarks,
                                followUpAt = call.followUpAt ?: lead.followUpAt,
                                updatedAt = System.currentTimeMillis()
                            ))
                        }
                    }
                },
                onCreateBackup = { uri ->
                    lifecycleScope.launch {
                        runCatching {
                            withContext(Dispatchers.IO) {
                                val output = contentResolver.openOutputStream(uri) ?: error("Could not create backup file")
                                val teamJson = getSharedPreferences("keydhan_team", android.content.Context.MODE_PRIVATE).getString("members", "[]") ?: "[]"
                                val snapshot = CrmBackup(database.leads().getAll(), database.calls().getAll(), database.knowledge().getAll(), teamJson)
                                output.use { BackupExcel.export(snapshot, it) }
                                "Backup saved: ${snapshot.leads.size} leads, ${snapshot.calls.size} call records, ${snapshot.knowledge.size} knowledge entries."
                            }
                        }.onSuccess { message ->
                            backupMessage = "$message Saved directly to the location selected in the file picker."
                        }.onFailure { backupMessage = "Backup failed: ${it.message}" }
                    }
                },
                onExportReports = { uri, reportLeads, reportCalls, period ->
                    lifecycleScope.launch {
                        runCatching {
                            withContext(Dispatchers.IO) {
                                val output = contentResolver.openOutputStream(uri) ?: error("Could not create report file")
                                val teamJson = getSharedPreferences("keydhan_team", android.content.Context.MODE_PRIVATE).getString("members", "[]") ?: "[]"
                                output.use { com.keydhan.callingagent.data.ReportsExcel.export(reportLeads, reportCalls, teamJson, period, it) }
                            }
                        }.onSuccess { exportMessage = "Reports exported successfully to Excel." }
                            .onFailure { exportMessage = "Report export failed: ${it.message ?: "Unknown error"}" }
                    }
                },
                onRestoreBackup = { uri ->
                    lifecycleScope.launch {
                        runCatching {
                            withContext(Dispatchers.IO) {
                                val snapshot = contentResolver.openInputStream(uri)?.use(BackupExcel::import) ?: error("Could not open backup")
                                snapshot.leads.forEach { database.leads().upsert(it) }
                                snapshot.calls.forEach { database.calls().append(it) }
                                snapshot.knowledge.forEach { database.knowledge().save(it) }
                                getSharedPreferences("keydhan_team", android.content.Context.MODE_PRIVATE).edit().putString("members", snapshot.teamJson).apply()
                                "Restore merged: ${snapshot.leads.size} leads, ${snapshot.calls.size} calls, ${snapshot.knowledge.size} knowledge entries, team targets restored. Existing records not in backup were kept."
                            }
                        }.onSuccess { backupMessage = it }.onFailure { backupMessage = "Restore failed: ${it.message}" }
                    }
                }
            )
            } else {
                KeyDhanSystemLock { appUnlocked = true }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KeyDhanApp(
    leads: List<LeadEntity>,
    calls: List<CallHistoryEntity>,
    backupMessage: String,
    importMessage: String,
    exportMessage: String,
    onSaveLead: (LeadEntity) -> Unit,
    onImportExcel: (Uri) -> Unit,
    onExportExcel: (Uri, List<LeadEntity>) -> Unit,
    onUpdateLead: (LeadEntity) -> Unit,
    onDial: (LeadEntity) -> Unit,
    onAutoCallStart: (LeadEntity, String) -> Unit,
    onUpdateCall: (CallHistoryEntity) -> Unit,
    onCreateBackup: (Uri) -> Unit,
    onRestoreBackup: (Uri) -> Unit,
    onExportReports: (Uri, List<LeadEntity>, List<CallHistoryEntity>, String) -> Unit
) {
    var selected by remember { mutableStateOf("Dashboard") }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val drawerScope = rememberCoroutineScope()
    var dashboardFilter by remember { mutableStateOf("All") }
    var search by remember { mutableStateOf("") }
    var leadPriorityFilter by remember { mutableStateOf("All") }
    var followUpFilter by remember { mutableStateOf("All") }
    var mobile by remember { mutableStateOf("") }
    var customer by remember { mutableStateOf("") }
    var product by remember { mutableStateOf("") }
    var leadSource by remember { mutableStateOf("Direct") }
    var leadPriority by remember { mutableStateOf("Warm") }
    var loanAmountText by remember { mutableStateOf("") }
    var businessType by remember { mutableStateOf("") }
    var businessVintage by remember { mutableStateOf("") }
    var leadCity by remember { mutableStateOf("") }
    var leadState by remember { mutableStateOf("") }
    var leadPinCode by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var editingLead by remember { mutableStateOf<LeadEntity?>(null) }
    var viewingLead by remember { mutableStateOf<LeadEntity?>(null) }
    var editName by remember { mutableStateOf("") }
    var editDob by remember { mutableStateOf("") }
    var editDobValue by remember { mutableStateOf(TextFieldValue("")) }
    var editMobile by remember { mutableStateOf("") }
    var editRemarks by remember { mutableStateOf("") }
    var editCustomerId by remember { mutableStateOf("") }
    var editAddress by remember { mutableStateOf("") }
    var editSource by remember { mutableStateOf("") }
    var editOwner by remember { mutableStateOf("") }
    var editPriority by remember { mutableStateOf("Warm") }
    var editLoanAmount by remember { mutableStateOf("") }
    var editBusinessType by remember { mutableStateOf("") }
    var editBusinessVintage by remember { mutableStateOf("") }
    var editCity by remember { mutableStateOf("") }
    var editState by remember { mutableStateOf("") }
    var editPinCode by remember { mutableStateOf("") }
    var editStatus by remember { mutableStateOf("New") }
    var editFollowUpAt by remember { mutableStateOf<Long?>(null) }
    var followUpLead by remember { mutableStateOf<LeadEntity?>(null) }
    var priorityMenuExpanded by remember { mutableStateOf(false) }
    var statusMenuExpanded by remember { mutableStateOf(false) }
    var productMenuExpanded by remember { mutableStateOf(false) }
    var priorityTargetLead by remember { mutableStateOf<LeadEntity?>(null) }
    var statusTargetLead by remember { mutableStateOf<LeadEntity?>(null) }
    var productTargetLead by remember { mutableStateOf<LeadEntity?>(null) }
    var showFollowUpPicker by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    var gpsLeadToConfirm by remember { mutableStateOf<LeadEntity?>(null) }
    var gpsMessage by remember { mutableStateOf("") }
    var gpsMessageVisible by remember { mutableStateOf(false) }
    fun fetchGpsForLead(lead: LeadEntity) {
        val manager = context.getSystemService(android.content.Context.LOCATION_SERVICE) as android.location.LocationManager
        val providers = listOf(android.location.LocationManager.GPS_PROVIDER, android.location.LocationManager.NETWORK_PROVIDER)
            .filter { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }
        if (providers.isEmpty()) {
            gpsMessage = "Please turn on Location/GPS in phone settings and try again."
            gpsMessageVisible = true
            return
        }
        val fineGranted = androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
        val coarseGranted = androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_COARSE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!fineGranted && !coarseGranted) {
            gpsMessage = "Location permission is required to capture GPS."
            gpsMessageVisible = true
            return
        }
        gpsMessage = "Fetching current GPS location… Please wait."
        gpsMessageVisible = true
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        val listeners = mutableListOf<android.location.LocationListener>()
        var finished = false
        var bestLocation: android.location.Location? = null
        fun finish(location: android.location.Location?) {
            if (finished) return
            finished = true
            listeners.forEach { listener -> runCatching { manager.removeUpdates(listener) } }
            handler.removeCallbacksAndMessages(null)
            if (location == null) {
                gpsMessage = "GPS fix not received yet. Keep Location and Google Location Accuracy on, move near a window or outdoors, then tap Fetch GPS again."
            } else {
                val fields = runCatching { JSONObject(lead.customFields) }.getOrElse { JSONObject() }
                fields.put("customerLatitude", location.latitude)
                fields.put("customerLongitude", location.longitude)
                fields.put("customerLocationAccuracyMeters", location.accuracy.toDouble())
                fields.put("customerLocationCapturedAt", System.currentTimeMillis())
                onUpdateLead(lead.copy(customFields = fields.toString()))
                gpsMessage = "Customer GPS saved successfully.\nLatitude: %.6f\nLongitude: %.6f\nAccuracy: about %.0f metres".format(location.latitude, location.longitude, location.accuracy)
            }
            gpsMessageVisible = true
        }
        try {
            // Prefer a fresh cached fix when available; otherwise actively request new fixes
            // from both GPS and network providers instead of relying on a single one-shot callback.
            providers.forEach { provider ->
                val cached = runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
                if (cached != null) {
                    val age = (System.currentTimeMillis() - cached.time).coerceAtLeast(0L)
                    if (age <= 60_000L && (bestLocation == null || cached.accuracy < bestLocation!!.accuracy)) bestLocation = cached
                }
            }
            if (bestLocation != null) {
                finish(bestLocation)
                return
            }
            providers.forEach { provider ->
                val listener = object : android.location.LocationListener {
                    override fun onLocationChanged(location: android.location.Location) {
                        if (finished) return
                        val currentBest = bestLocation
                        if (currentBest == null || location.accuracy < currentBest.accuracy || location.time > currentBest.time) {
                            bestLocation = location
                        }
                        // A reasonably accurate fix can be saved immediately.
                        if (location.accuracy <= 100f) finish(location)
                    }
                    @Deprecated("Deprecated in Android")
                    override fun onStatusChanged(providerName: String?, status: Int, extras: android.os.Bundle?) {}
                    override fun onProviderEnabled(providerName: String) {}
                    override fun onProviderDisabled(providerName: String) {}
                }
                listeners.add(listener)
                @Suppress("MissingPermission")
                manager.requestLocationUpdates(provider, 1000L, 0f, listener, android.os.Looper.getMainLooper())
            }
            handler.postDelayed({ finish(bestLocation) }, 25_000L)
        } catch (_: SecurityException) {
            finish(null)
            gpsMessage = "Location permission is required. Allow precise location for KeyDhan and try again."
            gpsMessageVisible = true
        } catch (e: Exception) {
            finish(null)
            gpsMessage = "Could not fetch GPS: ${e.message ?: "Unknown error"}"
            gpsMessageVisible = true
        }
    }
    val gpsPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        val allowed = grants[android.Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[android.Manifest.permission.ACCESS_COARSE_LOCATION] == true
        val lead = gpsLeadToConfirm
        gpsLeadToConfirm = null
        if (allowed && lead != null) fetchGpsForLead(lead)
        else {
            gpsMessage = "Location permission denied. Allow location access to save customer GPS."
            gpsMessageVisible = true
        }
    }
    val teamPrefs = remember { context.getSharedPreferences("keydhan_team", android.content.Context.MODE_PRIVATE) }
    var teamJson by remember { mutableStateOf(teamPrefs.getString("members", "[]") ?: "[]") }
    var teamName by remember { mutableStateOf("") }
    var teamRole by remember { mutableStateOf("Sales Executive") }
    var teamTarget by remember { mutableStateOf("") }
    var reportRange by remember { mutableStateOf("This Month") }
    var editingCall by remember { mutableStateOf<CallHistoryEntity?>(null) }
    var callOutcome by remember { mutableStateOf("") }
    var callResponse by remember { mutableStateOf("") }
    var callSummary by remember { mutableStateOf("") }
    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImportExcel(uri)
    }
    val backupExportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) { uri -> if (uri != null) onCreateBackup(uri) }
    val reportsExportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) { uri ->
        if (uri != null) onExportReports(uri, leads, calls, reportRange)
    }
    val backupImportPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) onRestoreBackup(uri) }
    val exportPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri ->
        if (uri != null) onExportExcel(uri, leads)
    }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = androidx.compose.ui.graphics.Color(0xFFD4AF37),
        background = androidx.compose.ui.graphics.Color(0xFF0B1730),
        surface = androidx.compose.ui.graphics.Color(0xFF142544)
    )) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                ModalDrawerSheet {
                    Column(
                        Modifier.fillMaxHeight().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("KeyDhan™", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
                        Text("CALLING AGENT", style = MaterialTheme.typography.labelMedium)
                        Text("Your business command centre", style = MaterialTheme.typography.bodySmall)
                    }
                    HorizontalDivider()
                    Text("WORKSPACE", modifier = Modifier.padding(start = 20.dp, top = 12.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    listOf("Dashboard", "My CRM", "Add Lead", "Loan Pipeline", "Team & Targets", "Reports", "Follow-ups", "Call Log").forEach { item ->
                        NavigationDrawerItem(label = { Text(item) }, selected = selected == item,
                            onClick = { selected = item; drawerScope.launch { drawerState.close() } },
                            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding))
                    }
                    Text("TOOLS & INTELLIGENCE", modifier = Modifier.padding(start = 20.dp, top = 12.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    listOf("Excel", "Auto Dialer", "AI Calling", "Backup", "Remarks Review", "AI Assist", "Voice Assistant", "Local AI").forEach { item ->
                        NavigationDrawerItem(label = { Text(item) }, selected = selected == item,
                            onClick = { selected = item; drawerScope.launch { drawerState.close() } },
                            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding))
                    }
                    Spacer(Modifier.height(16.dp))
                    Text("KEYDHAN • GOLD & NAVY", modifier = Modifier.padding(20.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                    }
                }
            }
        ) {
        Scaffold(topBar = {
            TopAppBar(
                navigationIcon = {
                    TextButton(onClick = { drawerScope.launch { drawerState.open() } }) { Text("☰ MENU") }
                },
                title = { Column { Text("KeyDhan™"); Text("CALLING AGENT", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary) } }
            )
        }) { pad ->
            Column(
                Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {

                when (selected) {
                    "Team & Targets" -> {
                        Text("Team Management & Targets", style = MaterialTheme.typography.headlineSmall)
                        Text("Manage local team roles and monthly disbursement targets. Lead ownership uses the employee name in Lead Owner.")
                        OutlinedTextField(teamName, { teamName = it }, label = { Text("Employee Name") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(teamRole, { teamRole = it }, label = { Text("Role: Admin / Manager / TL / Sales Executive") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(teamTarget, { teamTarget = it.filter { ch -> ch.isDigit() || ch == '.' } }, label = { Text("Monthly Disbursement Target (₹)") }, modifier = Modifier.fillMaxWidth())
                        Button(onClick = {
                            if (teamName.isNotBlank()) {
                                val members = runCatching { org.json.JSONArray(teamJson) }.getOrElse { org.json.JSONArray() }
                                val member = JSONObject().put("name", teamName.trim()).put("role", teamRole.trim()).put("target", teamTarget.toDoubleOrNull() ?: 0.0)
                                var replaced = false
                                for (i in 0 until members.length()) {
                                    val old = members.optJSONObject(i) ?: continue
                                    if (old.optString("name").equals(teamName.trim(), true)) { members.put(i, member); replaced = true; break }
                                }
                                if (!replaced) members.put(member)
                                teamJson = members.toString()
                                teamPrefs.edit().putString("members", teamJson).apply()
                                teamName = ""; teamTarget = ""; teamRole = "Sales Executive"
                            }
                        }, enabled = teamName.isNotBlank()) { Text("SAVE TEAM MEMBER / TARGET") }
                        val members = remember(teamJson) { runCatching { org.json.JSONArray(teamJson) }.getOrElse { org.json.JSONArray() } }
                        Text("TEAM SCORECARD", style = MaterialTheme.typography.titleMedium)
                        LazyColumn(modifier = Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items((0 until members.length()).mapNotNull { members.optJSONObject(it) }) { member ->
                                val name = member.optString("name")
                                val owned = leads.filter { it.ownerId.equals(name, true) }
                                val target = member.optDouble("target", 0.0)
                                val disbursed = owned.filter { it.status.equals("Disbursed", true) }
                                val achieved = disbursed.sumOf { loan -> runCatching { JSONObject(loan.customFields).optDouble("disbursedAmount", loan.loanAmount) }.getOrDefault(loan.loanAmount) }
                                Card(Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(name, style = MaterialTheme.typography.titleMedium)
                                        Text(member.optString("role"))
                                        Text("Monthly Target: ₹" + "%,.0f".format(target))
                                        Text("Disbursed cases: " + disbursed.size + " • Achievement: ₹" + "%,.0f".format(achieved))
                                        val progress = if (target > 0) (achieved / target).toFloat().coerceIn(0f, 1f) else 0f
                                        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                                        Text("Assigned leads: " + owned.size + " • Target achievement: " + (if (target > 0) "%.1f".format(progress * 100) else "0.0") + "%")
                                    }
                                }
                            }
                        }
                    }
                    "Reports" -> {
                        Text("Reports & Analytics", style = MaterialTheme.typography.headlineSmall)
                        Button(onClick = { reportsExportPicker.launch("KeyDhan_Reports_${reportRange.replace(" ", "_")}.xlsx") }, modifier = Modifier.fillMaxWidth()) { Text("EXPORT REPORTS TO EXCEL") }
                        if (exportMessage.isNotBlank()) Text(exportMessage, style = MaterialTheme.typography.bodySmall)
                        Text("Performance is calculated from locally saved CRM leads and call records.")
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            listOf("Today", "7 Days", "This Month", "All Time").forEach { range ->
                                FilterChip(selected = reportRange == range, onClick = { reportRange = range }, label = { Text(range) })
                            }
                        }
                        val now = System.currentTimeMillis()
                        val start = when (reportRange) {
                            "Today" -> java.util.Calendar.getInstance().apply {
                                set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
                                set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
                            }.timeInMillis
                            "7 Days" -> now - 7L * 24 * 60 * 60 * 1000
                            "This Month" -> java.util.Calendar.getInstance().apply {
                                set(java.util.Calendar.DAY_OF_MONTH, 1); set(java.util.Calendar.HOUR_OF_DAY, 0)
                                set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0)
                                set(java.util.Calendar.MILLISECOND, 0)
                            }.timeInMillis
                            else -> 0L
                        }
                        val rangeCalls = calls.filter { it.callAt in start..now }
                        val rangeLeadIds = rangeCalls.map { it.leadId }.toSet()
                        val connectedTerms = listOf("connected", "answered", "interested", "callback", "call back", "talked")
                        val connectedCalls = rangeCalls.count { call ->
                            connectedTerms.any { term -> call.outcome.contains(term, true) || call.customerResponse.contains(term, true) || call.summary.contains(term, true) }
                        }
                        val interested = leads.count { lead ->
                            lead.status.contains("interested", true) && lead.updatedAt in start..now
                        }
                        val newLeads = leads.count { it.createdAt in start..now }
                        val completedFollowUps = leads.count { lead ->
                            lead.status.equals("Follow-up Completed", true) && lead.updatedAt in start..now
                        }
                        val disbursedLeads = leads.filter { it.status.equals("Disbursed", true) && it.updatedAt in start..now }
                        val disbursedAmount = disbursedLeads.sumOf { lead ->
                            runCatching { JSONObject(lead.customFields).optDouble("disbursedAmount", lead.loanAmount) }.getOrDefault(lead.loanAmount)
                        }
                        val connectionRate = if (rangeCalls.isNotEmpty()) connectedCalls * 100.0 / rangeCalls.size else 0.0
                        Text("PERIOD SUMMARY", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        val reportMetrics = listOf(
                            "New Leads" to newLeads.toString(),
                            "Call Records" to rangeCalls.size.toString(),
                            "Connected Calls" to connectedCalls.toString(),
                            "Connection Rate" to "%.1f%%".format(connectionRate),
                            "Interested Leads" to interested.toString(),
                            "Follow-ups Completed" to completedFollowUps.toString(),
                            "Disbursed Cases" to disbursedLeads.size.toString(),
                            "Disbursed Amount" to "₹" + "%,.0f".format(disbursedAmount)
                        )
                        reportMetrics.chunked(2).forEach { pair ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                pair.forEach { (label, value) ->
                                    Card(Modifier.weight(1f)) {
                                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(value, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                                            Text(label, style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                }
                            }
                        }
                        Text("PIPELINE BY STAGE", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        val stages = listOf("New Lead", "Attempted", "Connected", "Interested", "Documents Pending", "Login/Attempt", "Underwriting", "PD/FI", "Sanctioned", "Disbursed", "Rejected", "Not Interested")
                        stages.forEach { stage ->
                            val count = leads.count { it.status.equals(stage, true) }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(stage)
                                Text(count.toString(), color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        Text("PRODUCT PERFORMANCE", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        val productGroups = leads.groupBy { it.product.ifBlank { "Unspecified" } }.toList().sortedByDescending { it.second.size }
                        productGroups.forEach { (name, group) ->
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(10.dp)) {
                                    Text(name, style = MaterialTheme.typography.titleSmall)
                                    Text("Leads: ${group.size} • Interested: ${group.count { it.status.contains("interested", true) }} • Disbursed: ${group.count { it.status.equals("Disbursed", true) }}")
                                }
                            }
                        }
                        Text("TEAM PERFORMANCE", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        val members = runCatching { org.json.JSONArray(teamJson) }.getOrElse { org.json.JSONArray() }
                        if (members.length() == 0) Text("Add team members in Team & Targets to view employee-wise performance.")
                        (0 until members.length()).mapNotNull { members.optJSONObject(it) }.forEach { member ->
                            val name = member.optString("name")
                            val owned = leads.filter { it.ownerId.equals(name, true) }
                            val memberCalls = rangeCalls.count { call -> owned.any { it.leadId == call.leadId } }
                            val memberConnected = rangeCalls.count { call ->
                                owned.any { it.leadId == call.leadId } &&
                                    connectedTerms.any { term -> call.outcome.contains(term, true) || call.customerResponse.contains(term, true) || call.summary.contains(term, true) }
                            }
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(10.dp)) {
                                    Text(name + " • " + member.optString("role"), style = MaterialTheme.typography.titleSmall)
                                    Text("Assigned leads: ${owned.size} • Call records in period: $memberCalls • Connected: $memberConnected")
                                }
                            }
                        }
                        Text("Note: Call Records are saved dialer/call-log entries, not independently verified carrier call detail records. Disbursed amount uses customFields.disbursedAmount when available; otherwise it falls back to the lead's requested loan amount. Stage counts show current pipeline status.")
                    }
                    "Loan Pipeline" -> {
                        val stages = listOf("New Lead", "Attempted", "Connected", "Interested", "Documents Pending", "Login/Attempt", "Underwriting", "PD/FI", "Sanctioned", "Disbursed", "Rejected", "Not Interested")
                        Text("Loan Pipeline", style = MaterialTheme.typography.headlineSmall)
                        Text("Track every loan case from enquiry to disbursement. Changes are saved on this device.")
                        LazyColumn(modifier = Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(stages) { stage ->
                                val stageLeads = leads.filter { it.status.equals(stage, true) }
                                Card(Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(stage, style = MaterialTheme.typography.titleMedium)
                                            Text(stageLeads.size.toString(), color = MaterialTheme.colorScheme.primary)
                                        }
                                        stageLeads.forEach { lead ->
                                            HorizontalDivider()
                                            Text(formatCustomerName(lead.customerName), style = MaterialTheme.typography.titleSmall)
                                            Text("${lead.mobile} • ${lead.product} • ₹${"%,.0f".format(lead.loanAmount)}")
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                var showStages by remember(lead.leadId) { mutableStateOf(false) }
                                                OutlinedButton(onClick = { showStages = true }) { Text("CHANGE STAGE") }
                                                if (showStages) AlertDialog(
                                                    onDismissRequest = { showStages = false },
                                                    title = { Text("Move " + formatCustomerName(lead.customerName)) },
                                                    text = { Column { stages.forEach { next -> TextButton(onClick = { onUpdateLead(lead.copy(status = next, updatedAt = System.currentTimeMillis())); showStages = false }) { Text(next) } } } },
                                                    confirmButton = { TextButton(onClick = { showStages = false }) { Text("CLOSE") } }
                                                )
                                            }
                                        }
                                        if (stageLeads.isEmpty()) Text("No cases in this stage", style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                    "Dashboard" -> {
                        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = androidx.compose.ui.graphics.Color(0xFF123B35))) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("🛡", style = MaterialTheme.typography.titleLarge)
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text("YOUR DATA STAYS ON THIS DEVICE", color = androidx.compose.ui.graphics.Color(0xFF8FE0B5), style = MaterialTheme.typography.labelLarge)
                                    Text("CRM leads and call logs are stored locally. No automatic KeyDhan cloud sync is configured.", color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }

                        val leadAssessments = leads.associate { it.leadId to RemarksClassifier.classify(it.remarks) }
                        val meaningfulLeadRemarks = leads.filter { it.remarks.isNotBlank() && leadAssessments[it.leadId]?.needsReview == false }.map { it.leadId }.toSet()
                        val attemptedIds = (calls.map { it.leadId } + meaningfulLeadRemarks).toSet()
                        val connectedWords = listOf("connected", "interested", "callback", "call back", "talked", "answered", "converted")
                        val notConnectedWords = listOf("no answer", "not picked", "busy", "unreachable", "failed", "switched off")
                        val connectedIds = (calls.filter { call -> connectedWords.any { call.outcome.contains(it, true) || call.customerResponse.contains(it, true) || call.summary.contains(it, true) } }.map { it.leadId } +
                            leads.filter { lead -> connectedWords.any { lead.remarks.contains(it, true) || lead.status.contains(it, true) } }.map { it.leadId }).toSet()
                        val notConnectedIds = (calls.filter { call -> notConnectedWords.any { call.outcome.contains(it, true) || call.customerResponse.contains(it, true) || call.summary.contains(it, true) } }.map { it.leadId } +
                            leads.filter { lead -> notConnectedWords.any { lead.remarks.contains(it, true) || lead.status.contains(it, true) } }.map { it.leadId }).toSet()
                        val nonAttempted = leads.count { it.leadId !in attemptedIds }
                        val attempted = leads.size - nonAttempted
                        val connected = leads.count { it.leadId in connectedIds }
                        val notConnected = leads.count { it.leadId in notConnectedIds && it.leadId !in connectedIds }
                        val callbacks = leads.count { lead -> lead.status.contains("callback", true) || lead.remarks.contains("call back", true) || lead.remarks.contains("callback", true) }
                        val converted = leads.count { it.status.contains("converted", true) }
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = androidx.compose.ui.graphics.Color(0xFF172B4D))
                        ) {
                            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("WELCOME TO KEYDHAN", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                Text("Your Calling Command Centre", style = MaterialTheme.typography.headlineSmall, color = androidx.compose.ui.graphics.Color.White)
                                Text("Manage leads, track conversations and stay on top of follow-ups.", style = MaterialTheme.typography.bodyMedium, color = androidx.compose.ui.graphics.Color(0xFFD6DEEA))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { selected = "Add Lead" }) { Text("+ ADD LEAD") }
                                    OutlinedButton(onClick = { selected = "My CRM" }) { Text("OPEN CRM") }
                                }
                            }
                        }
                        Text("PERFORMANCE OVERVIEW", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        Text("Live summary from locally saved leads, call log and remarks. Dialer opened is not treated as a confirmed connection.", style = MaterialTheme.typography.bodySmall)
                        val calendar = java.util.Calendar.getInstance()
                        calendar.set(java.util.Calendar.HOUR_OF_DAY, 0)
                        calendar.set(java.util.Calendar.MINUTE, 0)
                        calendar.set(java.util.Calendar.SECOND, 0)
                        calendar.set(java.util.Calendar.MILLISECOND, 0)
                        val todayStart = calendar.timeInMillis
                        calendar.add(java.util.Calendar.DAY_OF_YEAR, 1)
                        val tomorrowStart = calendar.timeInMillis
                        calendar.add(java.util.Calendar.DAY_OF_YEAR, 1)
                        val dayAfterTomorrow = calendar.timeInMillis
                        val scheduledFollowUps = leads.filter { it.followUpAt != null }
                        val todayFollowUps = scheduledFollowUps.count { (it.followUpAt ?: 0L) in todayStart until tomorrowStart }
                        val missedFollowUps = scheduledFollowUps.count { (it.followUpAt ?: Long.MAX_VALUE) < todayStart }
                        val tomorrowFollowUps = scheduledFollowUps.count { (it.followUpAt ?: 0L) in tomorrowStart until dayAfterTomorrow }
                        val metrics = listOf(
                            Triple("TOTAL LEADS", leads.size, "All"),
                            Triple("NO ATTEMPTED", nonAttempted, "Non-Attempted"),
                            Triple("ATTEMPTED", attempted, "Attempted"),
                            Triple("CONNECTED", connected, "Connected"),
                            Triple("FOLLOW UP", scheduledFollowUps.size, "Follow Up"),
                            Triple("TODAY FOLLOW UP", todayFollowUps, "Today Follow Up"),
                            Triple("MISSED FOLLOW UP", missedFollowUps, "Missed Follow Up"),
                            Triple("TOMORROW FOLLOW UP", tomorrowFollowUps, "Tomorrow Follow Up")
                        )
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = androidx.compose.ui.graphics.Color(0xFF101F3A)),
                            shape = MaterialTheme.shapes.extraLarge
                        ) {
                            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("SALES PERFORMANCE", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                Text("Your daily sales at a glance", style = MaterialTheme.typography.titleLarge, color = androidx.compose.ui.graphics.Color.White)
                                val conversion = if (attempted > 0) (connected * 100) / attempted else 0
                                Text("$conversion% connection rate  •  $todayFollowUps follow-ups due today", style = MaterialTheme.typography.bodySmall, color = androidx.compose.ui.graphics.Color(0xFFB9C7DA))
                            }
                        }
                        Text("SALES OVERVIEW", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        metrics.chunked(2).forEach { pair ->
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                pair.forEach { (label, count, filter) ->
                                    val urgent = label == "MISSED FOLLOW UP" && count > 0
                                    val dueToday = label == "TODAY FOLLOW UP" && count > 0
                                    Card(
                                        modifier = Modifier.weight(1f).clickable {
                                            dashboardFilter = filter
                                            selected = "My CRM"
                                            search = ""
                                            leadPriorityFilter = "All"
                                        },
                                        colors = CardDefaults.cardColors(
                                            containerColor = when {
                                                urgent -> androidx.compose.ui.graphics.Color(0xFF4A2632)
                                                dueToday -> androidx.compose.ui.graphics.Color(0xFF3B3320)
                                                else -> androidx.compose.ui.graphics.Color(0xFF192B49)
                                            }
                                        ),
                                        shape = MaterialTheme.shapes.large
                                    ) {
                                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text(count.toString(), style = MaterialTheme.typography.headlineMedium, color = androidx.compose.ui.graphics.Color.White)
                                            Text(label, style = MaterialTheme.typography.labelMedium, color = if (urgent) androidx.compose.ui.graphics.Color(0xFFFFA6A6) else MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                }
                            }
                        }
                        Text("LEAD WORKLIST", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        val filteredDashboardLeads = leads.filter { lead ->
                            when (dashboardFilter) {
                                "Non-Attempted" -> lead.leadId !in attemptedIds
                                "Attempted" -> lead.leadId in attemptedIds
                                "Connected" -> lead.leadId in connectedIds
                                "Not Connected" -> lead.leadId in notConnectedIds && lead.leadId !in connectedIds
                                "Callback" -> lead.status.contains("callback", true) || lead.remarks.contains("callback", true) || lead.remarks.contains("call back", true)
                                "Follow Up" -> lead.followUpAt != null
                                "Today Follow Up" -> (lead.followUpAt ?: 0L) in todayStart until tomorrowStart
                                "Missed Follow Up" -> lead.followUpAt != null && (lead.followUpAt ?: Long.MAX_VALUE) < todayStart
                                "Tomorrow Follow Up" -> (lead.followUpAt ?: 0L) in tomorrowStart until dayAfterTomorrow
                                "Converted" -> lead.status.contains("converted", true)
                                else -> true
                            }
                        }
                        Text("Lead list: " + dashboardFilter + " (" + filteredDashboardLeads.size + ")", style = MaterialTheme.typography.titleMedium)
                        LazyColumn(modifier = Modifier.heightIn(max = 280.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(filteredDashboardLeads, key = { it.leadId }) { lead ->
                                Card(Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(10.dp)) {
                                        Text(lead.customerName, style = MaterialTheme.typography.titleSmall)
                                        Text(lead.mobile)
                                        Text("Status: " + lead.status + " • " + lead.remarks, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                        Text("AI-style remarks scan is a keyword-based preliminary classification in this offline version; ambiguous remarks need manual review.")
                    }
                    "Add Lead" -> {
                        Text("🔒 Customer details are saved in this app's local database on this device.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)

                        OutlinedTextField(customer, { customer = it }, label = { Text("Customer name *") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(mobile, { mobile = it.filter(Char::isDigit).take(10) }, label = { Text("Mobile number *") }, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                        val mobileKey = mobile.filter(Char::isDigit)
                        val duplicateLead = leads.firstOrNull { mobileKey.length == 10 && it.mobile.filter { ch -> ch.isDigit() }.takeLast(10) == mobileKey }
                        if (duplicateLead != null) {
                            Text("Duplicate mobile: already saved for ${duplicateLead.customerName}. Open existing lead.", color = MaterialTheme.colorScheme.error)
                            OutlinedButton(onClick = { editingLead = duplicateLead; editRemarks = duplicateLead.remarks; editStatus = duplicateLead.status; editFollowUpAt = duplicateLead.followUpAt; editCustomerId = duplicateLead.customerId; editAddress = duplicateLead.address; selected = "My CRM" }, modifier = Modifier.fillMaxWidth()) { Text("OPEN EXISTING LEAD") }
                        }
                        SelectionDropdown("Loan / Product *", product, listOf("Personal Loan", "Business Loan", "Loan Against Property (LAP)", "Home Loan", "Real Estate", "PAN", "GST Registration", "MSME / Udyam Registration", "Trademark Registration"), onSelect = { product = it })
                        if (product.isBlank()) Text("Please select a product before saving the lead.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        SelectionDropdown("Lead Source", leadSource, listOf("Direct", "Customer Referral", "DSA / Connector", "Website", "Social Media", "Walk-in", "Telecalling", "Existing Customer", "Other"), onSelect = { leadSource = it })
                        SelectionDropdown("Priority", leadPriority, listOf("Hot", "Warm", "Cold"), onSelect = { leadPriority = it })
                        OutlinedTextField(loanAmountText, { loanAmountText = it }, label = { Text("Loan Amount (₹)") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(businessType, { businessType = it }, label = { Text("Business Type") }, modifier = Modifier.fillMaxWidth())
                        SelectionDropdown("Business Vintage", businessVintage, listOf("Not Applicable", "Less than 1 year", "1–3 years", "3–5 years", "5–10 years", "More than 10 years"), onSelect = { businessVintage = it })
                        OutlinedTextField(leadCity, { leadCity = it }, label = { Text("City") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(leadState, { leadState = it }, label = { Text("State") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(leadPinCode, { leadPinCode = it.filter(Char::isDigit).take(6) }, label = { Text("PIN Code") }, modifier = Modifier.fillMaxWidth())
                        Button(
                            onClick = {
                                val cleanMobile = mobile.filter { it.isDigit() }
                                if (customer.isNotBlank() && cleanMobile.length == 10 && product.isNotBlank() && duplicateLead == null) {
                                    onSaveLead(LeadEntity(
                                        leadId = UUID.randomUUID().toString(), customerName = formatCustomerName(customer),
                                        mobile = cleanMobile, product = product.trim(), status = "New",
                                        source = leadSource.trim(), priority = leadPriority.trim().ifBlank { "Warm" },
                                        loanAmount = loanAmountText.replace(",", "").toDoubleOrNull() ?: 0.0,
                                        businessType = businessType.trim(), businessVintageMonths = when (businessVintage) {
                                            "Less than 1 year" -> 6
                                            "1–3 years" -> 24
                                            "3–5 years" -> 48
                                            "5–10 years" -> 90
                                            "More than 10 years" -> 120
                                            else -> 0
                                        },
                                        city = leadCity.trim(), state = leadState.trim(), pinCode = leadPinCode.trim()
                                    ))
                                    customer = ""; mobile = ""; product = ""; leadSource = "Direct"
                                    leadPriority = "Warm"; loanAmountText = ""; businessType = ""; businessVintage = ""
                                    leadCity = ""; leadState = ""; leadPinCode = ""; selected = "My CRM"
                                }
                            },
                            enabled = customer.isNotBlank() && mobileKey.length == 10 && product.isNotBlank() && duplicateLead == null,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Save Lead") }
                    }
                    "Excel" -> {
                        Text("Excel CRM Management", style = MaterialTheme.typography.titleLarge)
                        Text("Total saved leads: ${leads.size}")
                        Button(
                            onClick = { importPicker.launch(arrayOf("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "application/vnd.ms-excel")) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Import Excel") }
                        Button(
                            onClick = { exportPicker.launch("KeyDhan_CRM_Updated.xlsx") },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Export / Download Updated Excel") }
                        if (importMessage.isNotBlank()) Text(importMessage)
                        if (exportMessage.isNotBlank()) Text(exportMessage)
                        Text("Import matches Lead_ID first, then mobile number. Missing columns or rows never delete existing leads. Existing remarks and call history are preserved.")
                    }
                    "Backup" -> {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = androidx.compose.ui.graphics.Color(0xFF172B4D)),
                            shape = MaterialTheme.shapes.extraLarge
                        ) {
                            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("KEYDHAN™ CLOUD BACKUP", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                Text("Protect your sales data", style = MaterialTheme.typography.headlineSmall, color = androidx.compose.ui.graphics.Color.White)
                                Text("CRM data stays on this device unless you manually export a backup. Choose Google Drive, Microsoft OneDrive, JioCloud or another available storage location in the Android file picker.", color = androidx.compose.ui.graphics.Color(0xFFD6DEEA), style = MaterialTheme.typography.bodyMedium)
                                Text("No automatic cloud upload or background sync is configured.", color = androidx.compose.ui.graphics.Color(0xFF8FE0B5), style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        Text("CLOUD BACKUP", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        Button(onClick = { backupExportPicker.launch("KeyDhan_Calling_Agent_Backup.xlsx") }, modifier = Modifier.fillMaxWidth()) {
                            Text("☁  EXPORT BACKUP TO CLOUD")
                        }
                        OutlinedButton(onClick = { backupImportPicker.launch(arrayOf("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "application/vnd.ms-excel", "application/octet-stream")) }, modifier = Modifier.fillMaxWidth()) {
                            Text("☁  IMPORT BACKUP FROM CLOUD")
                        }
                        Text("In the file picker, choose Google Drive, OneDrive or JioCloud. These apps must be installed and signed in to appear as available locations.", style = MaterialTheme.typography.bodySmall)
                        HorizontalDivider()
                        Text("LOCAL / EXCEL BACKUP", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        Button(onClick = { backupExportPicker.launch("KeyDhan_Full_Backup.xlsx") }, modifier = Modifier.fillMaxWidth()) { Text("CREATE FULL EXCEL BACKUP") }
                        OutlinedButton(onClick = { backupImportPicker.launch(arrayOf("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "application/vnd.ms-excel", "application/octet-stream")) }, modifier = Modifier.fillMaxWidth()) { Text("RESTORE / MERGE FROM BACKUP") }
                        if (backupMessage.isNotBlank()) Text(backupMessage, style = MaterialTheme.typography.bodyMedium)
                        Text("Backup includes Leads, Call_History and Knowledge sheets. Restore merges records and keeps existing local records; it does not delete records missing from the backup.", style = MaterialTheme.typography.bodySmall)
                    }
                    "Follow-ups" -> {
                        val now = System.currentTimeMillis()
                        val cal = java.util.Calendar.getInstance().apply { set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0) }
                        val todayStart = cal.timeInMillis
                        cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
                        val tomorrowStart = cal.timeInMillis
                        cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
                        val dayAfterTomorrow = cal.timeInMillis
                        val allFollowUps = leads.filter { it.followUpAt != null }.sortedBy { it.followUpAt }
                        val overdueCount = allFollowUps.count { (it.followUpAt ?: Long.MAX_VALUE) < todayStart }
                        val todayCount = allFollowUps.count { (it.followUpAt ?: 0L) in todayStart until tomorrowStart }
                        val tomorrowCount = allFollowUps.count { (it.followUpAt ?: 0L) in tomorrowStart until dayAfterTomorrow }
                        val followUpLeads = allFollowUps.filter { lead ->
                            val due = lead.followUpAt ?: 0L
                            when (followUpFilter) {
                                "Overdue" -> due < todayStart
                                "Today" -> due in todayStart until tomorrowStart
                                "Tomorrow" -> due in tomorrowStart until dayAfterTomorrow
                                "Upcoming" -> due >= dayAfterTomorrow
                                else -> true
                            }
                        }
                        Text("Follow-up Centre", style = MaterialTheme.typography.titleLarge)
                        Text("Total: ${allFollowUps.size} • Overdue: $overdueCount • Today: $todayCount • Tomorrow: $tomorrowCount")
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("All", "Overdue", "Today", "Tomorrow", "Upcoming").forEach { filter ->
                                FilterChip(selected = followUpFilter == filter, onClick = { followUpFilter = filter }, label = { Text(filter) })
                            }
                        }
                        if (followUpLeads.isEmpty()) Text("No follow-ups scheduled. Open a Lead and use UPDATE to set a follow-up date.")
                        LazyColumn(modifier = Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(followUpLeads, key = { it.leadId }) { lead ->
                                val due = lead.followUpAt ?: 0L
                                Card(Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Text(lead.customerName, style = MaterialTheme.typography.titleMedium)
                                        Text(lead.mobile)
                                        Text("Due: ${java.text.DateFormat.getDateTimeInstance().format(java.util.Date(due))}")
                                        Text(if (due < now) "OVERDUE" else "UPCOMING", color = if (due < now) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                                        Text("Status: ${lead.status}")
                                        if (lead.remarks.isNotBlank()) Text("Remarks: ${lead.remarks}")
                                        val followUpHistory = runCatching { JSONObject(lead.customFields).optJSONArray("FollowUp_History") }.getOrNull()
                                        if (followUpHistory != null && followUpHistory.length() > 0) {
                                            val lastEvent = followUpHistory.optJSONObject(followUpHistory.length() - 1)
                                            Text("History: ${lastEvent?.optString("event").orEmpty()} • ${lastEvent?.optLong("recordedAt")?.let { java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it)) }.orEmpty()}", style = MaterialTheme.typography.bodySmall)
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(onClick = { editingLead = lead; editRemarks = lead.remarks; editStatus = lead.status; editFollowUpAt = lead.followUpAt; editCustomerId = lead.customerId; editAddress = lead.address; editSource = lead.source; editOwner = lead.ownerId; editPriority = lead.priority; editLoanAmount = if (lead.loanAmount > 0) lead.loanAmount.toString() else ""; editBusinessType = lead.businessType; editBusinessVintage = if (lead.businessVintageMonths > 0) lead.businessVintageMonths.toString() else ""; editCity = lead.city; editState = lead.state; editPinCode = lead.pinCode }) { Text("RESCHEDULE") }
                                            Button(onClick = { onUpdateLead(lead.copy(followUpAt = null, status = "Follow-up Completed")) }) { Text("COMPLETE") }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    "Remarks Review" -> {
                        Text("Remarks Classification Review", style = MaterialTheme.typography.titleLarge)
                        Text("Offline keyword suggestions only. Confirm or correct each result; ambiguous notes are flagged.")
                        val reviewItems = calls.map { call -> call to RemarksClassifier.classify(listOf(call.outcome, call.customerResponse, call.summary).filter { it.isNotBlank() }.joinToString(" ")) }
                        Text("Needs review: ${reviewItems.count { it.second.needsReview }} • Classified: ${reviewItems.count { !it.second.needsReview }}")
                        LazyColumn(modifier = Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(reviewItems, key = { it.first.callId }) { (call, assessment) ->
                                val lead = leads.firstOrNull { it.leadId == call.leadId }
                                Card(Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Text(lead?.customerName?.let(::formatCustomerName) ?: "Lead", style = MaterialTheme.typography.titleMedium)
                                        Text(lead?.mobile.orEmpty())
                                        Text("Existing outcome: ${call.outcome.ifBlank { "Not set" }}")
                                        Text("Suggested: ${assessment.category} (${assessment.confidence})")
                                        Text("Remarks: ${call.customerResponse} ${call.summary}")
                                        OutlinedButton(onClick = { editingCall = call; callOutcome = assessment.category; callResponse = call.customerResponse; callSummary = call.summary }) { Text("REVIEW / CONFIRM") }
                                    }
                                }
                            }
                        }
                    }
                    "Call Log" -> {
                        Text("Call History & Outcomes", style = MaterialTheme.typography.titleLarge)
                        Text("Total dialer entries: ${calls.size}")
                        LazyColumn(modifier = Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(calls, key = { it.callId }) { call ->
                                val lead = leads.firstOrNull { it.leadId == call.leadId }
                                Card(Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Text(lead?.customerName?.let(::formatCustomerName) ?: "Lead no longer available", style = MaterialTheme.typography.titleMedium)
                                        Text(lead?.mobile ?: "")
                                        Text("${java.text.DateFormat.getDateTimeInstance().format(java.util.Date(call.callAt))}")
                                        Text("Outcome: ${call.outcome.ifBlank { "Not updated" }}")
                                        if (call.customerResponse.isNotBlank()) Text("Response: ${call.customerResponse}")
                                        if (call.summary.isNotBlank()) Text("Notes: ${call.summary}")
                                        OutlinedButton(onClick = { editingCall = call; callOutcome = call.outcome; callResponse = call.customerResponse; callSummary = call.summary }) { Text("UPDATE OUTCOME") }
                                    }
                                }
                            }
                        }
                    }
                    "Auto Dialer" -> { AutoDialerScreen(leads = leads, calls = calls, onCallStart = onAutoCallStart, onUpdateCall = onUpdateCall, onUpdateLead = onUpdateLead) }
                    "AI Calling" -> { AICallingScreen(eligibleLeadCount = leads.count { it.mobile.filter(Char::isDigit).length >= 10 }) }
                    "Voice Assistant" -> { VoiceAssistantScreen() }
                    "Local AI" -> { LocalAiScreen() }
                    "AI Assist" -> {
                        Text("Call preparation – Hindi / English")
                        OutlinedTextField(note, { note = it }, label = { Text("Customer question / objection") }, modifier = Modifier.fillMaxWidth(), minLines = 3)
                        val reply = remember(note) { CallAssistant().objectionReply(note) }
                        Text(reply)
                    }
                    else -> {
                        OutlinedTextField(search, { search = it }, placeholder = { Text("Search name, mobile, city or PIN") }, singleLine = true, modifier = Modifier.fillMaxWidth().height(58.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("All", "Hot", "Warm", "Cold").forEach { priority ->
                                FilterChip(selected = leadPriorityFilter == priority, onClick = { leadPriorityFilter = priority }, label = { Text(priority) })
                            }
                        }
                        val query = search.trim()
                        val visibleLeads = leads.filter { lead ->
                            val leadCalls = calls.filter { it.leadId == lead.leadId }
                            val leadAttempted = leadCalls.isNotEmpty() || (lead.remarks.isNotBlank() && !RemarksClassifier.classify(lead.remarks).needsReview)
                            val leadConnected = leadCalls.any { call ->
                                listOf(call.outcome, call.customerResponse, call.summary).any { value ->
                                    listOf("connected", "interested", "callback", "call back", "talked", "answered", "converted").any { value.contains(it, true) }
                                }
                            } || listOf(lead.status, lead.remarks).any { value ->
                                listOf("connected", "interested", "callback", "call back", "talked", "answered", "converted").any { value.contains(it, true) }
                            }
                            val leadNotConnected = leadCalls.any { call ->
                                listOf(call.outcome, call.customerResponse, call.summary).any { value ->
                                    listOf("no answer", "not picked", "busy", "unreachable", "failed", "switched off").any { value.contains(it, true) }
                                }
                            } || listOf(lead.status, lead.remarks).any { value ->
                                listOf("no answer", "not picked", "busy", "unreachable", "failed", "switched off").any { value.contains(it, true) }
                            }
                            val nowCal = java.util.Calendar.getInstance()
                            nowCal.set(java.util.Calendar.HOUR_OF_DAY, 0); nowCal.set(java.util.Calendar.MINUTE, 0); nowCal.set(java.util.Calendar.SECOND, 0); nowCal.set(java.util.Calendar.MILLISECOND, 0)
                            val dayStart = nowCal.timeInMillis
                            nowCal.add(java.util.Calendar.DAY_OF_YEAR, 1); val nextDay = nowCal.timeInMillis
                            nowCal.add(java.util.Calendar.DAY_OF_YEAR, 1); val afterNextDay = nowCal.timeInMillis
                            val due = lead.followUpAt ?: 0L
                            val dashboardMatch = when (dashboardFilter) {
                                "Non-Attempted" -> !leadAttempted
                                "Attempted" -> leadAttempted
                                "Connected" -> leadConnected
                                "Not Connected" -> leadNotConnected && !leadConnected
                                "Callback" -> lead.status.contains("callback", true) || lead.remarks.contains("callback", true) || lead.remarks.contains("call back", true)
                                "Follow Up" -> lead.followUpAt != null
                                "Today Follow Up" -> due in dayStart until nextDay
                                "Missed Follow Up" -> lead.followUpAt != null && due < dayStart
                                "Tomorrow Follow Up" -> due in nextDay until afterNextDay
                                "Converted" -> lead.status.contains("converted", true)
                                else -> true
                            }
                            dashboardMatch &&
                            (leadPriorityFilter == "All" || lead.priority.equals(leadPriorityFilter, true)) &&
                            (query.isBlank() || listOf(lead.customerName, lead.mobile, lead.product, lead.city, lead.state, lead.pinCode, lead.status).any { it.contains(query, true) })
                        }
                        Text("Showing ${visibleLeads.size} of ${leads.size} leads • Filter: ${dashboardFilter}")
                        LazyColumn(modifier = Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(
                                visibleLeads,
                                key = { it.leadId }
                            ) { lead ->
                                val latestCall = calls.filter { it.leadId == lead.leadId }.maxByOrNull { it.callAt }
                                val followLabel = lead.followUpAt?.let {
                                    "Follow-up: ${java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT).format(java.util.Date(it))}"
                                } ?: "Follow-up: Not set"
                                val mapQuery = listOf(lead.address, lead.city, lead.state, lead.pinCode).filter { it.isNotBlank() }.joinToString(", ")
                                val leadGps = runCatching { JSONObject(lead.customFields) }.getOrElse { JSONObject() }
                                val savedLat = leadGps.optDouble("customerLatitude", Double.NaN)
                                val savedLng = leadGps.optDouble("customerLongitude", Double.NaN)
                                val hasSavedGps = savedLat.isFinite() && savedLng.isFinite()
                                val cleanMobile = lead.mobile.filter { it.isDigit() }.takeLast(10)
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                                    border = androidx.compose.foundation.BorderStroke(0.8.dp, androidx.compose.ui.graphics.Color(0x668FA9CF)),
                                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                                    colors = CardDefaults.cardColors(containerColor = androidx.compose.ui.graphics.Color(0xFF172946))
                                ) {
                                    val amountLabel = if (lead.loanAmount >= 100000) {
                                        val lakh = lead.loanAmount / 100000.0
                                        "${if (lakh % 1.0 == 0.0) lakh.toInt().toString() else "%.1f".format(lakh)}L"
                                    } else "₹${"%,.0f".format(lead.loanAmount)}"
                                    Column(Modifier.padding(horizontal = 9.dp, vertical = 3.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                                        // One-line identity: Customer Name | Mobile Number | Warm/Hot/Cold.
                                        Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            IconButton(
                                                onClick = {
                                                    val shareText = buildString {
                                                        appendLine("✨ 🟡 *KeyDhan™*")
                                                        appendLine("*CUSTOMER LEAD SUMMARY*")
                                                        appendLine("━━━━━━━━━━━━")
                                                        appendLine()
                                                        appendLine("👤 *CUSTOMER DETAILS*")
                                                        appendLine("Name      : " + formatCustomerName(lead.customerName))
                                                        appendLine("Mobile    : " + lead.mobile)
                                                        appendLine()
                                                        appendLine("💼 *PRODUCT & FINANCE*")
                                                        appendLine("Product   : " + lead.product)
                                                        val amountText = if (lead.loanAmount > 0.0) {
                                                            "₹" + java.text.NumberFormat.getNumberInstance(java.util.Locale("en", "IN")).format(lead.loanAmount.toLong())
                                                        } else {
                                                            "Not Specified"
                                                        }
                                                        appendLine("Amount    : " + amountText)
                                                        appendLine("Priority  : " + lead.priority)
                                                        appendLine("Status    : " + lead.status)
                                                        val hasSavedAddress = listOf(lead.address, lead.city, lead.state, lead.pinCode).any { it.isNotBlank() }
                                                        if (hasSavedAddress || hasSavedGps) {
                                                            appendLine()
                                                            appendLine("📍 *CUSTOMER LOCATION*")
                                                            if (lead.address.isNotBlank()) appendLine("Address   : " + lead.address)
                                                            if (lead.city.isNotBlank()) appendLine("City      : " + lead.city)
                                                            if (lead.state.isNotBlank()) appendLine("State     : " + lead.state)
                                                            if (lead.pinCode.isNotBlank()) appendLine("PIN       : " + lead.pinCode)
                                                            if (hasSavedAddress) {
                                                                appendLine("Address Map: https://www.google.com/maps/search/?api=1&query=" + android.net.Uri.encode(mapQuery))
                                                            }
                                                            if (hasSavedGps) {
                                                                appendLine("GPS Map   : https://maps.google.com/?q=$savedLat,$savedLng")
                                                            }
                                                        }
                                                        if (lead.remarks.isNotBlank()) {
                                                            appendLine()
                                                            appendLine("📝 *REMARKS*")
                                                            appendLine(lead.remarks)
                                                        }
                                                        appendLine()
                                                        appendLine("━━━━━━━━━━━━")
                                                        appendLine("_Shared via KeyDhan™_")
                                                    }
                                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                                        type = "text/plain"
                                                        putExtra(Intent.EXTRA_SUBJECT, "KeyDhan Lead - " + formatCustomerName(lead.customerName))
                                                        putExtra(Intent.EXTRA_TEXT, shareText)
                                                    }
                                                    context.startActivity(Intent.createChooser(sendIntent, "Share customer details"))
                                                },
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(Icons.Default.Share, contentDescription = "Share customer lead", tint = androidx.compose.ui.graphics.Color(0xFFE4C56A), modifier = Modifier.size(19.dp))
                                            }
                                            val dob = runCatching { JSONObject(lead.customFields).optString("DOB") }.getOrDefault("").trim()
                                            val birthdayNotice = birthdayAlert(dob)
                                            Row(Modifier.weight(1f), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text(lead.customerName, style = MaterialTheme.typography.titleSmall, maxLines = 1,
                                                    color = androidx.compose.ui.graphics.Color(0xFFF5F7FC), modifier = Modifier.weight(1f))
                                                if (dob.isBlank()) {
                                                    Row(
                                                        modifier = Modifier.clickable {
                                                            editName = lead.customerName
                                                            editDob = ""
                                                            editDobValue = TextFieldValue("")
                                                            editMobile = lead.mobile
                                                            editRemarks = lead.remarks
                                                            editStatus = lead.status
                                                            editFollowUpAt = lead.followUpAt
                                                            editCustomerId = lead.customerId
                                                            editAddress = lead.address
                                                            editSource = lead.source
                                                            editOwner = lead.ownerId
                                                            editPriority = lead.priority
                                                            editLoanAmount = lead.loanAmount.toString()
                                                            editBusinessType = lead.businessType
                                                            editBusinessVintage = lead.businessVintageMonths.toString()
                                                            editCity = lead.city
                                                            editState = lead.state
                                                            editPinCode = lead.pinCode
                                                            editingLead = lead
                                                        },
                                                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                                    ) {
                                                        Icon(Icons.Default.CalendarMonth, contentDescription = "DOB",
                                                            tint = androidx.compose.ui.graphics.Color(0xFFE4C56A), modifier = Modifier.size(16.dp))
                                                        Text("DOB", style = MaterialTheme.typography.labelSmall,
                                                            color = androidx.compose.ui.graphics.Color(0xFFE4C56A), maxLines = 1)
                                                    }
                                                } else {
                                                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                                        Icon(Icons.Default.CalendarMonth, contentDescription = "DOB", tint = androidx.compose.ui.graphics.Color(0xFFE4C56A), modifier = Modifier.size(16.dp))
                                                        Text("DOB", style = MaterialTheme.typography.labelSmall, color = androidx.compose.ui.graphics.Color(0xFFE4C56A), maxLines = 1)
                                                    }
                                                }
                                            }
                                            if (birthdayNotice.isNotBlank()) {
                                                Text(birthdayNotice, style = MaterialTheme.typography.labelSmall,
                                                    color = androidx.compose.ui.graphics.Color(0xFFE4C56A), maxLines = 1,
                                                    modifier = Modifier.clickable {
                                                        val message = "Dear ${lead.customerName}, wishing you a very Happy Birthday! 🎂🎉 Best wishes from KeyDhan."
                                                        val phone = lead.mobile.filter(Char::isDigit)
                                                        val uri = Uri.parse("https://wa.me/$phone?text=" + Uri.encode(message))
                                                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                                                    })
                                            }
                                            Text("☎ ${cleanMobile.takeLast(4)}", style = MaterialTheme.typography.labelSmall, maxLines = 1, color = androidx.compose.ui.graphics.Color(0xFFE6ECF5), modifier = Modifier.weight(1f, fill = false))
                                            Box {
                                                val priorityColor = when (lead.priority.lowercase()) {
                                                    "hot" -> androidx.compose.ui.graphics.Color(0xFFFF827A)
                                                    "cold" -> androidx.compose.ui.graphics.Color(0xFF82C7FF)
                                                    else -> androidx.compose.ui.graphics.Color(0xFFE4C56A)
                                                }
                                                androidx.compose.material3.Surface(
                                                    onClick = { priorityTargetLead = lead; priorityMenuExpanded = true },
                                                    shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
                                                    color = priorityColor.copy(alpha = 0.13f),
                                                    border = androidx.compose.foundation.BorderStroke(0.7.dp, priorityColor.copy(alpha = 0.55f))
                                                ) {
                                                    Text("● ${lead.priority.uppercase()}", modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp), style = MaterialTheme.typography.labelSmall, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, maxLines = 1, color = priorityColor)
                                                }
                                                DropdownMenu(expanded = priorityMenuExpanded && priorityTargetLead?.leadId == lead.leadId, onDismissRequest = { priorityMenuExpanded = false; priorityTargetLead = null }) {
                                                    listOf("Hot", "Warm", "Cold").forEach { option -> DropdownMenuItem(text = { Text(option) }, onClick = { onUpdateLead(lead.copy(priority = option)); priorityMenuExpanded = false; priorityTargetLead = null }) }
                                                }
                                            }
                                        }
                                        // Loan amount, product, four quick actions, then NEW/status.
                                        Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                            Text(amountLabel, style = MaterialTheme.typography.titleSmall, color = androidx.compose.ui.graphics.Color(0xFFFFD978), maxLines = 1)
                                            Box(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = lead.product + " ▾",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = androidx.compose.ui.graphics.Color(0xFFC5D0E2),
                                                    maxLines = 1,
                                                    modifier = Modifier.clickable { productTargetLead = lead; productMenuExpanded = true }
                                                )
                                                DropdownMenu(
                                                    expanded = productMenuExpanded && productTargetLead?.leadId == lead.leadId,
                                                    onDismissRequest = { productMenuExpanded = false; productTargetLead = null }
                                                ) {
                                                    listOf("Personal Loan", "Business Loan", "Loan Against Property (LAP)", "Home Loan", "Real Estate", "PAN", "GST Registration", "MSME / Udyam Registration", "Trademark Registration").forEach { option ->
                                                        DropdownMenuItem(
                                                            text = { Text(option) },
                                                            onClick = {
                                                                onUpdateLead(lead.copy(product = option))
                                                                productMenuExpanded = false
                                                                productTargetLead = null
                                                            }
                                                        )
                                                    }
                                                }
                                            }
                                            val googlePhoneLogo = remember(context) {
                                                runCatching {
                                                    context.packageManager.getApplicationIcon("com.google.android.dialer").toBitmap().asImageBitmap()
                                                }.getOrNull()
                                            }
                                            Box(
                                                modifier = Modifier.size(28.dp).clickable { onDial(lead) },
                                                contentAlignment = androidx.compose.ui.Alignment.Center
                                            ) {
                                                if (googlePhoneLogo != null) {
                                                    Image(googlePhoneLogo, contentDescription = "Call", modifier = Modifier.size(22.dp))
                                                } else {
                                                    Icon(Icons.Default.Call, contentDescription = "Call", tint = androidx.compose.ui.graphics.Color(0xFF1A73E8), modifier = Modifier.size(21.dp))
                                                }
                                            }
                                            val whatsappLogo = remember(context) {
                                                runCatching {
                                                    context.packageManager.getApplicationIcon("com.whatsapp").toBitmap().asImageBitmap()
                                                }.getOrNull()
                                            }
                                            androidx.compose.foundation.layout.Box(
                                                modifier = Modifier.size(28.dp).clickable {
                                                    if (cleanMobile.isNotBlank()) runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/91$cleanMobile"))) }
                                                },
                                                contentAlignment = androidx.compose.ui.Alignment.Center
                                            ) {
                                                if (whatsappLogo != null) {
                                                    Image(whatsappLogo, contentDescription = "Open WhatsApp", modifier = Modifier.size(25.dp))
                                                } else {
                                                    Icon(Icons.Default.Chat, contentDescription = "Open WhatsApp", tint = androidx.compose.ui.graphics.Color(0xFF25D366), modifier = Modifier.size(25.dp))
                                                }
                                            }
                                            androidx.compose.material3.Surface(onClick = {
                                                if (hasSavedGps) {
                                                    val navigation = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=$savedLat,$savedLng"))
                                                    val fallback = Intent(Intent.ACTION_VIEW, Uri.parse("geo:$savedLat,$savedLng?q=$savedLat,$savedLng(${Uri.encode(lead.customerName)})"))
                                                    runCatching { if (navigation.resolveActivity(context.packageManager) != null) context.startActivity(navigation) else context.startActivity(fallback) }
                                                } else if (mapQuery.isNotBlank()) {
                                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(mapQuery)}"))) }
                                                }
                                            }, enabled = hasSavedGps || mapQuery.isNotBlank(), modifier = Modifier.size(28.dp)) {
                                                Box(contentAlignment = androidx.compose.ui.Alignment.Center) {
                                                    val mapsLogo = remember(context) {
                                                        runCatching {
                                                            context.packageManager.getApplicationIcon("com.google.android.apps.maps").toBitmap().asImageBitmap()
                                                        }.getOrNull()
                                                    }
                                                    if (mapsLogo != null) {
                                                        Image(mapsLogo, contentDescription = "Open Google Maps", modifier = Modifier.size(25.dp))
                                                    } else {
                                                        Text("📍", style = MaterialTheme.typography.labelSmall)
                                                    }
                                                }
                                            }
                                            Box(
                                                modifier = Modifier.size(28.dp).clickable { gpsLeadToConfirm = lead },
                                                contentAlignment = androidx.compose.ui.Alignment.Center
                                            ) {
                                                Icon(Icons.Default.GpsFixed, contentDescription = "Capture GPS location", tint = androidx.compose.ui.graphics.Color(0xFF4285F4), modifier = Modifier.size(23.dp))
                                            }
                                            Box {
                                                androidx.compose.material3.Surface(
                                                    onClick = { statusTargetLead = lead; statusMenuExpanded = true },
                                                    shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
                                                    color = androidx.compose.ui.graphics.Color(0xFFE4C56A).copy(alpha = 0.12f),
                                                    border = androidx.compose.foundation.BorderStroke(0.7.dp, androidx.compose.ui.graphics.Color(0x99E4C56A))
                                                ) {
                                                    Text(lead.status.uppercase(), modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp), style = MaterialTheme.typography.labelSmall, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, color = androidx.compose.ui.graphics.Color(0xFFF0D58A), maxLines = 1)
                                                }
                                                DropdownMenu(expanded = statusMenuExpanded && statusTargetLead?.leadId == lead.leadId, onDismissRequest = { statusMenuExpanded = false; statusTargetLead = null }) {
                                                    listOf("New", "Attempted", "Connected", "Interested", "Follow-up", "Documents Pending", "Underwriting", "PD/FI", "Sanctioned", "Disbursed", "Converted", "Not Interested").forEach { option -> DropdownMenuItem(text = { Text(option) }, onClick = { onUpdateLead(lead.copy(status = option)); statusMenuExpanded = false; statusTargetLead = null }) }
                                                }
                                            }
                                        }
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                            Text(followLabel, style = MaterialTheme.typography.labelSmall, maxLines = 1, modifier = Modifier.weight(1f), color = if (lead.followUpAt != null) androidx.compose.ui.graphics.Color(0xFFE4C56A) else androidx.compose.ui.graphics.Color(0xFFAAB8CC))
                                            androidx.compose.material3.Surface(
                                                onClick = {
                                                    followUpLead = lead
                                                    editFollowUpAt = lead.followUpAt ?: System.currentTimeMillis()
                                                    showFollowUpPicker = true
                                                },
                                                modifier = Modifier.height(22.dp),
                                                shape = androidx.compose.foundation.shape.RoundedCornerShape(6.dp),
                                                color = androidx.compose.ui.graphics.Color(0xFFE4C56A).copy(alpha = 0.08f)
                                            ) {
                                                Box(Modifier.padding(horizontal = 4.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
                                                    Text("FOLLOW UP", style = MaterialTheme.typography.labelSmall, color = androidx.compose.ui.graphics.Color(0xFFF0D58A), fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, maxLines = 1)
                                                }
                                            }
                                            androidx.compose.material3.Surface(
                                                onClick = {
                                                    editName = lead.customerName; editDob = formatDobInput(runCatching { JSONObject(lead.customFields).optString("DOB") }.getOrDefault("")); editDobValue = TextFieldValue(editDob, selection = TextRange(editDob.length)); editMobile = lead.mobile
                                                    editRemarks = lead.remarks; editStatus = lead.status; editFollowUpAt = lead.followUpAt
                                                    editCustomerId = lead.customerId; editAddress = lead.address; editSource = lead.source
                                                    editOwner = lead.ownerId; editPriority = lead.priority; editLoanAmount = lead.loanAmount.toString()
                                                    editBusinessType = lead.businessType; editBusinessVintage = lead.businessVintageMonths.toString()
                                                    editCity = lead.city; editState = lead.state; editPinCode = lead.pinCode
                                                    editingLead = lead
                                                },
                                                modifier = Modifier.height(22.dp),
                                                shape = androidx.compose.foundation.shape.RoundedCornerShape(6.dp),
                                                color = androidx.compose.ui.graphics.Color(0xFFE4C56A).copy(alpha = 0.08f)
                                            ) {
                                                Box(Modifier.padding(horizontal = 4.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
                                                    Text("UPDATE", style = MaterialTheme.typography.labelSmall, color = androidx.compose.ui.graphics.Color(0xFFF0D58A), fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, maxLines = 1)
                                                }
                                            }
                                            androidx.compose.material3.Surface(
                                                onClick = { viewingLead = lead },
                                                modifier = Modifier.height(22.dp),
                                                shape = androidx.compose.foundation.shape.RoundedCornerShape(6.dp),
                                                color = androidx.compose.ui.graphics.Color.Transparent
                                            ) {
                                                Box(Modifier.padding(horizontal = 4.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
                                                    Text("VIEW", style = MaterialTheme.typography.labelSmall, color = androidx.compose.ui.graphics.Color(0xFFF0D58A), fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, maxLines = 1)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Text("SIM calling opens the Android dialer. Review the number, choose SIM and tap call.")
                if (showFollowUpPicker) {
                    key(editFollowUpAt) {
                        val pickerState = rememberDatePickerState(initialSelectedDateMillis = editFollowUpAt ?: System.currentTimeMillis())
                        DatePickerDialog(
                            onDismissRequest = { showFollowUpPicker = false; followUpLead = null },
                            confirmButton = {
                                TextButton(onClick = {
                                    val selectedMillis = pickerState.selectedDateMillis
                                    showFollowUpPicker = false
                                    if (selectedMillis != null) {
                                        val dateOnly = java.util.Calendar.getInstance().apply {
                                            timeInMillis = selectedMillis
                                            set(java.util.Calendar.HOUR_OF_DAY, 0)
                                            set(java.util.Calendar.MINUTE, 0)
                                            set(java.util.Calendar.SECOND, 0)
                                            set(java.util.Calendar.MILLISECOND, 0)
                                        }.timeInMillis
                                        followUpLead?.let { target ->
                                            onUpdateLead(target.copy(followUpAt = dateOnly))
                                            followUpLead = null
                                        }
                                    }
                                }) { Text("SAVE DATE") }
                            },
                            dismissButton = { TextButton(onClick = { showFollowUpPicker = false; followUpLead = null }) { Text("CANCEL") } }
                        ) { DatePicker(state = pickerState) }
                    }
                }
                gpsLeadToConfirm?.let { lead ->
                    AlertDialog(
                        onDismissRequest = { gpsLeadToConfirm = null },
                        title = { Text("Fetch Customer Location") },
                        text = { Text("Are you currently at ${formatCustomerName(lead.customerName)}'s location? If you are there, tap OK to capture this phone's current GPS coordinates and save them to this lead.") },
                        confirmButton = {
                            TextButton(onClick = {
                                val fine = androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
                                val coarse = androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_COARSE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
                                if (fine || coarse) {
                                    gpsLeadToConfirm = null
                                    fetchGpsForLead(lead)
                                } else {
                                    // Keep the selected lead until the Android permission result returns.
                                    // The launcher callback needs it to save coordinates to the correct customer.
                                    gpsPermissionLauncher.launch(arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION))
                                }
                            }) { Text("OK, FETCH GPS") }
                        },
                        dismissButton = { TextButton(onClick = { gpsLeadToConfirm = null }) { Text("CANCEL") } }
                    )
                }
                if (gpsMessageVisible) {
                    AlertDialog(
                        onDismissRequest = { gpsMessageVisible = false },
                        title = { Text("Customer GPS") },
                        text = { Text(gpsMessage) },
                        confirmButton = { TextButton(onClick = { gpsMessageVisible = false }) { Text("OK") } }
                    )
                }
                viewingLead?.let { lead ->
                    val leadCalls = calls.filter { it.leadId == lead.leadId }.sortedByDescending { it.callAt }
                    Dialog(
                        onDismissRequest = { viewingLead = null },
                        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
                    ) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(0.94f).heightIn(max = 680.dp),
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(26.dp),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 10.dp
                        ) {
                            Column(Modifier.fillMaxWidth()) {
                                Column(
                                    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant).padding(20.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text("CUSTOMER PROFILE", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                    Text(lead.customerName, style = MaterialTheme.typography.headlineSmall)
                                    Text("Lead ID • ${lead.leadId}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        AssistChip(onClick = {}, label = { Text(lead.priority.uppercase()) })
                                        AssistChip(onClick = {}, label = { Text(lead.status.uppercase()) })
                                    }
                                }
                                Column(
                                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 14.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text("CUSTOMER INFORMATION", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                    Card(Modifier.fillMaxWidth()) {
                                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text("Mobile", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                                            Text(lead.mobile, style = MaterialTheme.typography.titleMedium)
                                            HorizontalDivider()
                                            Text("Address: ${lead.address.ifBlank { "—" }}")
                                            Text("City / State / PIN: ${listOf(lead.city, lead.state, lead.pinCode).filter { it.isNotBlank() }.joinToString(", ").ifBlank { "—" }}")
                                            Text("Lead Source: ${lead.source.ifBlank { "—" }}")
                                            Text("Lead Owner: ${lead.ownerId.ifBlank { "—" }}")
                                        }
                                    }
                                    Text("LOAN INFORMATION", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                    Card(Modifier.fillMaxWidth()) {
                                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text(lead.product, style = MaterialTheme.typography.titleMedium)
                                            Text("Requested Amount", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                                            Text("₹${"%,.0f".format(lead.loanAmount)}", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
                                            Text("Business Type: ${lead.businessType.ifBlank { "—" }}")
                                            Text("Business Vintage: ${if (lead.businessVintageMonths > 0) "${lead.businessVintageMonths} months" else "—"}")
                                        }
                                    }
                                    runCatching { JSONObject(lead.customFields) }.getOrNull()?.let { fields ->
                                        if (fields.length() > 0) {
                                            Text("ADDITIONAL DETAILS", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                            Card(Modifier.fillMaxWidth()) {
                                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    fields.keys().forEach { key -> Text("$key: ${fields.optString(key)}") }
                                                }
                                            }
                                        }
                                    }
                                    Text("FOLLOW-UP & REMARKS", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                    Card(Modifier.fillMaxWidth()) {
                                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text("Next Follow-up", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                                            Text(lead.followUpAt?.let { java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it)) } ?: "Not scheduled")
                                            HorizontalDivider()
                                            Text("Latest Remarks", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                                            Text(lead.remarks.ifBlank { "No remarks yet" })
                                        }
                                    }
                                    Text("CALL ACTIVITY • ${leadCalls.size} RECORDS", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                    if (leadCalls.isEmpty()) Text("No call activity recorded yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    leadCalls.forEach { call ->
                                        Card(Modifier.fillMaxWidth()) {
                                            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text(java.text.DateFormat.getDateTimeInstance().format(java.util.Date(call.callAt)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                                                Text("Outcome: ${call.outcome.ifBlank { "Not updated" }}")
                                                if (call.customerResponse.isNotBlank()) Text("Response: ${call.customerResponse}")
                                                if (call.summary.isNotBlank()) Text("Remarks: ${call.summary}")
                                            }
                                        }
                                    }
                                }
                                HorizontalDivider()
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                                ) {
                                    TextButton(onClick = { onDial(lead) }, modifier = Modifier.weight(1f)) { Text("CALL") }
                                    TextButton(onClick = { viewingLead = null }, modifier = Modifier.weight(1f)) { Text("CLOSE") }
                                    Button(
                                        onClick = {
                                            viewingLead = null
                                            editName = lead.customerName; editDob = formatDobInput(runCatching { JSONObject(lead.customFields).optString("DOB") }.getOrDefault("")); editDobValue = TextFieldValue(editDob, selection = TextRange(editDob.length)); editMobile = lead.mobile
                                            editRemarks = lead.remarks; editStatus = lead.status; editFollowUpAt = lead.followUpAt
                                            editCustomerId = lead.customerId; editAddress = lead.address; editSource = lead.source
                                            editOwner = lead.ownerId; editPriority = lead.priority; editLoanAmount = lead.loanAmount.toString()
                                            editBusinessType = lead.businessType; editBusinessVintage = lead.businessVintageMonths.toString()
                                            editCity = lead.city; editState = lead.state; editPinCode = lead.pinCode
                                            editingLead = lead
                                        },
                                        modifier = Modifier.weight(1.35f)
                                    ) { Text("EDIT LEAD") }
                                }
                            }
                        }
                    }
                }
                editingCall?.let { call ->
                    AlertDialog(
                        onDismissRequest = { editingCall = null },
                        title = { Text("Update Call Outcome") },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(callOutcome, { callOutcome = it }, label = { Text("Outcome: Connected / No Answer / Busy / Callback") })
                                OutlinedTextField(callResponse, { callResponse = it }, label = { Text("Customer response") }, minLines = 2)
                                OutlinedTextField(callSummary, { callSummary = it }, label = { Text("Call notes / next action") }, minLines = 2)
                            }
                        },
                        confirmButton = { TextButton(onClick = { onUpdateCall(call.copy(outcome = callOutcome.trim(), customerResponse = callResponse.trim(), summary = callSummary.trim())); editingCall = null }) { Text("SAVE") } },
                        dismissButton = { TextButton(onClick = { editingCall = null }) { Text("CANCEL") } }
                    )
                }
                editingLead?.let { lead ->
                    Dialog(
                        onDismissRequest = { editingLead = null },
                        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
                    ) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(0.94f).heightIn(max = 680.dp),
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(26.dp),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 10.dp
                        ) {
                            Column(Modifier.fillMaxWidth()) {
                                Column(
                                    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant).padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text("LEAD MANAGEMENT", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                    Text("Update Lead", style = MaterialTheme.typography.headlineSmall)
                                    Text("${formatCustomerName(lead.customerName)} • ${lead.mobile}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Column(
                                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedTextField(editName, { editName = it }, label = { Text("Customer Name") }, modifier = Modifier.fillMaxWidth())
                                    OutlinedTextField(value = editDobValue, onValueChange = { value -> val formatted = formattedDobValue(value); editDobValue = formatted; editDob = formatted.text }, label = { Text("Date of Birth (DD/MM/YYYY)") }, placeholder = { Text("DD/MM/YYYY") }, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next), supportingText = { Text("Birthday alerts: Today, Tomorrow and This Week") })
                                    OutlinedTextField(editMobile, { editMobile = it.filter(Char::isDigit).take(10) }, label = { Text("Mobile Number (10 digits)") }, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                                    OutlinedTextField(editAddress, { editAddress = it }, label = { Text("Address (optional)") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                                    OutlinedTextField(editSource, { editSource = it }, label = { Text("Lead Source") }, modifier = Modifier.fillMaxWidth())
                                    OutlinedTextField(editOwner, { editOwner = it }, label = { Text("Lead Owner / Employee ID") }, modifier = Modifier.fillMaxWidth())
                                    Box(Modifier.fillMaxWidth()) {
                                        OutlinedButton(onClick = { priorityMenuExpanded = true }, modifier = Modifier.fillMaxWidth()) { Text("Priority: $editPriority") }
                                        DropdownMenu(expanded = priorityMenuExpanded, onDismissRequest = { priorityMenuExpanded = false }) {
                                            listOf("Hot", "Warm", "Cold").forEach { option -> DropdownMenuItem(text = { Text(option) }, onClick = { editPriority = option; priorityMenuExpanded = false }) }
                                        }
                                    }
                                    OutlinedTextField(editLoanAmount, { editLoanAmount = it }, label = { Text("Loan Amount (₹)") }, modifier = Modifier.fillMaxWidth())
                                    OutlinedTextField(editBusinessType, { editBusinessType = it }, label = { Text("Business Type") }, modifier = Modifier.fillMaxWidth())
                                    OutlinedTextField(editBusinessVintage, { editBusinessVintage = it }, label = { Text("Business Vintage (months)") }, modifier = Modifier.fillMaxWidth())
                                    OutlinedTextField(editCity, { editCity = it }, label = { Text("City") }, modifier = Modifier.fillMaxWidth())
                                    OutlinedTextField(editState, { editState = it }, label = { Text("State") }, modifier = Modifier.fillMaxWidth())
                                    OutlinedTextField(editPinCode, { editPinCode = it.filter(Char::isDigit).take(6) }, label = { Text("PIN Code") }, modifier = Modifier.fillMaxWidth())
                                    Box(Modifier.fillMaxWidth()) {
                                        OutlinedButton(onClick = { statusMenuExpanded = true }, modifier = Modifier.fillMaxWidth()) { Text("Status: $editStatus") }
                                        DropdownMenu(expanded = statusMenuExpanded, onDismissRequest = { statusMenuExpanded = false }) {
                                            listOf("New", "Attempted", "Connected", "Interested", "Follow-up", "Documents Pending", "Underwriting", "PD/FI", "Sanctioned", "Disbursed", "Converted", "Not Interested").forEach { option -> DropdownMenuItem(text = { Text(option) }, onClick = { editStatus = option; statusMenuExpanded = false }) }
                                        }
                                    }
                                    OutlinedTextField(editRemarks, { editRemarks = it }, label = { Text("Remarks / Customer response") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                                    OutlinedButton(onClick = { showFollowUpPicker = true }, modifier = Modifier.fillMaxWidth()) {
                                        Text(if (editFollowUpAt == null) "SET FOLLOW-UP DATE & TIME" else "CHANGE FOLLOW-UP DATE & TIME")
                                    }
                                    if (editFollowUpAt != null) {
                                        Text("Selected: ${java.text.DateFormat.getDateTimeInstance().format(java.util.Date(editFollowUpAt!!))}")
                                        TextButton(onClick = { editFollowUpAt = null }) { Text("CLEAR FOLLOW-UP") }
                                    }
                                }
                                HorizontalDivider()
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(onClick = { editingLead = null }, modifier = Modifier.weight(1f)) { Text("CANCEL") }
                                    if (editMobile.filter(Char::isDigit).length != 10) {
                                        Text("Mobile number must be exactly 10 digits.", color = MaterialTheme.colorScheme.error)
                                    }
                                    Button(
                                        onClick = {
                                            onUpdateLead(lead.copy(
                                                customerName = formatCustomerName(editName), mobile = editMobile.filter(Char::isDigit),
                                                customFields = runCatching { JSONObject(lead.customFields).put("DOB", formatDobInput(editDob).takeIf { it.length == 10 } ?: editDob.trim()).toString() }.getOrDefault(lead.customFields),
                                                status = editStatus.trim().ifBlank { "New" }, remarks = editRemarks.trim(),
                                                followUpAt = editFollowUpAt, address = editAddress.trim(),
                                                source = editSource.trim(), ownerId = editOwner.trim(),
                                                priority = editPriority.trim().ifBlank { "Warm" },
                                                loanAmount = editLoanAmount.replace(",", "").toDoubleOrNull() ?: 0.0,
                                                businessType = editBusinessType.trim(),
                                                businessVintageMonths = editBusinessVintage.toIntOrNull() ?: 0,
                                                city = editCity.trim(), state = editState.trim(), pinCode = editPinCode.trim()
                                            ))
                                            editingLead = null
                                        },
                                        enabled = editMobile.filter(Char::isDigit).length == 10,
                                        modifier = Modifier.weight(1.25f)
                                    ) { Text("SAVE UPDATE") }
                                }
                            }
                        }
                    }
                }
            }
        }
        }
    }
}
