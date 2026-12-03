package com.keydhan.callingagent

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import java.util.concurrent.Executor

@Composable
fun KeyDhanSystemLock(onUnlocked: () -> Unit) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    var message by remember { mutableStateOf("Unlock KeyDhan using your phone's screen lock.") }
    var launched by remember { mutableStateOf(false) }
    val authenticators = BiometricManager.Authenticators.BIOMETRIC_WEAK or
        BiometricManager.Authenticators.DEVICE_CREDENTIAL
    val manager = remember(context) { BiometricManager.from(context) }
    val executor = remember(activity) { Executor { command -> activity?.runOnUiThread(command) } }
    val prompt = remember(activity, executor) {
        activity?.let {
            BiometricPrompt(it, executor, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onUnlocked()
                }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    message = when (errorCode) {
                        BiometricPrompt.ERROR_USER_CANCELED,
                        BiometricPrompt.ERROR_CANCELED -> "Authentication cancelled. Tap Unlock to try again."
                        else -> errString.toString()
                    }
                }
                override fun onAuthenticationFailed() {
                    message = "Authentication not recognised. Try your phone PIN, pattern or password."
                }
            })
        }
    }
    fun authenticate() {
        if (activity == null || prompt == null) {
            message = "System authentication is unavailable on this device."
            return
        }
        when (manager.canAuthenticate(authenticators)) {
            BiometricManager.BIOMETRIC_SUCCESS -> {
                message = "Use the same PIN, pattern or password as your phone lock."
                prompt.authenticate(
                    BiometricPrompt.PromptInfo.Builder()
                        .setTitle("Unlock KeyDhan")
                        .setSubtitle("Verify with your phone screen lock")
                        .setAllowedAuthenticators(authenticators)
                        .build()
                )
            }
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED ->
                message = "Please set a screen lock (PIN, pattern or password) in Android Settings first."
            else -> message = "Phone system lock is unavailable. Please check Android security settings."
        }
    }
    LaunchedEffect(Unit) {
        if (!launched) {
            launched = true
            authenticate()
        }
    }
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text("KeyDhan™", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
        Text("Phone Screen Lock", style = MaterialTheme.typography.titleLarge)
        Text(message, modifier = Modifier.padding(vertical = 12.dp))
        Button(onClick = { authenticate() }, modifier = Modifier.fillMaxWidth()) {
            Text("UNLOCK WITH PHONE LOCK")
        }
    }
}
