package com.github.kr328.clash.service.document

import android.content.Context
import android.provider.DocumentsContract.Document as D
import com.github.kr328.clash.service.R
import com.github.kr328.clash.service.data.ImportedDao
import com.github.kr328.clash.service.data.Pending
import com.github.kr328.clash.service.data.PendingDao
import com.github.kr328.clash.service.model.Profile
import com.github.kr328.clash.service.util.importedDir
import com.github.kr328.clash.service.util.pendingDir
import java.io.FileNotFoundException
import java.util.*

class Picker(private val context: Context) {
    suspend fun list(path: Path): List<Document> {
        if (path.uuid == null) {
            return ImportedDao().queryAllUUIDs().map {
                pick(path.copy(uuid = it), false)
            }
        }

        if (path.scope == null) {
            return Path.Scope.entries.map {
                pick(path.copy(scope = it), false)
            }
        }

        val children = pick(path, false).file?.list() ?: return emptyList()
        return children.map {
            pick(path.copy(relative = path.relative.orEmpty() + it), false)
        }
    }

    suspend fun pick(path: Path, writable: Boolean): Document {
        if (path.uuid == null)
            return Document("", context.getString(R.string.clash_meta_for_android))

        if (writable)
            cloneToPending(path.uuid)

        val imported = ImportedDao().queryByUUID(path.uuid)
        val pending = PendingDao().queryByUUID(path.uuid)

        if (path.scope == null) {
            if (writable)
                throw IllegalArgumentException("invalid open mode")

            val name = pending?.name ?: imported?.name ?: throw FileNotFoundException("profile not found")
            return Document(path.uuid.toString(), name)
        }

        if (path.relative != null && path.scope != Path.Scope.Providers)
            throw FileNotFoundException("invalid path")

        val dir = when {
            pending != null -> context.pendingDir.resolve(pending.uuid.toString())
            imported != null -> context.importedDir.resolve(imported.uuid.toString())
            else -> throw FileNotFoundException("profile not found")
        }
        val file = dir.resolve(path.scope.id)

        if (path.relative != null) {
            val child = file.resolve(path.relative.joinToString("/"))
            return Document(child.name, child.name, child, D.FLAG_SUPPORTS_WRITE or D.FLAG_SUPPORTS_DELETE)
        }

        if (path.scope == Path.Scope.Providers)
            return Document(path.scope.id, context.getString(R.string.provider_files), file)

        val type = pending?.type ?: imported?.type ?: throw FileNotFoundException("profile not found")
        if (writable && type != Profile.Type.File)
            throw IllegalArgumentException("invalid open mode")

        return Document(
            path.scope.id, context.getString(R.string.configuration_yaml), file,
            flags = if (type == Profile.Type.Url) 0 else D.FLAG_SUPPORTS_WRITE
        )
    }

    private suspend fun cloneToPending(uuid: UUID) {
        if (PendingDao().queryByUUID(uuid) != null)
            return

        val imported =
            ImportedDao().queryByUUID(uuid) ?: throw FileNotFoundException("profile not found")

        PendingDao().insert(
            Pending(
                imported.uuid,
                imported.name,
                imported.type,
                imported.source,
                imported.interval,
                0,0,0,0,
                ageSecretKey = imported.ageSecretKey
            )
        )

        val source = context.importedDir.resolve(uuid.toString())
        val target = context.pendingDir.resolve(uuid.toString())

        target.deleteRecursively()
        source.copyRecursively(target)
    }
}