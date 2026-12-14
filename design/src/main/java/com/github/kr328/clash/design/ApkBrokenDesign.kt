package com.github.kr328.clash.design

import android.content.Context
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.github.kr328.clash.design.compose.bridge.createComposeRoot
import com.github.kr328.clash.design.compose.bridge.navigateBack
import com.github.kr328.clash.design.compose.preference.ComposePreferenceScreenState
import com.github.kr328.clash.design.compose.preference.LiquidPreferenceScreen
import com.github.kr328.clash.design.preference.category
import com.github.kr328.clash.design.preference.clickable
import com.github.kr328.clash.design.preference.preferenceScreen
import com.github.kr328.clash.design.preference.tips

/**
 * 可复用的 Compose “应用损坏” 提示页入口（供 [ApkBrokenDesign] 桥接与 Phase 6 `NavHost` 直接调用）。
 */
@Composable
fun ApkBrokenScreen(
    screenState: ComposePreferenceScreenState,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LiquidPreferenceScreen(
        title = stringResource(R.string.application_broken),
        state = screenState,
        onBackClick = onBackClick,
        useLightweightCards = true,
        modifier = modifier,
    )
}

class ApkBrokenDesign(context: Context) : Design<ApkBrokenDesign.Request>(context) {
    data class Request(val url: String)

    private val screen = preferenceScreen(context) {
        tips(R.string.application_broken_tips)

        category(R.string.reinstall)

        clickable(
            title = R.string.github_releases,
            summary = R.string.meta_github_url,
        ) {
            clicked {
                requests.trySend(Request(context.getString(R.string.meta_github_url)))
            }
        }
    }

    override val root: View = createComposeRoot(frostedForTextPage = true) { _, _ ->
        ApkBrokenScreen(
            screenState = screen.state,
            onBackClick = { context.navigateBack() },
        )
    }
}
