package com.github.kr328.clash.design.dialog

import android.content.Context
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.components.LiquidTextInputResult
import com.github.kr328.clash.design.compose.dialog.withLiquidModalHost
import com.github.kr328.clash.design.util.Validator
import com.github.kr328.clash.design.util.ValidatorAcceptAll

suspend fun Context.requestModelTextInput(
    initial: String,
    title: CharSequence,
    hint: CharSequence? = null,
    error: CharSequence? = null,
    validator: Validator = ValidatorAcceptAll,
): String {
    return this.requestModelTextInput(initial, title, null, hint, error, validator)!!
}

suspend fun Context.requestModelTextInput(
    initial: String?,
    title: CharSequence,
    reset: CharSequence?,
    hint: CharSequence? = null,
    error: CharSequence? = null,
    validator: Validator = ValidatorAcceptAll,
): String? {
    val okLabel = getString(R.string.ok)
    val cancelLabel = getString(R.string.cancel)
    val errorStr = error?.toString()

    return withLiquidModalHost { hostState ->
        val result = hostState.requestTextInput(
            title = title.toString(),
            confirmLabel = okLabel,
            dismissLabel = cancelLabel,
            initialValue = initial.orEmpty(),
            label = hint?.toString(),
            resetLabel = reset?.toString(),
            singleLine = true,
            validator = { candidate ->
                if (validator(candidate)) null else (errorStr ?: "")
            },
        )
        when (result) {
            is LiquidTextInputResult.Confirmed -> {
                if (validator(result.value)) result.value else initial
            }
            LiquidTextInputResult.Reset -> null
            LiquidTextInputResult.Dismissed -> initial
        }
    }
}
