package com.keydhan.callingagent

import android.content.Context
import java.io.File

class LocalLlmRuntime(private val context: Context) {
    fun importModel(sourcePath: String): File {
        val source = File(sourcePath)
        require(source.exists() && source.isFile) { "Model file not found" }
        require(source.extension.equals("litertlm", true)) { "Select a compatible .litertlm model" }
        val target = File(context.filesDir, "models/${source.name}")
        target.parentFile?.mkdirs()
        source.copyTo(target, overwrite = true)
        return target
    }
    fun installedModels(): List<File> = File(context.filesDir, "models")
        .listFiles()?.filter { it.isFile && it.extension.equals("litertlm", true) }.orEmpty()
}
