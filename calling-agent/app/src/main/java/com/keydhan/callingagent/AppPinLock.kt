package com.keydhan.callingagent

import android.content.Context
import android.util.Base64
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import java.security.MessageDigest
import java.security.SecureRandom

@Composable
fun KeyDhanPinLock(onUnlocked: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("keydhan_app_security", Context.MODE_PRIVATE) }
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var hasPin by remember { mutableStateOf(prefs.contains("pin_hash") && prefs.contains("pin_salt")) }

    fun digest(value: String, salt: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest((salt + value).toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text("KeyDhan™", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
        Text(if (hasPin) "App Locked" else "Create App PIN", style = MaterialTheme.typography.titleLarge)
        Text(if (hasPin) "Enter your PIN to access your local CRM data." else "Set a 4–6 digit PIN. It will be required whenever the app starts.")
        OutlinedTextField(
            value = pin,
            onValueChange = { pin = it.filter(Char::isDigit).take(6); message = "" },
            label = { Text(if (hasPin) "Enter PIN" else "New 4–6 digit PIN") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            modifier = Modifier.fillMaxWidth()
        )
        if (!hasPin) {
            OutlinedTextField(
                value = confirmPin,
                onValueChange = { confirmPin = it.filter(Char::isDigit).take(6); message = "" },
                label = { Text("Confirm PIN") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (message.isNotBlank()) Text(message, color = MaterialTheme.colorScheme.error)
        Button(
            onClick = {
                if (!hasPin) {
                    if (pin.length !in 4..6) message = "PIN must contain 4 to 6 digits."
                    else if (pin != confirmPin) message = "PINs do not match."
                    else {
                        val saltBytes = ByteArray(16).also { SecureRandom().nextBytes(it) }
                        val salt = Base64.encodeToString(saltBytes, Base64.NO_WRAP)
                        prefs.edit().putString("pin_salt", salt).putString("pin_hash", digest(pin, salt)).apply()
                        hasPin = true
                        pin = ""; confirmPin = ""; message = "PIN created. Enter it to unlock."
                    }
                } else {
                    val salt = prefs.getString("pin_salt", "").orEmpty()
                    val expected = prefs.getString("pin_hash", "").orEmpty()
                    if (digest(pin, salt) == expected && expected.isNotBlank()) onUnlocked()
                    else { message = "Incorrect PIN. Try again."; pin = "" }
                }
            },
            enabled = if (hasPin) pin.length in 4..6 else pin.length in 4..6 && confirmPin.length in 4..6,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
        ) { Text(if (hasPin) "UNLOCK KEYDHAN" else "SAVE PIN") }
        Text("Your PIN is stored as a salted SHA-256 hash. Keep it safe; app data reset may remove it.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 16.dp))
    }
}
