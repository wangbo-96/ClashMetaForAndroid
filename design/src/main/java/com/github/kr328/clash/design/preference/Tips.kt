package com.github.kr328.clash.design.preference

import androidx.annotation.StringRes
import com.github.kr328.clash.design.compose.preference.TipsNode
import com.github.kr328.clash.design.util.getHtml

interface TipsPreference : Preference {
    var text: CharSequence?
}

fun PreferenceScreen.tips(
    @StringRes text: Int,
    configure: TipsPreference.() -> Unit = {},
): TipsPreference {
    val node = TipsNode(
        id = state.nextId(),
        initialText = context.getHtml(text),
    )

    val impl = object : TipsPreference {
        override var text: CharSequence?
            get() = node.text
            set(value) {
                node.text = value
            }
        override var enabled: Boolean
            get() = node.enabled
            set(value) {
                node.enabled = value
            }
    }

    impl.configure()

    addNode(node)

    return impl
}
