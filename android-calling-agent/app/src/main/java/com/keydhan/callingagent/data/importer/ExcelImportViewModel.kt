package com.keydhan.callingagent.data.importer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.keydhan.callingagent.data.ExcelImportResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.InputStream

sealed interface ExcelImportUiState {
    data object Idle : ExcelImportUiState
    data object Importing : ExcelImportUiState
    data class Completed(val result: ExcelImportResult) : ExcelImportUiState
    data class Failed(val message: String) : ExcelImportUiState
}

/**
 * Coordinates spreadsheet import and exposes progress/result state to the UI.
 * The caller owns and closes the supplied InputStream.
 */
class ExcelImportViewModel(
    private val importer: ExcelCustomerImporter
) : ViewModel() {

    private val _state = MutableStateFlow<ExcelImportUiState>(ExcelImportUiState.Idle)
    val state: StateFlow<ExcelImportUiState> = _state.asStateFlow()

    fun import(inputStream: InputStream) {
        if (_state.value == ExcelImportUiState.Importing) return

        viewModelScope.launch {
            _state.value = ExcelImportUiState.Importing
            try {
                val result = importer.import(inputStream)
                _state.value = ExcelImportUiState.Completed(result)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                _state.value = ExcelImportUiState.Failed(
                    exception.message ?: "Excel import failed. Please check the file."
                )
            } finally {
                runCatching { inputStream.close() }
            }
        }
    }

    fun reset() {
        _state.value = ExcelImportUiState.Idle
    }
}
