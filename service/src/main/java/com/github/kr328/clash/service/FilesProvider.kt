package com.github.kr328.clash.service

import android.database.Cursor
import android.database.MatrixCursor
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract.Root
import android.provider.DocumentsProvider
import com.github.kr328.clash.common.util.PatternFileName
import com.github.kr328.clash.service.document.*
import kotlinx.coroutines.runBlocking
import java.io.FileNotFoundException
import android.provider.DocumentsContract.Document as D

class FilesProvider : DocumentsProvider() {
    companion object {
        private const val DEFAULT_ROOT_ID = "0"

        private val DEFAULT_DOCUMENT_COLUMNS = arrayOf(
            D.COLUMN_DOCUMENT_ID,
            D.COLUMN_DISPLAY_NAME,
            D.COLUMN_MIME_TYPE,
            D.COLUMN_LAST_MODIFIED,
            D.COLUMN_SIZE,
            D.COLUMN_FLAGS
        )
        private val DEFAULT_ROOT_COLUMNS = arrayOf(
            Root.COLUMN_ROOT_ID,
            Root.COLUMN_FLAGS,
            Root.COLUMN_ICON,
            Root.COLUMN_TITLE,
            Root.COLUMN_SUMMARY,
            Root.COLUMN_DOCUMENT_ID
        )
    }

    private val picker: Picker by lazy {
        Picker(context!!)
    }

    override fun openDocument(
        documentId: String?,
        mode: String?,
        signal: CancellationSignal?
    ): ParcelFileDescriptor {
        val m = ParcelFileDescriptor.parseMode(mode)

        return runBlocking {
            val path = Path.resolve(documentId ?: "/")

            val file = picker.pick(path, mode?.contains("w", ignoreCase = true) ?: true).file
                ?: throw FileNotFoundException("invalid path $documentId")

            ParcelFileDescriptor.open(file, m)
        }
    }

    override fun deleteDocument(documentId: String?) {
        val documentPath = documentId ?: "/"

        runBlocking {
            val path = Path.resolve(documentPath)

            if (path.relative == null)
                throw IllegalArgumentException("invalid path $documentId")

            val file = picker.pick(path, true).file
                ?: throw FileNotFoundException("invalid path $documentId")

            file.deleteRecursively()
        }
    }

    override fun renameDocument(documentId: String?, displayName: String?): String {
        val name = displayName ?: ""

        if (!PatternFileName.matches(name))
            throw IllegalArgumentException("invalid name $displayName")

        return runBlocking {
            val path = Path.resolve(documentId ?: "/")

            if (path.relative == null)
                throw IllegalArgumentException("unable to rename $documentId")

            val document = picker.pick(path, true)

            val file = requireNotNull(document.file) { "unable to rename $document" }
            val parent = requireNotNull(file.parentFile) { "unable to rename $document" }

            file.renameTo(parent.resolve(name))

            path.copy(relative = path.relative.dropLast(1) + name).toString()
        }
    }

    override fun queryChildDocuments(
        parentDocumentId: String?,
        projection: Array<out String>?,
        sortOrder: String?
    ): Cursor = queryRows(projection) {
        val doc = parentDocumentId ?: "/"
        picker.list(Path.resolve(doc)).forEach {
            newRow().applyDocument(it).add(D.COLUMN_DOCUMENT_ID, "$doc/${it.id}")
        }
    }

    override fun queryDocument(documentId: String?, projection: Array<out String>?): Cursor =
        queryRows(projection) {
            val doc = documentId ?: "/"
            val document = picker.pick(Path.resolve(doc), false)
            newRow().applyDocument(document).add(D.COLUMN_DOCUMENT_ID, doc)
        }

    private fun queryRows(
        projection: Array<out String>?,
        fill: suspend MatrixCursor.() -> Unit
    ): Cursor = runBlocking {
        val columns = projection ?: DEFAULT_DOCUMENT_COLUMNS
        try {
            MatrixCursor(columns).apply { fill() }
        } catch (_: Exception) {
            MatrixCursor(columns)
        }
    }

    override fun onCreate(): Boolean {
        return true
    }

    override fun queryRoots(projection: Array<out String>?): Cursor {
        val flags = Root.FLAG_LOCAL_ONLY or Root.FLAG_SUPPORTS_IS_CHILD

        return MatrixCursor(projection ?: DEFAULT_ROOT_COLUMNS).apply {
            newRow().apply {
                add(Root.COLUMN_ROOT_ID, DEFAULT_ROOT_ID)
                add(Root.COLUMN_FLAGS, flags)
                add(Root.COLUMN_ICON, R.drawable.ic_logo_service)
                add(Root.COLUMN_TITLE, context!!.getString(R.string.clash_meta_for_android))
                add(Root.COLUMN_SUMMARY, context!!.getString(R.string.profiles_and_providers))
                add(Root.COLUMN_DOCUMENT_ID, "/")
                add(Root.COLUMN_MIME_TYPES, D.MIME_TYPE_DIR)
            }
        }
    }

    override fun isChildDocument(parentDocumentId: String?, documentId: String?): Boolean {
        if (parentDocumentId == null || documentId == null)
            return false

        return documentId.startsWith(parentDocumentId)
    }

    private fun MatrixCursor.RowBuilder.applyDocument(document: Document): MatrixCursor.RowBuilder {
        add(D.COLUMN_DISPLAY_NAME, document.name)
        add(D.COLUMN_MIME_TYPE, document.mimeType)
        add(D.COLUMN_LAST_MODIFIED, document.updatedAt)
        add(D.COLUMN_SIZE, document.size)
        add(D.COLUMN_FLAGS, document.flags)

        return this
    }
}
