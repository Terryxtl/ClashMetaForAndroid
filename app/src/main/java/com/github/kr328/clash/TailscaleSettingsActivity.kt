package com.github.kr328.clash

import com.github.kr328.clash.design.TailscaleSettingsDesign
import com.github.kr328.clash.service.store.ServiceStore
import com.github.kr328.clash.service.util.sendOverrideChanged
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class TailscaleSettingsActivity : BaseActivity<TailscaleSettingsDesign>() {
    override suspend fun main() {
        val store = ServiceStore(this)
        val initial = withContext(Dispatchers.IO) { store.tailscaleJson() }

        val design = TailscaleSettingsDesign(this, store)

        setContentDesign(design)

        defer {
            val changed = withContext(Dispatchers.IO) { store.tailscaleJson() } != initial

            // reload the running profile; a preview picks the change up on its next load
            if (changed && clashRunning) {
                sendOverrideChanged()
            }
        }

        handleRequests(design) { }
    }
}
