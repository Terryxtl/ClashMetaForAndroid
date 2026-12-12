package com.github.kr328.clash.service.document

import android.os.Build
import android.provider.DocumentsContract.Document as D
import java.io.File

internal val virtualFlag = if (Build.VERSION.SDK_INT >= 24) D.FLAG_VIRTUAL_DOCUMENT else 0

class Document(
    val id: String,
    val name: String,
    val file: File? = null,
    val flags: Int = virtualFlag,
) {
    val mimeType: String
        get() = if (file == null || file.isDirectory) D.MIME_TYPE_DIR else "text/plain"
    val size: Long
        get() = file?.length() ?: 0
    val updatedAt: Long
        get() = file?.lastModified() ?: 0
}
