package com.keydhan.callingagent.data.importer

import android.content.ContentResolver
import android.net.Uri

/**
 * Helpers for selecting and opening customer Excel files.
 *
 * Register ActivityResultContracts.OpenDocument() directly in an Activity
 * or Fragment, launch with MIME_TYPES, then pass the returned URI to
 * openInputStream() and ExcelCustomerImporter.import(...).
 */
object ExcelImportContract {

    val MIME_TYPES = arrayOf(
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "application/vnd.ms-excel"
    )

    fun openInputStream(
        contentResolver: ContentResolver,
        uri: Uri
    ) = contentResolver.openInputStream(uri)
}
