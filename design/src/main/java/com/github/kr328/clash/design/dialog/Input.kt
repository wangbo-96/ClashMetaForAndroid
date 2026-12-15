package com.github.kr328.clash.design.dialog

import android.content.Context
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.components.LiquidTextInputResult
import com.github.kr328.clash.design.compose.dialog.withLiquidModalHost
import com.github.kr328.clash.design.util.Validator
import com.github.kr328.clash.design.util.ValidatorAcceptAll
import com.github.kr328.clash.design.util.ValidatorAgeSecretKey
import com.github.kr328.clash.design.util.ValidatorAutoUpdateInterval
import com.github.kr328.clash.design.util.ValidatorHttpUrl

suspend fun Context.requestModelTextInput(
    initial: String,
    title: CharSequence,
    hint: CharSequence? = null,
    error: CharSequence? = null,
    validator: Validator = ValidatorAcceptAll,
    singleLine: Boolean? = null,
    maxLines: Int? = null,
    keyboardOptions: KeyboardOptions? = null,
    showPasteButton: Boolean? = null,
    delayErrorUntilInteracted: Boolean = true,
): String {
    return this.requestModelTextInput(
        initial = initial,
        title = title,
        reset = null,
        hint = hint,
        error = error,
        validator = validator,
        singleLine = singleLine,
        maxLines = maxLines,
        keyboardOptions = keyboardOptions,
        showPasteButton = showPasteButton,
        delayErrorUntilInteracted = delayErrorUntilInteracted,
    )!!
}

suspend fun Context.requestModelTextInput(
    initial: String?,
    title: CharSequence,
    reset: CharSequence?,
    hint: CharSequence? = null,
    error: CharSequence? = null,
    validator: Validator = ValidatorAcceptAll,
    singleLine: Boolean? = null,
    maxLines: Int? = null,
    keyboardOptions: KeyboardOptions? = null,
    showPasteButton: Boolean? = null,
    delayErrorUntilInteracted: Boolean = true,
): String? {
    val okLabel = getString(R.string.ok)
    val cancelLabel = getString(R.string.cancel)
    val errorStr = error?.toString()

    // 根据常见校验器自动匹配键盘类型、多行查看与一键粘贴，调用方也可按需显式覆盖
    val isUrlInput = validator === ValidatorHttpUrl
    val isAgeKeyInput = validator === ValidatorAgeSecretKey
    val isIntervalInput = validator === ValidatorAutoUpdateInterval

    val resolvedSingleLine = singleLine ?: !(isUrlInput || isAgeKeyInput)
    val resolvedMaxLines = maxLines ?: when {
        isUrlInput -> 4
        isAgeKeyInput -> 3
        resolvedSingleLine -> 1
        else -> 4
    }
    val resolvedKeyboardOptions = keyboardOptions ?: when {
        isUrlInput -> KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done)
        isIntervalInput -> KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done)
        isAgeKeyInput -> KeyboardOptions(keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Done)
        else -> KeyboardOptions(imeAction = ImeAction.Done)
    }
    val resolvedShowPaste = showPasteButton ?: (isUrlInput || isAgeKeyInput)

    return withLiquidModalHost { hostState ->
        val result = hostState.requestTextInput(
            title = title.toString(),
            confirmLabel = okLabel,
            dismissLabel = cancelLabel,
            initialValue = initial.orEmpty(),
            label = hint?.toString(),
            resetLabel = reset?.toString(),
            singleLine = resolvedSingleLine,
            maxLines = resolvedMaxLines,
            keyboardOptions = resolvedKeyboardOptions,
            showPasteButton = resolvedShowPaste,
            delayErrorUntilInteracted = delayErrorUntilInteracted,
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
