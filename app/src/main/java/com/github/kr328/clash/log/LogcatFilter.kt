package com.github.kr328.clash.log

import android.content.Context
import com.github.kr328.clash.common.util.redactSensitiveText
import com.github.kr328.clash.core.model.LogMessage
import com.github.kr328.clash.design.util.format
import java.io.BufferedWriter
import java.io.Writer
import java.util.*

class LogcatFilter(output: Writer, private val context: Context) : BufferedWriter(output) {
    fun writeHeader(time: Date) {
        appendLine("# Capture on ${time.format(context)}")
    }

    fun writeMessage(message: LogMessage) {
        val time = message.time.format(context, includeDate = false)
        val level = message.level.name
        // 导出日志时再次脱敏，确保历史已保存日志文件导出后也不含敏感凭据
        val sanitizedMessage = redactSensitiveText(message.message)

        appendLine(FORMAT.format(time, level, sanitizedMessage))
    }

    companion object {
        private const val FORMAT = "%12s %7s: %s"
    }
}