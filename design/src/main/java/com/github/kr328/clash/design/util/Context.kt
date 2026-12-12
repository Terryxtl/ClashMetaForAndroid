package com.github.kr328.clash.design.util

import android.app.Activity
import android.content.Context
import android.text.Spanned
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.annotation.DimenRes
import androidx.annotation.StringRes
import androidx.core.text.HtmlCompat

val Context.layoutInflater: LayoutInflater
    get() = LayoutInflater.from(this)

val Context.root: ViewGroup?
    get() = (this as? Activity)?.findViewById(android.R.id.content)

fun Context.getPixels(@DimenRes resId: Int): Int {
    return resources.getDimensionPixelSize(resId)
}

fun Context.getHtml(@StringRes resId: Int): Spanned {
    return HtmlCompat.fromHtml(getString(resId), HtmlCompat.FROM_HTML_MODE_COMPACT)
}
