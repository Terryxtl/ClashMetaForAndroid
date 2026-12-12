package com.github.kr328.clash.log

import com.github.kr328.clash.core.model.LogMessage
import java.io.File
import java.io.FileReader
import java.io.Writer
import java.util.Date

internal fun Writer.appendMessage(message: LogMessage) {
    appendLine("%d:%s:%s".format(message.time.time, message.level.name, message.message))
}

internal fun File.readLogMessages(): List<LogMessage> = FileReader(this).useLines { lines ->
    var lastTime = Date(0)
    lines.map { it.trim() }.filterNot { it.startsWith("#") }.map { line ->
        val parts = line.split(":", limit = 3)
        val timestamp = parts[0].toLongOrNull()
        if (timestamp == null) {
            LogMessage(LogMessage.Level.Warning, line, lastTime)
        } else {
            lastTime = Date(timestamp)
            LogMessage(LogMessage.Level.valueOf(parts[1]), parts[2], lastTime)
        }
    }.toList()
}
