package com.github.kr328.clash.design.compose.screen.profiles

import android.content.Context
import androidx.compose.runtime.Immutable
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.model.ProfileProvider
import com.github.kr328.clash.design.util.elapsedIntervalString
import com.github.kr328.clash.design.util.format
import com.github.kr328.clash.service.model.Profile
import java.util.Date
import java.util.UUID

/**
 * 不可变配置卡片展示快照：剥离 [Profile.download] 可变字段，保障 120Hz LazyColumn 稳定跳过重组。
 */
@Immutable
data class ProfileCardUiModel(
    val uuid: UUID,
    val name: String,
    val type: Profile.Type,
    val source: String,
    val active: Boolean,
    val upload: Long,
    val download: Long,
    val total: Long,
    val expire: Long,
    val updatedAt: Long,
    val imported: Boolean,
    val pending: Boolean,
) {
    val usedBytes: Long
        get() = (upload + download).coerceAtLeast(0L)

    val hasTotal: Boolean
        get() = total > 1L

    val hasUsed: Boolean
        get() = usedBytes > 1L

    val hasExpire: Boolean
        get() = expire > 0L

    val hasSubscriptionInfo: Boolean
        get() = hasTotal || hasUsed || hasExpire

    val canUpdate: Boolean
        get() = imported && type != Profile.Type.File

    val canDuplicate: Boolean
        get() = imported

    val canShareQrCode: Boolean
        get() = imported && type == Profile.Type.Url && source.isNotEmpty()
}

/**
 * 配置文件列表页完整不可变 UI 状态。
 */
@Immutable
data class ProfilesUiState(
    val embeddedInMain: Boolean = false,
    val profiles: List<ProfileCardUiModel> = emptyList(),
    val updatable: Boolean = false,
    val allUpdating: Boolean = false,
    val currentTimeMillis: Long = System.currentTimeMillis(),
    val scrollToTopToken: Int = 0,
)

/**
 * 配置文件列表页用户交互回调集合。
 */
@Immutable
data class ProfilesScreenActions(
    val onBackClick: () -> Unit = {},
    val onUpdateAllClick: () -> Unit = {},
    val onCreateClick: () -> Unit = {},
    val onOpenCreateMenu: () -> Unit = {},
    val onCreateFromFile: () -> Unit = {},
    val onCreateFromUrl: () -> Unit = {},
    val onCreateFromQr: () -> Unit = {},
    val onImportFromClipboard: () -> Unit = {},
    val onSelectExternalProvider: (ProfileProvider.External) -> Unit = {},
    val onExternalProviderLongClick: (ProfileProvider.External) -> Unit = {},
    val onProfileClick: (ProfileCardUiModel) -> Unit = {},
    val onUpdateProfile: (ProfileCardUiModel) -> Unit = {},
    val onEditProfile: (ProfileCardUiModel) -> Unit = {},
    val onDuplicateProfile: (ProfileCardUiModel) -> Unit = {},
    val onShareQrCode: (ProfileCardUiModel) -> Unit = {},
    val onDeleteProfile: (ProfileCardUiModel) -> Unit = {},
)

/**
 * 将服务层 [Profile] 转为 Compose 稳定快照模型。
 */
fun Profile.toCardUiModel(): ProfileCardUiModel {
    return ProfileCardUiModel(
        uuid = uuid,
        name = name,
        type = type,
        source = source,
        active = active,
        upload = upload,
        download = download,
        total = total,
        expire = expire,
        updatedAt = updatedAt,
        imported = imported,
        pending = pending,
    )
}

/**
 * 返回配置类型的本地化友好名称（如“URL 订阅”/“本地文件”/“外部配置”）。
 */
internal fun formatProfileTypeLabel(context: Context, type: Profile.Type): String {
    return when (type) {
        Profile.Type.Url -> context.getString(R.string.profile_type_url_subscription)
        Profile.Type.File -> context.getString(R.string.profile_type_local_file)
        Profile.Type.External -> context.getString(R.string.profile_type_external)
    }
}

/**
 * 组合配置类型与距上次更新的相对时间（1:1 对齐原 `ProfileAdapter.formatSubtitle`）。
 */
internal fun formatProfileSubtitle(
    context: Context,
    profile: ProfileCardUiModel,
    currentTimeMillis: Long,
): String {
    val typeLabel = formatProfileTypeLabel(context, profile.type)
    if (profile.pending) {
        return context.getString(R.string.format_type_unsaved, typeLabel)
    }
    if (profile.updatedAt <= 0L) {
        return typeLabel
    }

    val diff = (currentTimeMillis - profile.updatedAt).coerceAtLeast(0L)
    val updatedText = if (diff < 60_000L) {
        context.getString(R.string.profile_updated_recently)
    } else {
        context.getString(
            R.string.profile_format_updated_ago,
            diff.elapsedIntervalString(context),
        )
    }
    return "$typeLabel · $updatedText"
}

/**
 * 构造底部操作面板副标题（1:1 对齐原 `ProfilesDesign.showMenu`）。
 */
internal fun formatProfileSheetSubtitle(
    context: Context,
    profile: ProfileCardUiModel,
): String {
    val typeLabel = formatProfileTypeLabel(context, profile.type)
    return when {
        profile.pending -> context.getString(R.string.format_type_unsaved, typeLabel)
        profile.active -> "$typeLabel · ${context.getString(R.string.profile_active_badge)}"
        else -> typeLabel
    }
}

/**
 * 格式化订阅到期日期（兼容秒级与毫秒级时间戳）。
 */
internal fun formatProfileExpireDate(context: Context, expire: Long): String {
    val expireMillis = if (expire < 10_000_000_000L) {
        expire * 1000L
    } else {
        expire
    }
    val dateText = Date(expireMillis).format(context, includeDate = true, includeTime = false)
    return context.getString(R.string.profile_expire_date, dateText)
}
