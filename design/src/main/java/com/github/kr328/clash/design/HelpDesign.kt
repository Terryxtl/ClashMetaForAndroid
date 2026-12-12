package com.github.kr328.clash.design

import android.content.Context
import android.net.Uri
import android.view.View
import androidx.annotation.StringRes
import com.github.kr328.clash.design.preference.category
import com.github.kr328.clash.design.preference.clickable
import com.github.kr328.clash.design.preference.settingsRoot
import com.github.kr328.clash.design.preference.tips

class HelpDesign(
    context: Context,
    openLink: (Uri) -> Unit,
) : Design<Unit>(context) {
    override val root: View

    init {
        root = settingsRoot {
            tips(R.string.tips_help)

            fun link(@StringRes title: Int, @StringRes url: Int) {
                clickable(title, summary = url) {
                    clicked { openLink(Uri.parse(context.getString(url))) }
                }
            }

            category(R.string.document)
            link(R.string.clash_wiki, R.string.clash_wiki_url)
            link(R.string.clash_meta_wiki, R.string.clash_meta_wiki_url)

            category(R.string.sources)
            link(R.string.clash_meta_core, R.string.clash_meta_core_url)
            link(R.string.clash_meta_for_android, R.string.meta_github_url)
        }
    }
}