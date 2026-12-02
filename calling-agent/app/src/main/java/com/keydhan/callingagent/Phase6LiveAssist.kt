package com.keydhan.callingagent

import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject

class Phase6LiveAssist(private val workerBaseUrl: String) {
    fun suggestReply(customerStatement: String): Result<String> = runCatching {
        require(workerBaseUrl.startsWith("https://")) { "Use a secure HTTPS Worker URL" }
        val connection = (URL("${workerBaseUrl.trimEnd('/')}/api/assistant").openConnection() as HttpURLConnection)
        connection.requestMethod = "POST"
        connection.connectTimeout = 15000
        connection.readTimeout = 20000
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/json")
        connection.outputStream.use { it.write(JSONObject().put("message", customerStatement).toString().toByteArray()) }
        val body = (if (connection.responseCode in 200..299) connection.inputStream else connection.errorStream)
            .bufferedReader().use { it.readText() }
        check(connection.responseCode in 200..299) { "AI service error: ${connection.responseCode}" }
        JSONObject(body).optString("reply").ifBlank { body }
    }
}
