@file:Suppress("BlockingMethodInNonBlockingContext")

package com.github.kr328.clash.remote

import android.content.Context
import android.net.Uri
import com.github.kr328.clash.common.constants.Authorities
import com.github.kr328.clash.design.model.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException
import android.provider.DocumentsContract as DC

class FilesClient(private val context: Context) {
    suspend fun list(parentDocumentId: String): List<File> = withContext(Dispatchers.IO) {
        val uri = DC.buildChildDocumentsUri(Authorities.FILES_PROVIDER, parentDocumentId)

        context.contentResolver.query(uri, FilesProjection, null, null, null)?.use { cursor ->
            val idIndex = cursor.getColumnIndex(DC.Document.COLUMN_DOCUMENT_ID)
            val nameIndex = cursor.getColumnIndex(DC.Document.COLUMN_DISPLAY_NAME)
            val sizeIndex = cursor.getColumnIndex(DC.Document.COLUMN_SIZE)
            val lastModified = cursor.getColumnIndex(DC.Document.COLUMN_LAST_MODIFIED)
            val mimeTypeIndex = cursor.getColumnIndex(DC.Document.COLUMN_MIME_TYPE)

            cursor.moveToFirst()

            List(cursor.count) {
                File(
                    id = cursor.getString(idIndex),
                    name = cursor.getString(nameIndex),
                    size = cursor.getLong(sizeIndex),
                    lastModified = cursor.getLong(lastModified),
                    isDirectory = cursor.getString(mimeTypeIndex) == DC.Document.MIME_TYPE_DIR,
                ).also {
                    cursor.moveToNext()
                }
            }.sortedWith(compareBy({ !it.isDirectory }, { it.name }))
        } ?: emptyList()
    }

    suspend fun renameDocument(documentId: String, name: String) = withContext(Dispatchers.IO) {
        val uri = buildDocumentUri(documentId)

        DC.renameDocument(context.contentResolver, uri, name)
    }

    suspend fun deleteDocument(documentId: String) = withContext(Dispatchers.IO) {
        val uri = buildDocumentUri(documentId)

        DC.deleteDocument(context.contentResolver, uri)
    }

    suspend fun copyDocument(source: Uri, target: Uri) = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        (resolver.openInputStream(source) ?: throw FileNotFoundException("$source not found")).use { input ->
            (resolver.openOutputStream(target, "rwt") ?: throw FileNotFoundException("$target not found")).use { output ->
                input.copyTo(output)
            }
        }
    }

    fun buildDocumentUri(documentId: String): Uri {
        return DC.buildDocumentUri(Authorities.FILES_PROVIDER, documentId)
    }

    companion object {
        private val FilesProjection = arrayOf(
            DC.Document.COLUMN_DOCUMENT_ID,
            DC.Document.COLUMN_DISPLAY_NAME,
            DC.Document.COLUMN_SIZE,
            DC.Document.COLUMN_LAST_MODIFIED,
            DC.Document.COLUMN_MIME_TYPE,
        )
    }
}