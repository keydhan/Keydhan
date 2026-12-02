package com.keydhan.callingagent

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.keydhan.callingagent.data.CallHistoryEntity
import com.keydhan.callingagent.data.LeadEntity
import org.json.JSONObject
import java.util.UUID

@Composable
fun AutoDialerScreen(
    leads: List<LeadEntity>,
    calls: List<CallHistoryEntity>,
    onCallStart: (LeadEntity, String) -> Unit,
    onUpdateCall: (CallHistoryEntity) -> Unit,
    onUpdateLead: (LeadEntity) -> Unit
) {
    val context = LocalContext.current
    val queue = remember(leads) { leads.filter { it.mobile.filter(Char::isDigit).length >= 10 }.sortedBy { it.updatedAt } }
    var position by remember { mutableIntStateOf(0) }
    var activeCallId by remember { mutableStateOf<String?>(null) }
    var outcome by remember { mutableStateOf("Connected") }
    var response by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Ready. Review each lead before calling.") }
    var pendingLead by remember { mutableStateOf<LeadEntity?>(null) }

    fun launchCall(lead: LeadEntity) {
        val id = UUID.randomUUID().toString()
        val intent = Intent(Intent.ACTION_CALL, Uri.parse("tel:${lead.mobile}"))
        runCatching {
            onCallStart(lead, id)
            context.startActivity(intent)
            activeCallId = id
            pendingLead = lead
            status = "Call started for ${lead.customerName}. Return to KeyDhan after the call and save the outcome."
        }.onFailure {
            status = "Could not start call: ${it.message ?: "Check Phone permission and SIM availability."}"
        }
    }

    val callPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val lead = pendingLead
        if (granted && lead != null) launchCall(lead)
        else status = "Phone permission denied. Allow Phone permission to use SIM Auto Dialer."
    }

    val current = queue.getOrNull(position)
    val savedCalls = calls.size

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("KEYDHAN SIM AUTO DIALER", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        Text("Queue: ${queue.size} leads • Call records: $savedCalls • Position: ${if (queue.isEmpty()) 0 else position + 1}")
        LinearProgressIndicator(progress = if (queue.isEmpty()) 0f else (position + 1).toFloat() / queue.size, modifier = Modifier.fillMaxWidth())
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (current == null) {
                    Text("Calling queue complete", style = MaterialTheme.typography.titleMedium)
                    Text("All eligible leads have been reached in this session. You can review the list below.")
                } else {
                    Text(current.customerName.ifBlank { "Customer" }, style = MaterialTheme.typography.headlineSmall)
                    Text(current.mobile, style = MaterialTheme.typography.titleMedium)
                    Text("Product: ${current.product.ifBlank { "Not specified" }}")
                    Text("CRM status: ${current.status}")
                    if (current.remarks.isNotBlank()) Text("Previous remarks: ${current.remarks}")
                    Button(
                        onClick = {
                            pendingLead = current
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) {
                                launchCall(current)
                            } else {
                                callPermission.launch(Manifest.permission.CALL_PHONE)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = activeCallId == null
                    ) { Text("CALL USING MOBILE SIM") }
                }
            }
        }
        if (activeCallId != null && pendingLead != null) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("SAVE CALL RESULT", style = MaterialTheme.typography.titleMedium)
                    Text("When the call ends, return here and select the result. KeyDhan saves it to CRM and includes it in the next Excel export.")
                    OutlinedTextField(outcome, { outcome = it }, label = { Text("Outcome: Connected / No Answer / Busy / Callback / Not Interested") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(response, { response = it }, label = { Text("Customer response") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                    OutlinedTextField(notes, { notes = it }, label = { Text("Remarks / Next action") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                    Button(onClick = {
                        val lead = pendingLead!!
                        val id = activeCallId!!
                        val existing = calls.firstOrNull { it.callId == id }
                        val call = (existing ?: CallHistoryEntity(callId = id, leadId = lead.leadId)).copy(
                            outcome = outcome.trim(),
                            customerResponse = response.trim(),
                            summary = notes.trim()
                        )
                        onUpdateCall(call)
                        val fields = runCatching { JSONObject(lead.customFields) }.getOrElse { JSONObject() }
                        fields.put("Last_Call_Status", outcome.trim())
                        fields.put("Last_Call_At", java.text.DateFormat.getDateTimeInstance().format(java.util.Date()))
                        fields.put("Customer_Response", response.trim())
                        fields.put("Call_Notes", notes.trim())
                        onUpdateLead(lead.copy(
                            status = outcome.trim().ifBlank { "Attempted" },
                            remarks = listOf(response.trim(), notes.trim()).filter { it.isNotBlank() }.joinToString(" | "),
                            customFields = fields.toString()
                        ))
                        activeCallId = null
                        pendingLead = null
                        if (position < queue.lastIndex) position++
                        response = ""
                        notes = ""
                        outcome = "Connected"
                        status = "Result saved to CRM. Tap NEXT LEAD to continue."
                    }, modifier = Modifier.fillMaxWidth()) { Text("SAVE RESULT TO CRM") }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = { if (position > 0) position-- }, enabled = position > 0 && activeCallId == null, modifier = Modifier.weight(1f)) { Text("PREVIOUS") }
            Button(onClick = { if (position < queue.lastIndex && activeCallId == null) position++; status = "Next lead ready. Review details and tap Call." }, enabled = position < queue.lastIndex && activeCallId == null, modifier = Modifier.weight(1f)) { Text("NEXT LEAD") }
        }
        Text(status, style = MaterialTheme.typography.bodySmall)
        Text("Important: Android SIM Auto Dialer can place calls, but normal apps cannot inject AI speech into a live cellular call or continuously capture both sides. This version records outcomes entered after each call. Full Hindi AI conversation requires a supported telephony/VoIP integration.", style = MaterialTheme.typography.bodySmall)
        Text("LEAD QUEUE", style = MaterialTheme.typography.titleMedium)
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(queue, key = { it.leadId }) { lead ->
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text(lead.customerName.ifBlank { "Customer" }, style = MaterialTheme.typography.titleSmall)
                            Text(lead.mobile, style = MaterialTheme.typography.bodySmall)
                            Text(lead.status, style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = { position = queue.indexOfFirst { it.leadId == lead.leadId }; status = "Selected ${lead.customerName}" }, enabled = activeCallId == null) { Text("SELECT") }
                    }
                }
            }
        }
    }
}
