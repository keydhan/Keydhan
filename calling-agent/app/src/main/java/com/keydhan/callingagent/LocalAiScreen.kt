package com.keydhan.callingagent

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.collect
import java.io.File

@Composable
fun LocalAiScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var modelPath by remember { mutableStateOf<String?>(null) }
    var chat by remember { mutableStateOf<LocalLlmChat?>(null) }
    var prompt by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Import a compatible .litertlm model stored on this device.") }
    var busy by remember { mutableStateOf(false) }

    val modelPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                busy = true
                status = "Copying model to private app storage..."
                runCatching {
                    val file = withContext(Dispatchers.IO) { copyModelToPrivateStorage(context, uri) }
                    modelPath = file.absolutePath
                    status = "Model copied. Tap LOAD MODEL to initialize it on this phone."
                }.onFailure { status = "Model import failed: ${it.message}" }
                busy = false
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { chat?.close() }
    }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Local AI – On-device Qwen / LiteRT-LM", style = MaterialTheme.typography.titleLarge)
        Text("Model runs locally. It is not uploaded to a KeyDhan server.")
        OutlinedButton(onClick = { modelPicker.launch(arrayOf("*/*")) }, enabled = !busy) { Text("IMPORT .litertlm MODEL") }
        Text(modelPath?.substringAfterLast('/') ?: "No model selected")
        Button(
            onClick = {
                val path = modelPath ?: return@Button
                scope.launch {
                    busy = true
                    status = "Loading model. This may take several seconds..."
                    runCatching {
                        val loaded = LocalLlmChat.open(File(path))
                        chat?.close()
                        chat = loaded
                        status = "Model loaded. Ask a question below."
                    }.onFailure { status = "Model load failed: ${it.message}" }
                    busy = false
                }
            },
            enabled = modelPath != null && !busy,
            modifier = Modifier.fillMaxWidth()
        ) { Text("LOAD MODEL") }
        Text(status, style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(
            value = prompt,
            onValueChange = { prompt = it },
            label = { Text("Ask in Hindi or English") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2
        )
        Button(
            onClick = {
                val active = chat ?: return@Button
                val question = prompt.trim()
                if (question.isNotBlank()) {
                    scope.launch {
                        busy = true
                        answer = ""
                        runCatching {
                            active.ask(question).collect { message ->
                                answer += message.toString()
                            }
                        }.onFailure { answer = "Generation failed: ${it.message}" }
                        busy = false
                    }
                }
            },
            enabled = chat != null && prompt.isNotBlank() && !busy,
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (busy) "PLEASE WAIT..." else "ASK LOCAL AI") }
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            item { Text(answer) }
        }
    }
}

private fun copyModelToPrivateStorage(context: Context, uri: Uri): File {
    val displayName = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    } ?: "local-model.litertlm"
    require(displayName.endsWith(".litertlm", true)) {
        "LiteRT-LM requires a .litertlm model file. A GGUF or .task file cannot be loaded directly."
    }
    val directory = File(context.filesDir, "models").apply { mkdirs() }
    val target = File(directory, displayName)
    context.contentResolver.openInputStream(uri)?.use { input ->
        target.outputStream().use { output -> input.copyTo(output) }
    } ?: error("Unable to read selected model file")
    return target
}
