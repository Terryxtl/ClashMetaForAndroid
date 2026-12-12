package com.github.kr328.clash.service.document

import java.util.UUID

data class Path(
    val uuid: UUID?,
    val scope: Scope?,
    val relative: List<String>?
) {
    enum class Scope(val id: String) {
        Configuration("config.yaml"), Providers("providers")
    }

    override fun toString(): String {
        if (uuid == null) return "/"
        if (scope == null) return "/$uuid"

        val base = "/$uuid/${scope.id}"
        return if (relative == null) base else "$base/${relative.joinToString("/")}"
    }

    companion object {
        fun resolve(path: String): Path {
            val segments = path.split("/").filter { it.isNotBlank() && it != "." && it != ".." }
            val uuid = segments.firstOrNull()?.let(UUID::fromString)
            val scope = segments.getOrNull(1)?.let { id ->
                Scope.entries.firstOrNull { it.id == id }
                    ?: throw IllegalArgumentException("unknown scope $id")
            }
            return Path(uuid, scope, segments.drop(2).ifEmpty { null })
        }
    }
}
