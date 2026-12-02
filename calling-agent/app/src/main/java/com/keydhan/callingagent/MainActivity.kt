package com.keydhan.callingagent

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.keydhan.callingagent.data.AppDatabase
import com.keydhan.callingagent.data.LeadEntity
import kotlinx.coroutines.launch
import java.util.UUID

class MainActivity : ComponentActivity() {
    private val database by lazy { AppDatabase.get(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val leads by database.leads().observeLeads().collectAsState(initial = emptyList())

            // Seed demo records only on a genuinely empty first launch.
            LaunchedEffect(leads.size) {
                if (leads.isEmpty()) {
                    database.leads().upsert(
                        LeadEntity(
                            leadId = "sample-9876543210",
                            customerName = "Sample Customer",
                            mobile = "9876543210",
                            product = "Personal Loan"
                        )
                    )
                    database.leads().upsert(
                        LeadEntity(
                            leadId = "demo-9876501234",
                            customerName = "Demo Lead",
                            mobile = "9876501234",
                            product = "Business Loan"
                        )
                    )
                }
            }

            KeyDhanApp(
                leads = leads,
                onSaveLead = { name, number, product ->
                    lifecycleScope.launch {
                        val normalizedMobile = number.filter { it.isDigit() }
                        database.leads().upsert(
                            LeadEntity(
                                leadId = UUID.randomUUID().toString(),
                                customerName = name.trim(),
                                mobile = normalizedMobile,
                                product = product.trim(),
                                status = "New"
                            )
                        )
                    }
                },
                onDial = { number ->
                    startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")))
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KeyDhanApp(
    leads: List<LeadEntity>,
    onSaveLead: (String, String, String) -> Unit,
    onDial: (String) -> Unit
) {
    var selected by remember { mutableStateOf("My CRM") }
    var search by remember { mutableStateOf("") }
    var mobile by remember { mutableStateOf("") }
    var customer by remember { mutableStateOf("") }
    var product by remember { mutableStateOf("Personal Loan") }
    var note by remember { mutableStateOf("") }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = androidx.compose.ui.graphics.Color(0xFFD4AF37),
        background = androidx.compose.ui.graphics.Color(0xFF0B1730),
        surface = androidx.compose.ui.graphics.Color(0xFF142544)
    )) {
        Scaffold(topBar = {
            TopAppBar(title = { Text("KeyDhan™ Calling Agent") })
        }) { pad ->
            Column(
                Modifier.fillMaxSize().padding(pad).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("My CRM", "Add Lead", "AI Assist").forEach { item ->
                        FilterChip(
                            selected = selected == item,
                            onClick = { selected = item },
                            label = { Text(item) }
                        )
                    }
                }
                when (selected) {
                    "Add Lead" -> {
                        OutlinedTextField(
                            customer, { customer = it },
                            label = { Text("Customer name") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            mobile, { mobile = it },
                            label = { Text("Mobile number") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            product, { product = it },
                            label = { Text("Loan / Product") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                val cleanMobile = mobile.filter { it.isDigit() }
                                if (customer.isNotBlank() && cleanMobile.length >= 10) {
                                    onSaveLead(customer, cleanMobile, product)
                                    customer = ""
                                    mobile = ""
                                    product = "Personal Loan"
                                    selected = "My CRM"
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Save Lead") }
                    }
                    "AI Assist" -> {
                        Text("Call preparation – Hindi / English")
                        OutlinedTextField(
                            note, { note = it },
                            label = { Text("Customer question / objection") },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 3
                        )
                        val reply = remember(note) { CallAssistant().objectionReply(note) }
                        Text(reply)
                    }
                    else -> {
                        OutlinedTextField(
                            search, { search = it },
                            label = { Text("Search name or mobile") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(
                                leads.filter {
                                    it.customerName.contains(search, true) ||
                                        it.mobile.contains(search)
                                },
                                key = { it.leadId }
                            ) { lead ->
                                Card(Modifier.fillMaxWidth()) {
                                    Column(
                                        Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(lead.customerName, style = MaterialTheme.typography.titleMedium)
                                        Text("${lead.mobile} • ${lead.product}")
                                        Text("Status: ${lead.status}")
                                        Button(onClick = { onDial(lead.mobile) }) {
                                            Text("CALL")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Text("SIM calling opens the Android dialer. Review the number, choose SIM and tap call.")
            }
        }
    }
}
