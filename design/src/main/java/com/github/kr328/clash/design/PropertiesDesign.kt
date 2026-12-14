package com.github.kr328.clash.design

import android.content.Context
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.kr328.clash.core.model.FetchStatus
import com.github.kr328.clash.design.compose.bridge.createComposeRoot
import com.github.kr328.clash.design.compose.bridge.navigateBack
import com.github.kr328.clash.design.compose.dialog.AlertDialogAction
import com.github.kr328.clash.design.compose.dialog.showLiquidAlertDialog
import com.github.kr328.clash.design.compose.screen.properties.PropertiesScreen
import com.github.kr328.clash.design.dialog.ModelProgressBarConfigure
import com.github.kr328.clash.design.dialog.requestModelTextInput
import com.github.kr328.clash.design.dialog.withModelProgressBar
import com.github.kr328.clash.design.util.ValidatorAgeSecretKey
import com.github.kr328.clash.design.util.ValidatorAutoUpdateInterval
import com.github.kr328.clash.design.util.ValidatorHttpUrl
import com.github.kr328.clash.design.util.ValidatorNotBlank
import com.github.kr328.clash.service.model.Profile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

class PropertiesDesign(context: Context) : Design<PropertiesDesign.Request>(context) {
    sealed class Request {
        object Commit : Request()
        object BrowseFiles : Request()
    }

    private var profileState by mutableStateOf<Profile?>(null)
    private var processingState by mutableStateOf(false)

    override val root: View = createComposeRoot(frostedForTextPage = true) { _, _ ->
        PropertiesScreen(
            profile = profileState,
            processing = processingState,
            onBackClick = { context.navigateBack() },
            onCommitClick = this::requestCommit,
            onEditNameClick = this::inputName,
            onEditUrlClick = this::inputUrl,
            onEditAgeSecretKeyClick = this::inputAgeSecretKey,
            onEditIntervalClick = this::inputInterval,
            onBrowseFilesClick = this::requestBrowseFiles,
        )
    }

    /**
     * 当配置内容发生编辑或保存进度状态变化时回调，供 PropertiesActivity 实时同步预见式返回拦截开关。
     */
    var onBackGuardStateChanged: (() -> Unit)? = null

    var profile: Profile
        get() = profileState!!
        set(value) {
            profileState = value
            onBackGuardStateChanged?.invoke()
        }

    val progressing: Boolean
        get() = processingState

    suspend fun withProcessing(executeTask: suspend (suspend (FetchStatus) -> Unit) -> Unit) {
        try {
            withContext(Dispatchers.Main.immediate) {
                processingState = true
                onBackGuardStateChanged?.invoke()
            }

            context.withModelProgressBar {
                configure {
                    isIndeterminate = true
                    text = context.getString(R.string.initializing)
                }

                executeTask {
                    configure {
                        applyFrom(it)
                    }
                }
            }
        } finally {
            withContext(NonCancellable + Dispatchers.Main.immediate) {
                processingState = false
                onBackGuardStateChanged?.invoke()
            }
        }
    }

    suspend fun requestExitWithoutSaving(): Boolean {
        return context.showLiquidAlertDialog(
            title = context.getString(R.string.exit_without_save),
            message = context.getString(R.string.exit_without_save_warning),
            positiveText = context.getString(R.string.ok),
            negativeText = context.getString(R.string.cancel),
            cancelable = true,
        ) == AlertDialogAction.Positive
    }

    fun inputName() {
        val initial = profileState ?: return
        if (processingState) return

        launch(Dispatchers.Main) {
            val name = context.requestModelTextInput(
                initial = initial.name,
                title = context.getText(R.string.name),
                hint = context.getText(R.string.properties),
                error = context.getText(R.string.should_not_be_blank),
                validator = ValidatorNotBlank,
            )

            val latest = profileState ?: return@launch
            if (name != latest.name) {
                profile = latest.copy(name = name)
            }
        }
    }

    fun inputUrl() {
        val initial = profileState ?: return
        if (processingState || initial.type == Profile.Type.External || initial.type == Profile.Type.File) {
            return
        }

        launch(Dispatchers.Main) {
            val url = context.requestModelTextInput(
                initial = initial.source,
                title = context.getText(R.string.url),
                hint = context.getText(R.string.profile_url),
                error = context.getText(R.string.accept_http_content),
                validator = ValidatorHttpUrl,
            )

            val latest = profileState ?: return@launch
            if (url != latest.source) {
                profile = latest.copy(source = url)
            }
        }
    }

    fun inputAgeSecretKey() {
        val initial = profileState ?: return
        if (processingState) return

        launch(Dispatchers.Main) {
            val ageSecretKey = context.requestModelTextInput(
                initial = initial.ageSecretKey ?: "",
                title = context.getText(R.string.age_secret_key),
                hint = context.getText(R.string.age_secret_key_hint),
                error = context.getText(R.string.age_secret_key_error),
                validator = ValidatorAgeSecretKey,
            )

            val latest = profileState ?: return@launch
            val newKey = ageSecretKey.ifBlank { null }
            if (newKey != latest.ageSecretKey) {
                profile = latest.copy(ageSecretKey = newKey)
            }
        }
    }

    fun inputInterval() {
        val initial = profileState ?: return
        if (processingState || initial.type == Profile.Type.File) return

        launch(Dispatchers.Main) {
            var minutes = TimeUnit.MILLISECONDS.toMinutes(initial.interval)

            minutes = context.requestModelTextInput(
                initial = if (minutes == 0L) "" else minutes.toString(),
                title = context.getText(R.string.auto_update),
                hint = context.getText(R.string.auto_update_minutes),
                error = context.getText(R.string.at_least_15_minutes),
                validator = ValidatorAutoUpdateInterval,
            ).toLongOrNull() ?: 0

            val interval = TimeUnit.MINUTES.toMillis(minutes)

            val latest = profileState ?: return@launch
            if (interval != latest.interval) {
                profile = latest.copy(interval = interval)
            }
        }
    }

    fun requestCommit() {
        if (processingState) return
        requests.trySend(Request.Commit)
    }

    fun requestBrowseFiles() {
        if (processingState) return
        requests.trySend(Request.BrowseFiles)
    }

    private fun ModelProgressBarConfigure.applyFrom(status: FetchStatus) {
        when (status.action) {
            FetchStatus.Action.FetchConfiguration -> {
                text = context.getString(R.string.format_fetching_configuration, status.args[0])
                isIndeterminate = true
            }

            FetchStatus.Action.FetchProviders -> {
                text = context.getString(R.string.format_fetching_provider, status.args[0])
                isIndeterminate = false
                max = status.max
                progress = status.progress
            }

            FetchStatus.Action.SubscriptionInfo -> Unit

            FetchStatus.Action.Verifying -> {
                text = context.getString(R.string.verifying)
                isIndeterminate = false
                max = status.max
                progress = status.progress
            }
        }
    }
}
