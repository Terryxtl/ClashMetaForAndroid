package com.github.kr328.clash.service

import android.content.Context
import com.github.kr328.clash.core.Clash
import com.github.kr328.clash.core.bridge.ClashException
import com.github.kr328.clash.core.model.Rule
import com.github.kr328.clash.core.model.RuleList
import com.github.kr328.clash.core.model.RuleMatch
import com.github.kr328.clash.service.data.Database
import com.github.kr328.clash.service.data.ImportedDao
import com.github.kr328.clash.service.data.Pending
import com.github.kr328.clash.service.data.PendingDao
import com.github.kr328.clash.service.model.Profile
import com.github.kr328.clash.service.remote.IFetchObserver
import com.github.kr328.clash.service.remote.IProfileManager
import com.github.kr328.clash.service.store.ServiceStore
import com.github.kr328.clash.service.util.generateProfileUUID
import com.github.kr328.clash.service.util.importedDir
import com.github.kr328.clash.service.util.pendingDir
import com.github.kr328.clash.service.util.profileLastModified
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File
import java.io.FileNotFoundException
import java.util.*

class ProfileManager(private val context: Context) : IProfileManager,
    CoroutineScope by CoroutineScope(Dispatchers.IO) {
    private val store = ServiceStore(context)

    init {
        launch {
            Database.database //.init

            ProfileReceiver.rescheduleAll(context)
        }
    }

    override suspend fun create(type: Profile.Type, name: String, source: String, ageSecretKey: String?): UUID {
        val uuid = generateProfileUUID()
        val pending = Pending(
            uuid = uuid,
            name = name,
            type = type,
            source = source,
            interval = 0,
            upload = 0,
            total = 0,
            download = 0,
            expire = 0,
            ageSecretKey = ageSecretKey,
        )

        PendingDao().insert(pending)

        context.pendingDir.resolve(uuid.toString()).apply {
            deleteRecursively()
            mkdirs()

            @Suppress("BlockingMethodInNonBlockingContext")
            resolve("config.yaml").createNewFile()
            resolve("providers").mkdir()
        }

        return uuid
    }

    override suspend fun clone(uuid: UUID): UUID {
        val newUUID = generateProfileUUID()

        val imported = ImportedDao().queryByUUID(uuid)
            ?: throw FileNotFoundException("profile $uuid not found")

        val pending = Pending(
            uuid = newUUID,
            name = imported.name,
            type = Profile.Type.File,
            source = imported.source,
            interval = imported.interval,
            upload = imported.upload,
            total = imported.total,
            download = imported.download,
            expire = imported.expire,
            ageSecretKey = imported.ageSecretKey
        )

        cloneImportedFiles(uuid, newUUID)

        PendingDao().insert(pending)

        return newUUID
    }

    override suspend fun patch(uuid: UUID, name: String, source: String, interval: Long, ageSecretKey: String?) {
        val pending = PendingDao().queryByUUID(uuid)

        val type = pending?.type ?: run {
            val imported = ImportedDao().queryByUUID(uuid)
                ?: throw FileNotFoundException("profile $uuid not found")

            cloneImportedFiles(uuid)
            imported.type
        }

        val edited = Pending(
            uuid = uuid,
            name = name,
            type = type,
            source = source,
            interval = interval,
            upload = 0,
            total = 0,
            download = 0,
            expire = 0,
            createdAt = pending?.createdAt ?: System.currentTimeMillis(),
            ageSecretKey = ageSecretKey,
        )

        if (pending == null) PendingDao().insert(edited) else PendingDao().update(edited)
    }

    override suspend fun update(uuid: UUID) {
        ImportedDao().queryByUUID(uuid)?.let { ProfileReceiver.schedule(context, it) }
    }

    override suspend fun commit(uuid: UUID, callback: IFetchObserver?) {
        ProfileProcessor.apply(context, uuid, callback)

        ImportedDao().queryByUUID(uuid)?.let { ProfileReceiver.scheduleNext(context, it) }
    }

    override suspend fun release(uuid: UUID) {
        ProfileProcessor.release(context, uuid)
    }

    override suspend fun delete(uuid: UUID) {
        ImportedDao().queryByUUID(uuid)?.also {
            ProfileReceiver.cancelNext(context, it)
        }

        ProfileProcessor.delete(context, uuid)
    }

    override suspend fun queryAll(): List<Profile> {
        val uuids = withContext(Dispatchers.IO) {
            (ImportedDao().queryAllUUIDs() + PendingDao().queryAllUUIDs()).distinct()
        }

        return uuids.mapNotNull { queryByUUID(it) }
    }

    override suspend fun queryActive(): Profile? {
        val active = store.activeProfile ?: return null

        return if (ImportedDao().exists(active)) queryByUUID(active) else null
    }

    override suspend fun setActive(profile: Profile) {
        ProfileProcessor.active(context, profile.uuid)
    }

    override suspend fun queryRules(
        uuid: UUID,
        scope: Rule.Scope,
        name: String,
        effective: Boolean,
    ): RuleList? = withRuleSettings(uuid, effective) { dir, key, settings ->
        Clash.queryRules(dir, key, settings, scope, name)?.let(::RuleList)
    }

    override suspend fun matchRules(
        uuid: UUID,
        scope: Rule.Scope,
        name: String,
        effective: Boolean,
        target: String,
    ): RuleMatch? = withRuleSettings(uuid, effective) { dir, key, settings ->
        Clash.matchRules(dir, key, settings, scope, name, target)
    }

    private suspend fun <T> withRuleSettings(
        uuid: UUID,
        effective: Boolean,
        query: (File, String?, String?) -> T,
    ): T {
        val imported = ImportedDao().queryByUUID(uuid)
            ?: throw ClashException("profile $uuid not found")
        val dir = context.importedDir.resolve(uuid.toString())
        val secretKey = imported.ageSecretKey?.takeIf { it.isNotBlank() }

        return withContext(Dispatchers.IO) {
            query(dir, secretKey, ruleSettings(effective))
        }
    }

    /** The settings loading applies to rules, as RuleSettings of native/config. */
    private fun ruleSettings(effective: Boolean): String? {
        if (!effective)
            return null

        val landing = store.landingProxyJson()
        val bypassChina = store.bypassChinaNetwork
        val tailscale = store.tailscaleJson()

        if (landing == null && !bypassChina && tailscale == null)
            return null

        return buildJsonObject {
            if (landing != null)
                put("landing", Json.parseToJsonElement(landing))
            put("bypassChina", bypassChina)
            if (tailscale != null)
                put("tailscale", Json.parseToJsonElement(tailscale))
        }.toString()
    }

    override suspend fun queryByUUID(uuid: UUID): Profile? {
        val imported = ImportedDao().queryByUUID(uuid)
        val pending = PendingDao().queryByUUID(uuid)

        val active = store.activeProfile

        return Profile(
            uuid = uuid,
            name = pending?.name ?: imported?.name ?: return null,
            type = pending?.type ?: imported?.type ?: return null,
            source = pending?.source ?: imported?.source ?: return null,
            active = active != null && imported?.uuid == active,
            interval = pending?.interval ?: imported?.interval ?: return null,
            upload = pending?.upload ?: imported?.upload ?: return null,
            download = pending?.download ?: imported?.download ?: return null,
            total = pending?.total ?: imported?.total ?: return null,
            expire = pending?.expire ?: imported?.expire ?: return null,
            updatedAt = resolveUpdatedAt(uuid),
            imported = imported != null,
            pending = pending != null,
            ageSecretKey = if (pending != null) pending.ageSecretKey else imported?.ageSecretKey,
        )
    }

    private fun resolveUpdatedAt(uuid: UUID): Long {
        return context.pendingDir.resolve(uuid.toString()).profileLastModified
            ?: context.importedDir.resolve(uuid.toString()).profileLastModified
            ?: -1
    }

    private fun cloneImportedFiles(source: UUID, target: UUID = source) {
        val s = context.importedDir.resolve(source.toString())
        val t = context.pendingDir.resolve(target.toString())

        if (!s.exists())
            throw FileNotFoundException("profile $source not found")

        t.deleteRecursively()

        s.copyRecursively(t)
    }
}
