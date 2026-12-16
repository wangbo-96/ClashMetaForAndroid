package com.github.kr328.clash.design.preference

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.github.kr328.clash.design.compose.preference.showLiquidSelectableListDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.reflect.KMutableProperty0

interface SelectableListPreference<T> : ClickablePreference {
    var selected: Int
    var listener: OnChangedListener?
}

fun <T> PreferenceScreen.selectableList(
    value: KMutableProperty0<T>,
    values: Array<T>,
    valuesText: Array<Int>,
    @StringRes title: Int,
    @DrawableRes icon: Int? = null,
    initialValue: T? = null,
    configure: SelectableListPreference<T>.() -> Unit = {},
): SelectableListPreference<T> {
    val impl = object : SelectableListPreference<T>, ClickablePreference by clickable(title, icon) {
        override var selected: Int = 0
            set(value) {
                val safeIndex = if (value in valuesText.indices) value else 0
                field = safeIndex
                if (safeIndex in valuesText.indices) {
                    this.summary = context.getText(valuesText[safeIndex])
                }
            }
        override var listener: OnChangedListener? = null
    }

    if (initialValue != null) {
        val preloadedIndex = values.indexOf(initialValue)
        if (preloadedIndex in valuesText.indices) {
            impl.selected = preloadedIndex
        }
    }

    impl.configure()

    launch(Dispatchers.Main) {
        val initial = withContext(Dispatchers.IO) {
            value.get()
        }

        val initialIndex = values.indexOf(initial)
        impl.selected = if (initialIndex in valuesText.indices) initialIndex else 0

        impl.clicked {
            this@selectableList.launch(Dispatchers.Main) {
                val labels = valuesText.map { context.getText(it) }
                val picked = context.showLiquidSelectableListDialog(
                    title = impl.title,
                    items = labels,
                    selectedIndex = impl.selected,
                )
                if (picked != null && picked in values.indices) {
                    withContext(Dispatchers.IO) {
                        value.set(values[picked])
                    }
                    impl.selected = picked
                    impl.listener?.onChanged()
                }
            }
        }
    }

    return impl
}
