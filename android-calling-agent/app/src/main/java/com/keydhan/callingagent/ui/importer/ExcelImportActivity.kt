package com.keydhan.callingagent.ui.importer

import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.keydhan.callingagent.data.ExcelImportResult
import com.keydhan.callingagent.data.importer.ExcelImportContract
import com.keydhan.callingagent.data.importer.ExcelImportUiState
import com.keydhan.callingagent.data.importer.ExcelImportViewModel
import com.keydhan.callingagent.data.importer.ExcelImportViewModelFactory
import kotlinx.coroutines.launch

/**
 * Screen for selecting and importing an Excel customer list.
 *
 * Registering OpenDocument grants temporary read access to the selected file.
 * The selected stream is handed to the ViewModel, which closes it after import.
 */
class ExcelImportActivity : AppCompatActivity() {

    private lateinit var viewModel: ExcelImportViewModel
    private lateinit var statusText: TextView
    private lateinit var importButton: Button

    private val filePicker = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) {
            statusText.text = "No file selected."
            return@registerForActivityResult
        }

        val input = runCatching {
            ExcelImportContract.openInputStream(contentResolver, uri)
        }.getOrNull()

        if (input == null) {
            statusText.text = "Could not open the selected file."
        } else {
            viewModel.import(input)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        viewModel = ViewModelProvider(
            this,
            ExcelImportViewModelFactory(applicationContext)
        )[ExcelImportViewModel::class.java]

        setContentView(createContent())
        observeImportState()
    }

    private fun createContent(): LinearLayout {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.TOP
            setPadding(dp(20), dp(28), dp(20), dp(20))
            setBackgroundColor(android.graphics.Color.rgb(245, 247, 250))
        }

        val title = TextView(this).apply {
            text = "Import Customer Excel"
            textSize = 23f
            setTextColor(android.graphics.Color.rgb(13, 27, 52))
        }
        root.addView(title, matchWidthWrap())

        val help = TextView(this).apply {
            text = "Choose an .xlsx or .xls file. Your customer records will be saved on this device."
            textSize = 14f
            setTextColor(android.graphics.Color.rgb(104, 115, 130))
            setPadding(0, dp(12), 0, dp(20))
        }
        root.addView(help, matchWidthWrap())

        importButton = Button(this).apply {
            text = "Choose Excel File"
            isAllCaps = false
            setOnClickListener {
                filePicker.launch(ExcelImportContract.MIME_TYPES)
            }
        }
        root.addView(
            importButton,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(52)
            )
        )

        statusText = TextView(this).apply {
            text = "No file imported yet."
            textSize = 14f
            setTextColor(android.graphics.Color.rgb(13, 27, 52))
            setPadding(0, dp(22), 0, 0)
        }
        root.addView(statusText, matchWidthWrap())

        return root
    }

    private fun observeImportState() {
        lifecycleScope.launch {
            viewModel.state.collect { state ->
                when (state) {
                    ExcelImportUiState.Idle -> {
                        importButton.isEnabled = true
                        importButton.text = "Choose Excel File"
                    }
                    ExcelImportUiState.Importing -> {
                        importButton.isEnabled = false
                        importButton.text = "Importing..."
                        statusText.text = "Reading Excel and saving customers..."
                    }
                    is ExcelImportUiState.Completed -> {
                        importButton.isEnabled = true
                        importButton.text = "Choose Another File"
                        statusText.text = formatResult(state.result)
                    }
                    is ExcelImportUiState.Failed -> {
                        importButton.isEnabled = true
                        importButton.text = "Try Again"
                        statusText.text = "Import failed: ${state.message}"
                    }
                }
            }
        }
    }

    private fun formatResult(result: ExcelImportResult): String = buildString {
        appendLine("Import completed")
        appendLine("Rows read: ${result.totalRowsRead}")
        appendLine("Imported: ${result.importedCount}")
        appendLine("Skipped: ${result.skippedCount}")
        if (result.errors.isNotEmpty()) {
            appendLine()
            appendLine("Issues:")
            result.errors.take(20).forEach { error ->
                appendLine("Row ${error.rowNumber}: ${error.message}")
            }
            if (result.errors.size > 20) {
                appendLine("And ${result.errors.size - 20} more issue(s).")
            }
        }
    }

    private fun matchWidthWrap() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT
    )

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}
