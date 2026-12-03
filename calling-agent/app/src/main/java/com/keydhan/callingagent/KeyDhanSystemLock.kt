package com.keydhan.callingagent

import android.app.KeyguardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
fun KeyDhanSystemLock(onUnlocked: () -> Unit) {
    val context = LocalContext.current
    val keyguard = remember(context) {
        context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
    }
    var message by remember { mutableStateOf("Unlock KeyDhan with your phone's screen lock.") }
    var launched by remember { mutableStateOf(false) }

    val credentialLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            onUnlocked()
        } else {
            message = "Unlock was cancelled. Tap the button to try again."
        }
    }

    fun launchSystemLock() {
        if (!keyguard.isKeyguardSecure) {
            message = "No phone lock is set. Please set a PIN, pattern or password in Android Settings."
            return
        }
        val intent = keyguard.createConfirmDeviceCredentialIntent(
            "Unlock KeyDhan",
            "Verify using the same PIN, pattern or password as your phone"
        )
        if (intent == null) {
            message = "Android could not open the system lock screen. Please try again."
        } else {
            credentialLauncher.launch(intent)
        }
    }

    LaunchedEffect(Unit) {
        if (!launched) {
            launched = true
            launchSystemLock()
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text("KeyDhan™", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
        Text("Phone Screen Lock", style = MaterialTheme.typography.titleLarge)
        Text(message, modifier = Modifier.padding(vertical = 12.dp))
        Button(onClick = { launchSystemLock() }, modifier = Modifier.fillMaxWidth()) {
            Text("UNLOCK WITH PHONE LOCK")
        }
    }
}
