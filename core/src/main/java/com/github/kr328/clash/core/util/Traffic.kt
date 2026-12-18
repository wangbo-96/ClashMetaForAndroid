package com.github.kr328.clash.core.util

import com.github.kr328.clash.core.model.Traffic
import java.util.Locale

// 与 C 层 down_scale_traffic 保持一致的 100 倍定点数缩放基数
private const val TRAFFIC_SCALE = 100L
private const val KIB = 1024L
private const val MIB = 1024L * 1024L
private const val GIB = 1024L * 1024L * 1024L
private const val KIB_SCALED = KIB * TRAFFIC_SCALE
private const val MIB_SCALED = MIB * TRAFFIC_SCALE
private const val GIB_SCALED = GIB * TRAFFIC_SCALE

fun Traffic.trafficUpload(): String {
    return trafficString(scaleTraffic(this ushr 32))
}

fun Traffic.trafficDownload(): String {
    return trafficString(scaleTraffic(this and 0xFFFFFFFFL))
}

fun Traffic.trafficTotal(): String {
    val upload = scaleTraffic(this ushr 32)
    val download = scaleTraffic(this and 0xFFFFFFFFL)

    return trafficString(upload + download)
}

/**
 * 将统一按“字节数 * 100”表示的流量值格式化为易读文本（可用于累计流量和实时速率展示）。
 */
private fun trafficString(scaled: Long): String {
    return when {
        scaled >= GIB_SCALED -> {
            val data = scaled / GIB
            String.format(Locale.US, "%.2f GiB", data.toDouble() / TRAFFIC_SCALE)
        }
        scaled >= MIB_SCALED -> {
            val data = scaled / MIB
            String.format(Locale.US, "%.2f MiB", data.toDouble() / TRAFFIC_SCALE)
        }
        scaled >= KIB_SCALED -> {
            val data = scaled / KIB
            String.format(Locale.US, "%.2f KiB", data.toDouble() / TRAFFIC_SCALE)
        }
        else -> {
            "${scaled / TRAFFIC_SCALE} Bytes"
        }
    }
}

/**
 * 将 C 层 down_scale_traffic 编码的 32 位值统一还原为“字节数 * 100”的尺度，
 * 避免 Bytes 档位（<= 1024）与 KiB/MiB/GiB 档位在相加或边界判断时量纲不一致。
 */
private fun scaleTraffic(value: Long): Long {
    val type = (value ushr 30) and 0x3
    val data = value and 0x3FFFFFFF

    return when (type) {
        0L -> data * TRAFFIC_SCALE
        1L -> data * KIB
        2L -> data * MIB
        3L -> data * GIB
        else -> throw IllegalArgumentException("invalid value type")
    }
}