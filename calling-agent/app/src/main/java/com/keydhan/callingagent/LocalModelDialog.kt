package com.keydhan.callingagent

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.io.File

@Composable
fun LocalModelStatus(models: List<File>, modifier: Modifier = Modifier) {
    Card(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("On-device AI model", style = MaterialTheme.typography.titleMedium)
            Text("Local model files stay in app-private storage.")
            if (models.isEmpty()) Text("No model imported yet. Import a compatible .litertlm model to enable offline inference.")
            models.forEach { Text("• ${it.name}") }
        }
    }
}
