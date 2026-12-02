package com.keydhan.callingagent.data.importer

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.keydhan.callingagent.data.local.DatabaseProvider

/**
 * Creates ExcelImportViewModel with the app's local customer repository.
 */
class ExcelImportViewModelFactory(
    context: Context
) : ViewModelProvider.Factory {

    private val applicationContext = context.applicationContext

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (!modelClass.isAssignableFrom(ExcelImportViewModel::class.java)) {
            throw IllegalArgumentException(
                "Unknown ViewModel class: ${modelClass.name}"
            )
        }

        val repository = DatabaseProvider
            .getInstance(applicationContext)
            .customerRepository

        val importer = ExcelCustomerImporter(repository)
        return ExcelImportViewModel(importer) as T
    }
}
