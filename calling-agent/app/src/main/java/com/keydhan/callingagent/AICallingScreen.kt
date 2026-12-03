package com.keydhan.callingagent

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun AICallingScreen(eligibleLeadCount: Int) {
    var dailyTarget by remember { mutableIntStateOf(25) }
    var greeting by remember { mutableStateOf("नमस्कार जी, मैं KeyDhan की ओर से बात कर रहा हूँ। क्या आप Business Loan की जानकारी लेना चाहेंगे?") }
    var conversationGuide by remember { mutableStateOf("ग्राहक की बात ध्यान से सुनें। जरूरत पड़ने पर लोन की राशि, बिजनेस का प्रकार, बिजनेस की अवधि और सुविधाजनक callback समय पूछें। ब्याज दर, मंजूरी या पात्रता की गारंटी न दें।") }
    var language by remember { mutableStateOf("Hindi") }
    var disclosure by remember { mutableStateOf(true) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("KEYDHAN AI VOICE CALLING", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("CUSTOMER DATA & AI CALL PRIVACY", style = MaterialTheme.typography.titleMedium)
                Text("CRM customer records are stored locally on this device. Automatic KeyDhan server sync is not configured.")
                Text("When AI calling is enabled, the selected AI voice and telephony providers will receive the phone number and call data needed to place and handle the call. Share only the minimum necessary information and use opted-in leads.")
            }
        }
        Text("AI पहले परिचय देगा, फिर ग्राहक के जवाब सुनकर बातचीत आगे बढ़ाएगा।")
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("PROVIDER CONNECTION", style = MaterialTheme.typography.titleMedium)
                Text("अभी Cloud Telephony account और API credentials जोड़ना बाकी है।")
                Text("स्थिति: Provider not connected", color = MaterialTheme.colorScheme.error)
                Text("यह स्क्रीन तैयारी और configuration के लिए है। Provider जुड़ने तक कोई वास्तविक कॉल शुरू नहीं होगी।")
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("DAILY CALL PLAN", style = MaterialTheme.typography.titleMedium)
                Text("आज का लक्ष्य: $dailyTarget calls")
                Slider(value = dailyTarget.toFloat(), onValueChange = { dailyTarget = it.toInt() }, valueRange = 20f..30f, steps = 9)
                Text("CRM में eligible leads: $eligibleLeadCount")
                LinearProgressIndicator(progress = 0f, modifier = Modifier.fillMaxWidth())
                Text("आज की प्रगति: 0 / $dailyTarget")
            }
        }
        Text("CALL OPENING SCRIPT", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(value = greeting, onValueChange = { greeting = it }, modifier = Modifier.fillMaxWidth(), minLines = 3, label = { Text("AI का शुरुआती परिचय") })
        Text("AI CONVERSATION INSTRUCTIONS", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(value = conversationGuide, onValueChange = { conversationGuide = it }, modifier = Modifier.fillMaxWidth(), minLines = 4, label = { Text("AI बातचीत कैसे आगे बढ़ाए") })
        Text("VOICE LANGUAGE", style = MaterialTheme.typography.titleMedium)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            listOf("Hindi", "Hinglish", "English").forEachIndexed { index, item ->
                SegmentedButton(selected = language == item, onClick = { language = item }, shape = SegmentedButtonDefaults.itemShape(index = index, count = 3)) { Text(item) }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Checkbox(checked = disclosure, onCheckedChange = { disclosure = it })
            Text("AI अपनी पहचान AI voice assistant के रूप में बताएगा और कॉल रिकॉर्ड/प्रोसेस होने पर आवश्यक सूचना देगा।", modifier = Modifier.weight(1f))
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("CUSTOMER SAFETY & COMPLIANCE", style = MaterialTheme.typography.titleMedium)
                Text("केवल वैध, सहमति-प्राप्त enquiries पर कॉल करें। लागू TRAI/UCC, DND, consent, calling-hour और provider requirements का पालन करें। ग्राहक मना करे तो आगे promotional calls न करें।")
                Text("AI को ब्याज दर, loan approval या eligibility की गारंटी देने की अनुमति नहीं होगी।")
            }
        }
        Button(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) { Text("CONNECT PROVIDER TO ENABLE AI CALLING") }
        Text("अगला तकनीकी चरण: provider adapter, secure server-side credentials, call webhook, Hindi speech-to-text, AI response और text-to-speech जोड़ना। API secret मोबाइल ऐप में नहीं रखा जाएगा।", style = MaterialTheme.typography.bodySmall)
    }
}
