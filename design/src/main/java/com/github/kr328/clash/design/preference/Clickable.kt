package com.github.kr328.clash.design.preference

import android.graphics.drawable.Drawable
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.github.kr328.clash.design.compose.preference.ClickableNode

interface ClickablePreference : Preference {
    var title: CharSequence
    var icon: Drawable?
    var summary: CharSequence?

    fun clicked(clicked: () -> Unit)
}

fun PreferenceScreen.clickable(
    @StringRes title: Int,
    @DrawableRes icon: Int? = null,
    @StringRes summary: Int? = null,
    configure: ClickablePreference.() -> Unit = {},
): ClickablePreference {
    val node = ClickableNode(
        id = state.nextId(),
        initialTitle = context.getText(title),
        initialIconRes = icon,
        initialSummary = summary?.let { context.getText(it) },
    )

    val impl = object : ClickablePreference {
        override var enabled: Boolean
            get() = node.enabled
            set(value) {
                node.enabled = value
            }
        override var title: CharSequence
            get() = node.title
            set(value) {
                node.title = value
            }
        override var icon: Drawable?
            get() = node.iconDrawable
            set(value) {
                node.iconRes = null
                node.iconDrawable = value
            }
        override var summary: CharSequence?
            get() = node.summary
            set(value) {
                node.summary = value
            }

        override fun clicked(clicked: () -> Unit) {
            node.onClick = clicked
        }
    }

    impl.configure()

    addNode(node)

    return impl
}
