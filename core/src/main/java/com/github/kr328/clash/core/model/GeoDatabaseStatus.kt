package com.github.kr328.clash.core.model

import android.os.Parcel
import android.os.Parcelable
import com.github.kr328.clash.core.util.Parcelizer
import kotlinx.serialization.Serializable

/**
 * 单个本地 Geo 数据库文件的状态信息。
 */
@Serializable
data class GeoDatabaseItem(
    val key: String,
    val fileName: String,
    val exists: Boolean,
    val sizeBytes: Long,
    val updatedAtMillis: Long,
) : Parcelable {
    override fun describeContents(): Int = 0

    override fun writeToParcel(dest: Parcel, flags: Int) {
        Parcelizer.encodeToParcel(serializer(), dest, this)
    }

    companion object CREATOR : Parcelable.Creator<GeoDatabaseItem> {
        const val KEY_GEOIP = "geoip"
        const val KEY_GEOSITE = "geosite"
        const val KEY_MMDB = "mmdb"
        const val KEY_ASN = "asn"

        override fun createFromParcel(parcel: Parcel): GeoDatabaseItem {
            return Parcelizer.decodeFromParcel(serializer(), parcel)
        }

        override fun newArray(size: Int): Array<GeoDatabaseItem?> {
            return arrayOfNulls(size)
        }
    }
}

/**
 * 本地 Geo 数据库状态集合（包含 geoip / geosite / mmdb / asn 四项）。
 */
@Serializable
data class GeoDatabaseStatus(
    val items: List<GeoDatabaseItem> = emptyList(),
) : Parcelable {
    override fun describeContents(): Int = 0

    override fun writeToParcel(dest: Parcel, flags: Int) {
        Parcelizer.encodeToParcel(serializer(), dest, this)
    }

    companion object CREATOR : Parcelable.Creator<GeoDatabaseStatus> {
        override fun createFromParcel(parcel: Parcel): GeoDatabaseStatus {
            return Parcelizer.decodeFromParcel(serializer(), parcel)
        }

        override fun newArray(size: Int): Array<GeoDatabaseStatus?> {
            return arrayOfNulls(size)
        }
    }
}
