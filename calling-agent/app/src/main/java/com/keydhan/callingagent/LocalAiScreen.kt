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
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.collect
import java.io.File

private const val LOCAL_AI_PREFS = "keydhan_local_ai"
private const val PREF_MODEL_FILE_NAME = "selected_model_file_name"

@Composable
fun LocalAiScreen() {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var modelPath by remember { mutableStateOf<String?>(null) }
    var chat by remember { mutableStateOf<LocalLlmChat?>(null) }
    var prompt by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Checking for a previously imported model...") }
    var busy by remember { mutableStateOf(false) }
    var generationJob by remember { mutableStateOf<Job?>(null) }

    // Restore the model filename from app-private storage. The model itself is copied
    // into filesDir, so no temporary Storage Access Framework URI permission is needed.
    LaunchedEffect(context) {
        val savedName = context.getSharedPreferences(LOCAL_AI_PREFS, Context.MODE_PRIVATE)
            .getString(PREF_MODEL_FILE_NAME, null)
        val safeName = savedName?.let { File(it).name }?.takeIf { it == savedName }
        val savedFile = safeName?.let { File(context.filesDir, "models/$it") }

        if (savedFile == null || !savedFile.isFile || savedFile.length() == 0L) {
            context.getSharedPreferences(LOCAL_AI_PREFS, Context.MODE_PRIVATE)
                .edit().remove(PREF_MODEL_FILE_NAME).apply()
            status = "Import a compatible .litertlm model stored on this device."
            return@LaunchedEffect
        }

        modelPath = savedFile.absolutePath
        busy = true
        status = "Previous model found. Restoring and loading..."
        runCatching { LocalLlmChat.open(savedFile) }
            .onSuccess {
                chat = it
                status = "Model restored and loaded. Ask a question below."
            }
            .onFailure {
                status = "Model found, but auto-load failed: ${it.message ?: "Unknown error"}. Tap LOAD MODEL to retry."
            }
        busy = false
    }

    val modelPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                busy = true
                status = "Copying model to private app storage..."
                // Close any existing engine before replacing a model with the same name.
                chat = null
                runCatching {
                    val file = withContext(Dispatchers.IO) { copyModelToPrivateStorage(context, uri) }
                    context.getSharedPreferences(LOCAL_AI_PREFS, Context.MODE_PRIVATE)
                        .edit().putString(PREF_MODEL_FILE_NAME, file.name).apply()
                    modelPath = file.absolutePath
                    answer = ""
                    status = "Model saved on this device. Loading model..."
                    LocalLlmChat.open(file)
                }.onSuccess {
                    chat = it
                    status = "Model imported, restored and loaded. Ask a question below."
                }.onFailure {
                    status = "Model import/load failed: ${it.message ?: "Unknown error"}"
                }
                busy = false
            }
        }
    }

    DisposableEffect(chat) {
        val activeChat = chat
        onDispose { activeChat?.close() }
    }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Local AI – On-device Qwen / LiteRT-LM", style = MaterialTheme.typography.titleLarge)
        Text("Model runs locally. It is not uploaded to a KeyDhan server.")
        OutlinedButton(onClick = { modelPicker.launch(arrayOf("*/*")) }, enabled = !busy) {
            Text("IMPORT .litertlm MODEL")
        }
        Text(modelPath?.substringAfterLast('/') ?: "No model selected")
        Button(
            onClick = {
                val path = modelPath ?: return@Button
                scope.launch {
                    busy = true
                    status = "Loading model. This may take several seconds..."
                    chat = null
                    runCatching { LocalLlmChat.open(File(path)) }
                        .onSuccess {
                            chat = it
                            status = "Model loaded. Ask a question below."
                        }
                        .onFailure { status = "Model load failed: ${it.message}" }
                    busy = false
                }
            },
            enabled = modelPath != null && chat == null && !busy,
            modifier = Modifier.fillMaxWidth()
        ) { Text("LOAD MODEL") }
        Text(status, style = MaterialTheme.typography.bodySmall)
        if (busy && chat != null) {
            OutlinedButton(
                onClick = {
                    chat?.cancelGeneration()
                    generationJob?.cancel()
                    busy = false
                    status = "Generation cancelled. You can try a shorter question."
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("CANCEL GENERATION") }
        }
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
                    generationJob = scope.launch {
                        busy = true
                        answer = ""
                        status = "Generating a short reply on this phone. You can cancel if it takes too long."
                        try {
                            withTimeout(60_000L) {
                                active.ask(question).collect { message ->
                                    val chunk = message.toString()
                                    if (chunk.isNotEmpty()) answer += chunk
                                }
                            }
                            status = if (answer.isBlank()) {
                                "No text response received. Check model compatibility and try a shorter prompt."
                            } else {
                                "Reply ready."
                            }
                        } catch (timeout: TimeoutCancellationException) {
                            active.cancelGeneration()
                            status = "Response timed out after 60 seconds. Try again with a shorter question."
                        } catch (error: Throwable) {
                            status = "Generation failed: ${error.message ?: "Unknown LiteRT-LM error"}"
                        } finally {
                            busy = false
                            generationJob = null
                        }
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
    val target = File(directory, File(displayName).name)
    context.contentResolver.openInputStream(uri)?.use { input ->
        target.outputStream().use { output -> input.copyTo(output) }
    } ?: error("Unable to read selected model file")
    require(target.length() > 0L) { "The selected model file is empty" }
    return target
}
