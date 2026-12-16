package com.github.kr328.clash.core.model

import android.os.Parcel
import android.os.Parcelable
import com.github.kr328.clash.core.util.Parcelizer
import kotlinx.serialization.Serializable

/**
 * 单个流媒体 / AI 平台的解锁检测结果。
 * 同时用于 Go 内核 JSON 反序列化与 Service Binder 跨进程传输。
 */
@Serializable
data class UnlockItem(
    val id: String,
    val name: String,
    val status: Status = Status.Pending,
    val region: String? = null,
    val detail: String? = null,
    val checkTime: Long = 0L,
) : Parcelable {
    @Serializable
    enum class Status {
        Pending,
        Yes,
        OriginalsOnly,
        Soon,
        No,
        Failed,
    }

    override fun describeContents(): Int = 0

    override fun writeToParcel(dest: Parcel, flags: Int) {
        Parcelizer.encodeToParcel(serializer(), dest, this)
    }

    companion object CREATOR : Parcelable.Creator<UnlockItem> {
        const val ID_NETFLIX = "netflix"
        const val ID_YOUTUBE = "youtube"
        const val ID_DISNEY_PLUS = "disney_plus"
        const val ID_CHATGPT = "chatgpt"
        const val ID_GEMINI = "gemini"
        const val ID_CLAUDE = "claude"
        const val ID_TIKTOK = "tiktok"
        const val ID_SPOTIFY = "spotify"
        const val ID_BILIBILI_HK_MC_TW = "bilibili_hk_mc_tw"

        /**
         * 默认支持检测的 9 个平台清单（与 Go 内核保持一致顺序与标识）。
         */
        fun defaultItems(): List<UnlockItem> = listOf(
            UnlockItem(id = ID_NETFLIX, name = "Netflix"),
            UnlockItem(id = ID_YOUTUBE, name = "YouTube Premium"),
            UnlockItem(id = ID_DISNEY_PLUS, name = "Disney+"),
            UnlockItem(id = ID_CHATGPT, name = "ChatGPT"),
            UnlockItem(id = ID_GEMINI, name = "Gemini"),
            UnlockItem(id = ID_CLAUDE, name = "Claude"),
            UnlockItem(id = ID_TIKTOK, name = "TikTok"),
            UnlockItem(id = ID_SPOTIFY, name = "Spotify"),
            UnlockItem(id = ID_BILIBILI_HK_MC_TW, name = "Bilibili (HK/MO/TW)"),
        )

        override fun createFromParcel(parcel: Parcel): UnlockItem {
            return Parcelizer.decodeFromParcel(serializer(), parcel)
        }

        override fun newArray(size: Int): Array<UnlockItem?> {
            return arrayOfNulls(size)
        }
    }
}
