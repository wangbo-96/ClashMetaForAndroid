package com.github.kr328.clash.design.preference

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.preference.requestLiquidEditableTextMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.reflect.KMutableProperty0

interface EditableTextMapPreference<K, V> : ClickablePreference {
    var placeholder: CharSequence?
    var map: Map<K, V>?
}

fun <K, V> PreferenceScreen.editableTextMap(
    value: KMutableProperty0<Map<K, V>?>,
    keyAdapter: TextAdapter<K>,
    valueAdapter: TextAdapter<V>,
    @StringRes title: Int,
    @DrawableRes icon: Int? = null,
    @StringRes placeholder: Int? = null,
    configure: EditableTextMapPreference<K, V>.() -> Unit = {},
): EditableTextMapPreference<K, V> {
    val impl =
        object : EditableTextMapPreference<K, V>, ClickablePreference by clickable(title, icon) {
            override var placeholder: CharSequence? = null
            override var map: Map<K, V>? = null
                set(value) {
                    field = value

                    when {
                        value == null -> {
                            this.summary = this.placeholder
                        }
                        value.isEmpty() -> {
                            this.summary = context.getString(R.string.empty)
                        }
                        else -> {
                            this.summary = context.getString(R.string.format_elements, value.size)
                        }
                    }
                }
        }

    if (placeholder != null) {
        impl.placeholder = context.getText(placeholder)
    }

    impl.configure()

    launch(Dispatchers.Main) {
        val v = withContext(Dispatchers.IO) {
            value.get()
        }

        impl.map = v

        impl.clicked {
            this@editableTextMap.launch(Dispatchers.Main) {
                val newMap = context.requestLiquidEditableTextMap(
                    initialValue = impl.map,
                    keyAdapter = keyAdapter,
                    valueAdapter = valueAdapter,
                    title = impl.title,
                )

                withContext(Dispatchers.IO) {
                    value.set(newMap)
                }

                impl.map = newMap
            }
        }
    }

    return impl
}
