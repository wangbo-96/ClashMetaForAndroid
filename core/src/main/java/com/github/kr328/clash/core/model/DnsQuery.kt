package com.github.kr328.clash.core.model

import android.os.Parcel
import android.os.Parcelable
import com.github.kr328.clash.core.util.Parcelizer
import kotlinx.serialization.Serializable

/**
 * 单条 DNS 解析应答记录。
 */
@Serializable
data class DnsAnswer(
    val name: String = "",
    val type: String = "",
    val ttl: Int = 0,
    val data: String = "",
) : Parcelable {
    override fun describeContents(): Int = 0

    override fun writeToParcel(dest: Parcel, flags: Int) {
        Parcelizer.encodeToParcel(serializer(), dest, this)
    }

    companion object CREATOR : Parcelable.Creator<DnsAnswer> {
        override fun createFromParcel(parcel: Parcel): DnsAnswer {
            return Parcelizer.decodeFromParcel(serializer(), parcel)
        }

        override fun newArray(size: Int): Array<DnsAnswer?> {
            return arrayOfNulls(size)
        }
    }
}

/**
 * 内置 DNS 查询诊断结果。
 */
@Serializable
data class DnsQueryResult(
    val name: String = "",
    val queryType: String = "A",
    val status: Int = -1,
    val elapsedMs: Long = 0L,
    val answers: List<DnsAnswer> = emptyList(),
    val error: String? = null,
) : Parcelable {
    override fun describeContents(): Int = 0

    override fun writeToParcel(dest: Parcel, flags: Int) {
        Parcelizer.encodeToParcel(serializer(), dest, this)
    }

    companion object CREATOR : Parcelable.Creator<DnsQueryResult> {
        override fun createFromParcel(parcel: Parcel): DnsQueryResult {
            return Parcelizer.decodeFromParcel(serializer(), parcel)
        }

        override fun newArray(size: Int): Array<DnsQueryResult?> {
            return arrayOfNulls(size)
        }
    }
}
