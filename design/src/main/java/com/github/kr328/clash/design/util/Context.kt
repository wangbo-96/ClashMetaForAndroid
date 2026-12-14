package com.github.kr328.clash.design.util

import android.content.Context
import android.text.Spanned
import androidx.annotation.StringRes
import com.github.kr328.clash.common.compat.fromHtmlCompat

fun Context.getHtml(@StringRes resId: Int): Spanned {
    return fromHtmlCompat(getString(resId))
}
