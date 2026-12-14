package com.github.kr328.clash.design

import android.app.Dialog
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asImageBitmap
import com.github.kr328.clash.design.compose.bridge.createComposeRoot
import com.github.kr328.clash.design.compose.bridge.navigateBack
import com.github.kr328.clash.design.compose.dialog.showLiquidCustomModal
import com.github.kr328.clash.design.compose.screen.profiles.ProfileCardUiModel
import com.github.kr328.clash.design.compose.screen.profiles.ProfileQrCodeModalContent
import com.github.kr328.clash.design.compose.screen.profiles.ProfilesScreen
import com.github.kr328.clash.design.compose.screen.profiles.ProfilesScreenActions
import com.github.kr328.clash.design.compose.screen.profiles.ProfilesUiState
import com.github.kr328.clash.design.compose.screen.profiles.toCardUiModel
import com.github.kr328.clash.design.store.UiStore
import com.github.kr328.clash.design.ui.ToastDuration
import com.github.kr328.clash.design.util.getPixels
import com.github.kr328.clash.service.model.Profile
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.WriterException
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * 配置文件列表界面设计（Jetpack Compose + iOS 26 液态玻璃）：
 * 支持独立 `ProfilesActivity` 与主壳内嵌两种模式，完整保留既有公共桥接 API。
 */
class ProfilesDesign(
    context: Context,
    val embeddedInMain: Boolean = false,
) : Design<ProfilesDesign.Request>(context) {
    sealed class Request {
        object UpdateAll : Request()
        object Create : Request()
        data class Active(val profile: Profile) : Request()
        data class Update(val profile: Profile) : Request()
        data class Edit(val profile: Profile) : Request()
        data class Duplicate(val profile: Profile) : Request()
        data class ShareQrCode(val profile: Profile) : Request()
        data class Delete(val profile: Profile) : Request()
    }

    private var profilesByUuid: Map<UUID, Profile> = emptyMap()

    private var uiState by mutableStateOf(
        ProfilesUiState(
            embeddedInMain = embeddedInMain,
            currentTimeMillis = System.currentTimeMillis(),
        )
    )

    private val screenActions = ProfilesScreenActions(
        onBackClick = { context.navigateBack() },
        onUpdateAllClick = { requestUpdateAll() },
        onCreateClick = { requestCreate() },
        onProfileClick = { item ->
            resolveProfile(item)?.let { requests.trySend(Request.Active(it)) }
        },
        onUpdateProfile = { item ->
            resolveProfile(item)?.let { requests.trySend(Request.Update(it)) }
        },
        onEditProfile = { item ->
            resolveProfile(item)?.let { requests.trySend(Request.Edit(it)) }
        },
        onDuplicateProfile = { item ->
            resolveProfile(item)?.let { requests.trySend(Request.Duplicate(it)) }
        },
        onShareQrCode = { item ->
            resolveProfile(item)?.let { requests.trySend(Request.ShareQrCode(it)) }
        },
        onDeleteProfile = { item ->
            resolveProfile(item)?.let { requests.trySend(Request.Delete(it)) }
        },
    )

    /**
     * 供 Phase 5 移除旧 XML 布局前保持 `design_profiles.xml` DataBinding 编译兼容。
     */
    val bottomClearance: Float = if (embeddedInMain) {
        context.getPixels(R.dimen.main_bottom_nav_clearance).toFloat()
    } else {
        0f
    }

    override val root: View = createComposeRoot(
        embeddedInMain = embeddedInMain,
        frostedForTextPage = false,
    ) { _, _ ->
        ProfilesScreen(
            state = uiState,
            actions = screenActions,
        )
    }

    suspend fun patchProfiles(profiles: List<Profile>) {
        val (models, byUuid, updatable) = withContext(Dispatchers.Default) {
            val mapped = profiles.map { it.toCardUiModel() }
            val lookup = profiles.associateBy { it.uuid }
            val anyUpdatable = profiles.any { it.imported && it.type != Profile.Type.File }
            Triple(mapped, lookup, anyUpdatable)
        }

        withContext(Dispatchers.Main.immediate) {
            profilesByUuid = byUuid
            uiState = uiState.copy(
                profiles = models,
                updatable = updatable,
                allUpdating = if (updatable) uiState.allUpdating else false,
                currentTimeMillis = System.currentTimeMillis(),
            )
        }
    }

    suspend fun requestSave(profile: Profile) {
        showLiquidToast(
            message = context.getString(R.string.active_unsaved_tips),
            duration = ToastDuration.Long,
            actionLabel = context.getString(R.string.edit),
            onAction = {
                requests.trySend(Request.Edit(profile))
            },
        )
    }

    fun updateElapsed() {
        uiState = uiState.copy(currentTimeMillis = System.currentTimeMillis())
    }

    /**
     * 刷新配置页外观材质（Compose 主题通过 `ClashLiquidTheme(uiStore)` 自动响应变更，保留方法兼容既有调用方）。
     */
    @Suppress("UNUSED_PARAMETER")
    fun refreshBackgroundStyle(uiStore: UiStore) = Unit

    /**
     * 将配置文件列表平滑滚动回顶部。
     */
    fun scrollToTop() {
        uiState = uiState.copy(scrollToTopToken = uiState.scrollToTopToken + 1)
    }

    fun requestUpdateAll() {
        if (uiState.allUpdating) return
        uiState = uiState.copy(allUpdating = true)
        requests.trySend(Request.UpdateAll)
    }

    fun finishUpdateAll() {
        uiState = uiState.copy(allUpdating = false)
    }

    fun requestCreate() {
        requests.trySend(Request.Create)
    }

    // 保留以下 5 个旧 `dialog_profiles_menu.xml` DataBinding 签名，确保 Phase 5 删除旧 XML 前零编译失败
    fun requestUpdate(dialog: Dialog, profile: Profile) {
        requests.trySend(Request.Update(profile))
        dialog.dismiss()
    }

    fun requestEdit(dialog: Dialog, profile: Profile) {
        requests.trySend(Request.Edit(profile))
        dialog.dismiss()
    }

    fun requestDuplicate(dialog: Dialog, profile: Profile) {
        requests.trySend(Request.Duplicate(profile))
        dialog.dismiss()
    }

    fun requestDelete(dialog: Dialog, profile: Profile) {
        requests.trySend(Request.Delete(profile))
        dialog.dismiss()
    }

    fun requestShareQrCode(dialog: Dialog, profile: Profile) {
        requests.trySend(Request.ShareQrCode(profile))
        dialog.dismiss()
    }

    suspend fun showProfileQrCode(profile: Profile) {
        if (profile.type != Profile.Type.Url || profile.source.isBlank()) return

        val bitmap = try {
            withContext(Dispatchers.Default) {
                val matrix = QRCodeWriter().encode(
                    profile.source,
                    BarcodeFormat.QR_CODE,
                    768,
                    768,
                    mapOf(EncodeHintType.CHARACTER_SET to "UTF-8"),
                )
                val pixels = IntArray(matrix.width * matrix.height) { index ->
                    if (matrix[index % matrix.width, index / matrix.width]) Color.BLACK else Color.WHITE
                }
                Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
            }
        } catch (_: WriterException) {
            showToast(R.string.qr_code_generation_failed, ToastDuration.Long)
            return
        }

        val imageBitmap = bitmap.asImageBitmap()
        context.showLiquidCustomModal(
            defaultResult = Unit,
            cancellable = true,
        ) { backdrop, finish ->
            ProfileQrCodeModalContent(
                profileName = profile.name,
                qrBitmap = imageBitmap,
                backdrop = backdrop,
                onClose = { finish(Unit) },
            )
        }
    }

    private fun resolveProfile(item: ProfileCardUiModel): Profile? {
        return profilesByUuid[item.uuid]
    }
}
