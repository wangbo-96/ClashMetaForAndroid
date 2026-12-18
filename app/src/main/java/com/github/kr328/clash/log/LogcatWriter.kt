package com.github.kr328.clash.log

import android.content.Context
import com.github.kr328.clash.common.util.redactSensitiveText
import com.github.kr328.clash.core.model.LogMessage
import com.github.kr328.clash.design.model.LogFile
import com.github.kr328.clash.util.logsDir
import java.io.BufferedWriter
import java.io.FileWriter

class LogcatWriter(context: Context) : AutoCloseable {
    private val file = LogFile.generate()
    private val writer = BufferedWriter(FileWriter(context.logsDir.resolve(file.fileName)))

    override fun close() {
        writer.close()
    }

    fun appendMessage(message: LogMessage, alreadyRedacted: Boolean = false) {
        // 默认在落盘前执行脱敏，确保直接调用方安全；上游已完成脱敏时跳过重复正则扫描
        val sanitizedMessage = if (alreadyRedacted) {
            message.message
        } else {
            redactSensitiveText(message.message)
        }
        writer.appendLine(FORMAT.format(message.time.time, message.level.name, sanitizedMessage))
    }

    companion object {
        private const val FORMAT = "%d:%s:%s"
    }
}