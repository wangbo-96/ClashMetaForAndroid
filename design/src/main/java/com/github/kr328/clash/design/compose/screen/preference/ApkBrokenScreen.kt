package com.github.kr328.clash.design.compose.screen.preference

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.preference.ComposePreferenceScreenState
import com.github.kr328.clash.design.compose.preference.LiquidPreferenceScreen
import com.github.kr328.clash.design.preference.category
import com.github.kr328.clash.design.preference.clickable
import com.github.kr328.clash.design.preference.preferenceScreen
import com.github.kr328.clash.design.preference.tips
import kotlinx.coroutines.CoroutineScope

fun buildApkBrokenPreferenceState(
    scope: CoroutineScope,
    context: Context,
    onOpenUrl: (String) -> Unit,
): ComposePreferenceScreenState {
    return scope.preferenceScreen(context) {
        tips(R.string.application_broken_tips)

        category(R.string.reinstall)

        // 直接指向 GitHub Releases 发布页，方便下载完整架构安装包重装
        clickable(
            title = R.string.github_releases,
            summary = R.string.meta_github_releases_url,
        ) {
            clicked {
                onOpenUrl(context.getString(R.string.meta_github_releases_url))
            }
        }
    }.state
}

/**
 * 可复用的 Compose “应用损坏” 提示页入口。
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
        useLightweightCards = false,
        modifier = modifier,
    )
}
