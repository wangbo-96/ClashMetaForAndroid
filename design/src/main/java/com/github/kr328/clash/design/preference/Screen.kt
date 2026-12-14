package com.github.kr328.clash.design.preference

import android.content.Context
import com.github.kr328.clash.design.compose.preference.ComposePreferenceScreenState
import com.github.kr328.clash.design.compose.preference.PreferenceNode
import kotlinx.coroutines.CoroutineScope

interface PreferenceScreen : CoroutineScope {
    val context: Context
    val state: ComposePreferenceScreenState
}

fun CoroutineScope.preferenceScreen(
    context: Context,
    configure: PreferenceScreen.() -> Unit,
): PreferenceScreen {
    val state = ComposePreferenceScreenState(
        scope = this,
        context = context,
    )

    val impl = object : PreferenceScreen, CoroutineScope by this {
        override val context: Context
            get() = context
        override val state: ComposePreferenceScreenState
            get() = state
    }

    impl.configure()

    return impl
}

fun PreferenceScreen.addNode(node: PreferenceNode) {
    state.addNode(node)
}
