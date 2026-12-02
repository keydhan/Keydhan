package com.keydhan.callingagent

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import android.content.pm.PackageManager
import java.util.Locale

@Composable
fun VoiceAssistantScreen() {
    val context = LocalContext.current
    var transcript by remember { mutableStateOf("") }
    var reply by remember { mutableStateOf("नमस्ते! माइक दबाकर बोलना शुरू करें।") }
    var status by remember { mutableStateOf("Ready") }
    var listening by remember { mutableStateOf(false) }
    var language by remember { mutableStateOf("hi") }
    var ttsReady by remember { mutableStateOf(false) }
    var hasPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    var recognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
        if (!granted) status = "Microphone permission is required"
    }

    DisposableEffect(context) {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(context)
            recognizer?.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) { status = "Listening…" }
                override fun onBeginningOfSpeech() { status = "Listening…" }
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() { listening = false; status = "Processing speech…" }
                override fun onError(error: Int) {
                    listening = false
                    status = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH -> "Could not understand. Please speak again."
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected. Tap mic and try again."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission missing"
                        else -> "Speech recognition error ($error). Check speech services/internet."
                    }
                }
                override fun onResults(results: Bundle?) {
                    listening = false
                    val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    transcript = spoken
                    if (spoken.isNotBlank()) {
                        val answer = CallAssistant().objectionReply(spoken, language)
                        reply = answer
                        status = "Reply ready"
                        tts?.speak(answer, TextToSpeech.QUEUE_FLUSH, null, "keydhan-voice-reply")
                    } else status = "No speech detected"
                }
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        } else status = "Speech recognition service is not available on this phone"
        tts = TextToSpeech(context) { result ->
            ttsReady = result == TextToSpeech.SUCCESS
            if (ttsReady) tts?.language = if (language == "en") Locale("en", "IN") else Locale("hi", "IN")
        }
        onDispose {
            runCatching { recognizer?.destroy() }
            runCatching { tts?.stop(); tts?.shutdown() }
            recognizer = null
            tts = null
        }
    }

    fun startListening() {
        if (!hasPermission) {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        val sr = recognizer
        if (sr == null) {
            status = "Speech service unavailable. Install/enable Google Speech Services."
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (language == "en") "en-IN" else "hi-IN")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            if (Build.VERSION.SDK_INT >= 33) putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        }
        listening = true
        status = "Starting microphone…"
        runCatching { sr.startListening(intent) }.onFailure {
            listening = false
            status = "Could not start microphone: ${it.message}"
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("KEYDHAN VOICE ASSISTANT", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        Text("Speak in Hindi or English. Your speech is converted to text, a sales reply is prepared, and the phone speaks the reply.")
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SegmentedButton(selected = language == "hi", onClick = { language = "hi"; tts?.language = Locale("hi", "IN") }, shape = SegmentedButtonDefaults.itemShape(0, 2)) { Text("हिंदी") }
            SegmentedButton(selected = language == "en", onClick = { language = "en"; tts?.language = Locale("en", "IN") }, shape = SegmentedButtonDefaults.itemShape(1, 2)) { Text("English") }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("VOICE INPUT", style = MaterialTheme.typography.labelLarge)
                Text(if (transcript.isBlank()) "आपने जो बोला, वह यहाँ दिखाई देगा।" else transcript)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { if (listening) { recognizer?.cancel(); listening = false; status = "Cancelled" } else startListening() }, modifier = Modifier.weight(1f)) {
                        Text(if (listening) "STOP LISTENING" else "🎙 SPEAK")
                    }
                    OutlinedButton(onClick = { transcript = ""; reply = ""; status = "Ready" }) { Text("CLEAR") }
                }
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("AI SALES RESPONSE", style = MaterialTheme.typography.labelLarge)
                Text(reply)
                Button(onClick = {
                    if (reply.isNotBlank()) {
                        tts?.language = if (language == "en") Locale("en", "IN") else Locale("hi", "IN")
                        tts?.speak(reply, TextToSpeech.QUEUE_FLUSH, null, "keydhan-repeat-reply")
                    }
                }, enabled = ttsReady && reply.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("🔊 SPEAK RESPONSE AGAIN") }
            }
        }
        Text("Status: $status", style = MaterialTheme.typography.bodySmall)
        Text("Speed note: speech recognition uses the phone's available speech service. Offline recognition works only if the required language pack is installed. The current sales reply engine is lightweight keyword logic, not the slow Qwen model.", style = MaterialTheme.typography.bodySmall)
    }
}
