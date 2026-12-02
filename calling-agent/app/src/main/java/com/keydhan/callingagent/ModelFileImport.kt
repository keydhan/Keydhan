package com.keydhan.callingagent

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun ImportLiteRtModelButton(
    onImported: (File) -> Unit,
    onError: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                runCatching { copyModelIntoPrivateStorage(context, uri) }
                    .onSuccess(onImported)
                    .onFailure { onError(it.message ?: "Model import failed") }
            }
        }
    }
    Button(onClick = { picker.launch(arrayOf("*/*")) }) {
        Text("Import .litertlm model")
    }
}

private suspend fun copyModelIntoPrivateStorage(context: Context, uri: Uri): File =
    withContext(Dispatchers.IO) {
        val name = queryDisplayName(context, uri)
        require(name.endsWith(".litertlm", ignoreCase = true)) {
            "Please select a .litertlm model file"
        }
        val target = File(context.filesDir, "models/$name")
        target.parentFile?.mkdirs()
        context.contentResolver.openInputStream(uri).use { input ->
            requireNotNull(input) { "Unable to read selected model file" }
            target.outputStream().use { output -> input.copyTo(output) }
        }
        require(target.length() > 50L * 1024L * 1024L) {
            "Selected file is too small to be a valid language model"
        }
        target
    }

private fun queryDisplayName(context: Context, uri: Uri): String {
    val cursor = context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
    cursor?.use {
        if (it.moveToFirst()) {
            val index = it.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (index >= 0) return it.getString(index)
        }
    }
    return uri.lastPathSegment?.substringAfterLast('/') ?: "imported-model.litertlm"
}
