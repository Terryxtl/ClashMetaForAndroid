package com.github.kr328.clash.design.preference

import android.content.Context
import android.view.View
import android.widget.LinearLayout
import android.widget.LinearLayout.LayoutParams
import android.widget.LinearLayout.LayoutParams.MATCH_PARENT
import android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
import androidx.annotation.StringRes
import com.github.kr328.clash.design.Design
import com.github.kr328.clash.design.databinding.DesignSettingsCommonBinding
import com.github.kr328.clash.design.databinding.PreferenceCategoryBinding
import com.github.kr328.clash.design.databinding.PreferenceTipsBinding
import com.github.kr328.clash.design.util.applyFrom
import com.github.kr328.clash.design.util.bindAppBarElevation
import com.github.kr328.clash.design.util.getHtml
import com.github.kr328.clash.design.util.layoutInflater
import com.github.kr328.clash.design.util.root
import kotlinx.coroutines.CoroutineScope

class PreferenceScreen internal constructor(
    val context: Context,
    scope: CoroutineScope,
) : CoroutineScope by scope {
    val root = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

    fun addElement(view: View) {
        root.addView(view, LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }
}

fun CoroutineScope.preferenceScreen(
    context: Context,
    configure: PreferenceScreen.() -> Unit,
): PreferenceScreen = PreferenceScreen(context, this).apply(configure)

internal fun Design<*>.settingsRoot(configure: PreferenceScreen.() -> Unit): View {
    val binding = DesignSettingsCommonBinding.inflate(context.layoutInflater, context.root, false)
    binding.surface = surface
    binding.activityBarLayout.applyFrom(context)
    binding.scrollRoot.bindAppBarElevation(binding.activityBarLayout)
    binding.content.addView(preferenceScreen(context, configure).root)
    return binding.root
}

fun PreferenceScreen.category(@StringRes text: Int) {
    val binding = PreferenceCategoryBinding.inflate(context.layoutInflater, root, false)
    binding.textView.text = context.getString(text)
    addElement(binding.root)
}

fun PreferenceScreen.tips(@StringRes text: Int) {
    val binding = PreferenceTipsBinding.inflate(context.layoutInflater, context.root, false)
    binding.tips.text = context.getHtml(text)
    addElement(binding.root)
}
