package com.github.kr328.clash.design.preference

import androidx.annotation.StringRes
import com.github.kr328.clash.design.compose.preference.CategoryNode

fun PreferenceScreen.category(
    @StringRes text: Int,
) {
    val node = CategoryNode(
        id = state.nextId(),
        initialTitle = context.getString(text),
    )
    addNode(node)
}
