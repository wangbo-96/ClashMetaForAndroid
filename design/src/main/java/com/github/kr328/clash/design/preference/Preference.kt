package com.github.kr328.clash.design.preference

fun interface OnChangedListener {
    fun onChanged()
}

interface Preference {
    var enabled: Boolean
}
