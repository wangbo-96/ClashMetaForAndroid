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

    fun appendMessage(message: LogMessage) {
        // 落盘前对日志内容脱敏，避免订阅 token、私钥等明文写入本地文件
        val sanitizedMessage = redactSensitiveText(message.message)
        writer.appendLine(FORMAT.format(message.time.time, message.level.name, sanitizedMessage))
    }

    companion object {
        private const val FORMAT = "%d:%s:%s"
    }
}