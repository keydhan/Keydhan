package com.keydhan.callingagent.data.importer

import android.content.ContentResolver
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContracts

/**
 * OpenDocument contract for selecting customer Excel files.
 *
 * Use with registerForActivityResult in an Activity or Fragment. The returned
 * URI can be passed to ContentResolver.openInputStream(uri) and then to
 * ExcelCustomerImporter.import(...).
 */
class ExcelImportContract : ActivityResultContracts.OpenDocument() {

    companion object {
        val MIME_TYPES = arrayOf(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "application/vnd.ms-excel"
        )

        fun openInputStream(
            contentResolver: ContentResolver,
            uri: Uri
        ) = contentResolver.openInputStream(uri)
    }
}
