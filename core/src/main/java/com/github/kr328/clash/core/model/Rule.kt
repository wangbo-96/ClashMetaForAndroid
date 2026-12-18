package com.github.kr328.clash.core.model

import android.os.Parcel
import android.os.Parcelable
import com.github.kr328.clash.common.util.createListFromParcelSlice
import com.github.kr328.clash.common.util.writeToParcelSlice
import com.github.kr328.clash.core.util.Parcelizer
import kotlinx.serialization.Serializable

/**
 * 单条分流规则及其运行时命中统计与禁用状态。
 */
@Serializable
data class RuleItem(
    val index: Int = 0,
    val type: String = "",
    val payload: String = "",
    val proxy: String = "",
    val size: Int = -1,
    val hitCount: Long = 0L,
    val missCount: Long = 0L,
    val hitAt: Long = 0L,
    val disabled: Boolean = false,
) : Parcelable {
    override fun describeContents(): Int = 0

    override fun writeToParcel(dest: Parcel, flags: Int) {
        Parcelizer.encodeToParcel(serializer(), dest, this)
    }

    companion object CREATOR : Parcelable.Creator<RuleItem> {
        override fun createFromParcel(parcel: Parcel): RuleItem {
            return Parcelizer.decodeFromParcel(serializer(), parcel)
        }

        override fun newArray(size: Int): Array<RuleItem?> {
            return arrayOfNulls(size)
        }
    }
}

/**
 * 分流规则集合；规则条目通过 Binder 分片传输，支持数万条规则跨进程安全读取。
 */
@Serializable
data class RuleList(
    val rules: List<RuleItem> = emptyList(),
) : Parcelable {
    override fun describeContents(): Int = 0

    override fun writeToParcel(dest: Parcel, flags: Int) {
        rules.writeToParcelSlice(dest, flags)
    }

    companion object CREATOR : Parcelable.Creator<RuleList> {
        private const val PARCEL_SLICE_CHUNK = 200

        override fun createFromParcel(parcel: Parcel): RuleList {
            val rules = RuleItem.createListFromParcelSlice(parcel, 0, PARCEL_SLICE_CHUNK)
            return RuleList(rules = rules)
        }

        override fun newArray(size: Int): Array<RuleList?> {
            return arrayOfNulls(size)
        }
    }
}
