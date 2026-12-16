package com.github.kr328.clash.design.preference

import android.graphics.drawable.Drawable
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.github.kr328.clash.design.compose.preference.SwitchNode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.reflect.KMutableProperty0

interface SwitchPreference : Preference {
    var icon: Drawable?
    var title: CharSequence?
    var summary: CharSequence?
    var listener: OnChangedListener?
}

fun PreferenceScreen.switch(
    value: KMutableProperty0<Boolean>,
    @DrawableRes icon: Int? = null,
    @StringRes title: Int? = null,
    @StringRes summary: Int? = null,
    initialValue: Boolean? = null,
    onValueResolved: ((Boolean) -> Unit)? = null,
    configure: SwitchPreference.() -> Unit = {},
): SwitchPreference {
    val node = SwitchNode(
        id = state.nextId(),
        initialTitle = title?.let { context.getString(it) },
        initialIconRes = icon,
        initialSummary = summary?.let { context.getString(it) },
        initialChecked = initialValue ?: false,
        initialInitialized = initialValue != null,
    )

    val impl = object : SwitchPreference {
        override var icon: Drawable?
            get() = node.iconDrawable
            set(value) {
                node.iconRes = null
                node.iconDrawable = value
            }
        override var title: CharSequence?
            get() = node.title
            set(value) {
                node.title = value
            }
        override var summary: CharSequence?
            get() = node.summary
            set(value) {
                node.summary = value
            }
        override var listener: OnChangedListener? = null
        override var enabled: Boolean
            get() = node.enabled
            set(value) {
                node.enabled = value
            }
    }

    impl.configure()

    addNode(node)

    launch(Dispatchers.Main) {
        val loadedValue = withContext(Dispatchers.IO) {
            value.get()
        }
        node.checked = loadedValue
        node.initialized = true
        onValueResolved?.invoke(loadedValue)

        node.onToggle = {
            val next = !node.checked
            node.checked = next
            onValueResolved?.invoke(next)

            this@switch.launch(Dispatchers.Main) {
                withContext(Dispatchers.IO) {
                    value.set(next)
                }
                impl.listener?.onChanged()
            }
        }
    }

    return impl
}
