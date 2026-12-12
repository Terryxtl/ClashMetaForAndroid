package com.github.kr328.clash

import com.github.kr328.clash.common.util.intent
import com.github.kr328.clash.design.ProvidersDesign
import com.github.kr328.clash.design.util.showExceptionToast
import com.github.kr328.clash.util.withClash
import kotlinx.coroutines.launch
import com.github.kr328.clash.design.R

class ProvidersActivity : BaseActivity<ProvidersDesign>() {
    override suspend fun main() {
        val providers = withClash { queryProviders().sorted() }
        val design = ProvidersDesign(this, providers)

        setContentDesign(design)

        handleRequests(design, onEvent = {
            if (it == Event.ProfileLoaded && withClash { queryProviders().sorted() } != providers) {
                startActivity(ProvidersActivity::class.intent)
                finish()
            }
        }, onTick = design::updateElapsed) {
            when (it) {
                is ProvidersDesign.Request.Update -> {
                    launch {
                        try {
                            withClash {
                                updateProvider(it.provider.type, it.provider.name)
                            }

                            design.notifyChanged(it.index)
                        } catch (e: Exception) {
                            design.showExceptionToast(
                                getString(
                                    R.string.format_update_provider_failure,
                                    it.provider.name,
                                    e.message
                                )
                            )

                            design.notifyUpdated(it.index)
                        }
                    }
                }
            }
        }
    }
}