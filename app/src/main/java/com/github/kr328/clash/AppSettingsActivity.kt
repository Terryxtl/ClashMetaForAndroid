package com.github.kr328.clash

import android.content.ComponentName
import android.content.pm.PackageManager
import com.github.kr328.clash.common.util.componentName
import com.github.kr328.clash.design.AppSettingsDesign
import com.github.kr328.clash.design.model.Behavior
import com.github.kr328.clash.design.store.UiStore.Companion.mainActivityAlias
import com.github.kr328.clash.service.store.ServiceStore
import com.github.kr328.clash.util.ApplicationObserver

class AppSettingsActivity : BaseActivity<AppSettingsDesign>(), Behavior {
    override suspend fun main() {
        val design = AppSettingsDesign(
            this,
            uiStore,
            ServiceStore(this),
            this,
            clashRunning,
            { hide -> setEnabled(mainActivityAlias, !hide) },
        )

        setContentDesign(design)

        handleRequests(design, ::recreateOnServiceChange) {
            ApplicationObserver.createdActivities.forEach {
                it.recreate()
            }
        }
    }

    override var autoRestart: Boolean
        get() = packageManager.getComponentEnabledSetting(RestartReceiver::class.componentName) ==
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        set(value) = setEnabled(RestartReceiver::class.componentName, value)

    private fun setEnabled(component: ComponentName, enabled: Boolean) {
        packageManager.setComponentEnabledSetting(
            component,
            if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP
        )
    }
}
