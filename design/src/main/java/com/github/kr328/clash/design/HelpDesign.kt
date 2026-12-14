package com.github.kr328.clash.design

import android.content.Context
import android.net.Uri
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
 * 可复用的 Compose “帮助” 页面入口（供 [HelpDesign] 桥接与 Phase 6 `NavHost` 直接调用）。
 */
@Composable
fun HelpScreen(
    screenState: ComposePreferenceScreenState,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LiquidPreferenceScreen(
        title = stringResource(R.string.help),
        state = screenState,
        onBackClick = onBackClick,
        useLightweightCards = true,
        modifier = modifier,
    )
}

class HelpDesign(
    context: Context,
    openLink: (Uri) -> Unit,
) : Design<Unit>(context) {
    private val screen = preferenceScreen(context) {
        tips(R.string.tips_help)

        category(R.string.document)

        clickable(
            title = R.string.clash_wiki,
            summary = R.string.clash_wiki_url,
        ) {
            clicked {
                openLink(Uri.parse(context.getString(R.string.clash_wiki_url)))
            }
        }

        clickable(
            title = R.string.clash_meta_wiki,
            summary = R.string.clash_meta_wiki_url,
        ) {
            clicked {
                openLink(Uri.parse(context.getString(R.string.clash_meta_wiki_url)))
            }
        }

        category(R.string.sources)

        clickable(
            title = R.string.clash_meta_core,
            summary = R.string.clash_meta_core_url,
        ) {
            clicked {
                openLink(Uri.parse(context.getString(R.string.clash_meta_core_url)))
            }
        }

        clickable(
            title = R.string.clash_meta_for_android,
            summary = R.string.meta_github_url,
        ) {
            clicked {
                openLink(Uri.parse(context.getString(R.string.meta_github_url)))
            }
        }
    }

    override val root: View = createComposeRoot(frostedForTextPage = true) { _, _ ->
        HelpScreen(
            screenState = screen.state,
            onBackClick = { context.navigateBack() },
        )
    }
}
