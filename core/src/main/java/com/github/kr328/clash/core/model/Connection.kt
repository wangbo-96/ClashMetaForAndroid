package com.github.kr328.clash.core.model

import android.os.Parcel
import android.os.Parcelable
import com.github.kr328.clash.common.util.createListFromParcelSlice
import com.github.kr328.clash.common.util.writeToParcelSlice
import com.github.kr328.clash.core.util.Parcelizer
import kotlinx.serialization.Serializable

/**
 * 单条活跃连接的实时快照信息，同时用于 Go 内核 JSON 反序列化与跨进程 Parcelable 传输。
 */
@Serializable
data class ConnectionItem(
    val id: String = "",
    val upload: Long = 0L,
    val download: Long = 0L,
    val start: Long = 0L,
    val network: String = "",
    val type: String = "",
    val sourceIP: String = "",
    val sourcePort: String = "",
    val destinationIP: String = "",
    val destinationPort: String = "",
    val host: String = "",
    val sniffHost: String = "",
    val process: String = "",
    val uid: Int = 0,
    val rule: String = "",
    val rulePayload: String = "",
    val chains: List<String> = emptyList(),
) : Parcelable {
    override fun describeContents(): Int = 0

    override fun writeToParcel(dest: Parcel, flags: Int) {
        Parcelizer.encodeToParcel(serializer(), dest, this)
    }

    companion object CREATOR : Parcelable.Creator<ConnectionItem> {
        override fun createFromParcel(parcel: Parcel): ConnectionItem {
            return Parcelizer.decodeFromParcel(serializer(), parcel)
        }

        override fun newArray(size: Int): Array<ConnectionItem?> {
            return arrayOfNulls(size)
        }
    }
}

/**
 * 实时连接总览快照；连接列表通过 Binder 分片传输，避免活跃连接较多时触发 TransactionTooLargeException。
 */
@Serializable
data class ConnectionSnapshot(
    val downloadTotal: Long = 0L,
    val uploadTotal: Long = 0L,
    val memory: Long = 0L,
    val connections: List<ConnectionItem> = emptyList(),
) : Parcelable {
    override fun describeContents(): Int = 0

    override fun writeToParcel(dest: Parcel, flags: Int) {
        dest.writeLong(downloadTotal)
        dest.writeLong(uploadTotal)
        dest.writeLong(memory)
        connections.writeToParcelSlice(dest, flags)
    }

    companion object CREATOR : Parcelable.Creator<ConnectionSnapshot> {
        private const val PARCEL_SLICE_CHUNK = 100

        override fun createFromParcel(parcel: Parcel): ConnectionSnapshot {
            val downloadTotal = parcel.readLong()
            val uploadTotal = parcel.readLong()
            val memory = parcel.readLong()
            val connections = ConnectionItem.createListFromParcelSlice(parcel, 0, PARCEL_SLICE_CHUNK)
            return ConnectionSnapshot(
                downloadTotal = downloadTotal,
                uploadTotal = uploadTotal,
                memory = memory,
                connections = connections,
            )
        }

        override fun newArray(size: Int): Array<ConnectionSnapshot?> {
            return arrayOfNulls(size)
        }
    }
}
