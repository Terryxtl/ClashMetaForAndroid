package com.github.kr328.clash.design

import android.content.Context
import android.view.View
import com.github.kr328.clash.design.preference.*
import com.github.kr328.clash.service.store.ServiceStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class TailscaleSettingsDesign(
    context: Context,
    srvStore: ServiceStore,
) : Design<Unit>(context) {
    override val root: View

    init {
        val authKey = object : NullableTextAdapter<String> {
            override fun from(value: String): String = if (value.isEmpty()) "" else AUTH_KEY_MASK
            override fun to(text: String?): String = when (text) {
                null -> ""
                AUTH_KEY_MASK -> srvStore.tailscaleAuthKey // unchanged
                else -> text.trim()
            }
        }

        root = settingsRoot {
            val dependencies = mutableListOf<Preference>()

            val enabled = switch(
                value = srvStore::tailscaleEnabled,
                title = R.string.tailscale_enable,
            ) {
                listener = OnChangedListener {
                    launch(Dispatchers.Main) {
                        val on = withContext(Dispatchers.IO) { srvStore.tailscaleEnabled }

                        dependencies.forEach { it.enabled = on }
                    }
                }
            }

            editableText(
                value = srvStore::tailscaleAuthKey,
                adapter = authKey,
                title = R.string.tailscale_auth_key,
                empty = R.string.tailscale_auth_key_not_set,
            )

            switch(
                value = srvStore::tailscaleRules,
                title = R.string.tailscale_rules,
                summary = R.string.tailscale_rules_summary,
                configure = dependencies::add,
            )

            enabled.listener?.onChanged()
        }
    }

    companion object {
        private const val AUTH_KEY_MASK = "••••••••"
    }
}
