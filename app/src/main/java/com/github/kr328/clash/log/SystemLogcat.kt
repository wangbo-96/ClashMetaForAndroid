package com.github.kr328.clash.log

import com.github.kr328.clash.common.util.redactSensitiveText

object SystemLogcat {
    private val command = arrayOf(
        "logcat",
        "-d",
        "-s",
        "Go",
        "DEBUG",
        "AndroidRuntime",
        "ClashMetaForAndroid",
        "LwIP",
    )

    fun dumpCrash(): String {
        return try {
            val process = Runtime.getRuntime().exec(command)

            val result = process.inputStream.use { stream ->
                stream.reader().readLines()
                    .filterNot { it.startsWith("------") }
                    .joinToString("\n")
            }

            process.waitFor()

            // 对系统崩溃日志脱敏，防止订阅链接参数或私钥随崩溃诊断泄露
            redactSensitiveText(result.trim())
        } catch (e: Exception) {
            ""
        }
    }
}
