package com.github.kr328.clash

import android.widget.Toast
import com.github.kr328.clash.common.util.intent
import com.github.kr328.clash.core.Clash
import com.github.kr328.clash.design.ProxyDesign
import com.github.kr328.clash.design.model.ProxyState
import com.github.kr328.clash.util.withClash
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

class ProxyActivity : BaseActivity<ProxyDesign>() {
    override suspend fun main() {
        // Load the active profile without starting the service (no-op while running),
        // so proxies can be browsed and tested while stopped.
        val previewError = withClash { preparePreview() }

        if (previewError != null) {
            Toast.makeText(this, previewError, Toast.LENGTH_LONG).show()

            return finish()
        }

        defer {
            withClash { releasePreview() }
        }

        val mode = withClash { queryOverride(Clash.OverrideSlot.Session).mode }
        suspend fun groupNames() = withClash { queryProxyGroupNames(uiStore.proxyExcludeNotSelectable) }
        fun relaunch() {
            startActivity(ProxyActivity::class.intent)
            finish()
        }

        val names = groupNames()
        val states = List(names.size) { ProxyState("?") }
        val unorderedStates = names.zip(states).toMap()
        val reloadLock = Semaphore(10)

        val design = ProxyDesign(
            this,
            mode,
            names,
            uiStore
        )

        setContentDesign(design)

        design.requests.send(ProxyDesign.Request.ReloadAll)

        handleRequests(design, onEvent = {
            when (it) {
                Event.ProfileLoaded -> if (groupNames() != names) relaunch()
                Event.ClashStop -> {
                    // The runtime cleared the preview and session override.
                    val error = withClash { reloadPreview() }
                    when {
                        error != null -> {
                            Toast.makeText(this, error, Toast.LENGTH_LONG).show()
                            finish()
                        }
                        groupNames() != names -> relaunch()
                        else -> {
                            design.updateMode(withClash { queryOverride(Clash.OverrideSlot.Session).mode })
                            design.requests.send(ProxyDesign.Request.ReloadAll)
                        }
                    }
                }
                else -> Unit
            }
        }) {
            when (it) {
                ProxyDesign.Request.ReLaunch -> relaunch()
                ProxyDesign.Request.ReloadAll -> {
                    names.indices.forEach { idx ->
                        design.requests.trySend(ProxyDesign.Request.Reload(idx))
                    }
                }
                is ProxyDesign.Request.Reload -> {
                    launch {
                        val group = reloadLock.withPermit {
                            withClash {
                                queryProxyGroup(names[it.index], uiStore.proxySort)
                            }
                        }
                        val state = states[it.index]

                        state.now = group.now

                        design.updateGroup(
                            it.index,
                            group.proxies,
                            group.type == "Selector",
                            state,
                            unorderedStates
                        )
                    }
                }
                is ProxyDesign.Request.Select -> {
                    withClash {
                        patchSelector(names[it.index], it.name)

                        states[it.index].now = it.name
                    }

                    design.requestRedrawVisible()
                }
                is ProxyDesign.Request.UrlTest -> {
                    launch {
                        withClash {
                            healthCheck(names[it.index])
                        }

                        design.requests.send(ProxyDesign.Request.Reload(it.index))
                    }
                }
                is ProxyDesign.Request.PatchMode -> {
                    design.showModeSwitchTips()

                    withClash {
                        val o = queryOverride(Clash.OverrideSlot.Session)

                        o.mode = it.mode

                        patchOverride(Clash.OverrideSlot.Session, o)
                    }
                }
            }
        }
    }
}