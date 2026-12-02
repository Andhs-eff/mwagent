package com.mwagent.system.control

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.view.accessibility.AccessibilityEvent
import com.mwagent.App
import com.mwagent.feature.phoneuse.ApprovalOverlay
import com.mwagent.feature.phoneuse.PhoneUseOverlay

class PhoneControlService : AccessibilityService() {
    private val container get() = (application as App).container
    private val control: PhoneControl get() = container.phoneControl
    private var overlay: PhoneUseOverlay? = null
    private var approvals: ApprovalOverlay? = null
    private var packageWatcherRegistered = false

    private val packageWatcher = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            InstalledApps.invalidate()
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        InstalledApps.invalidate()
        registerPackageWatcher()
        control.attach(this)
        overlay = PhoneUseOverlay(this, container).also { it.start() }
        approvals = ApprovalOverlay(this, container).also { it.start() }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        InstalledApps.invalidate()
        overlay?.onDisplayChanged()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val type = event?.eventType ?: return
        if (
            type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            type == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED ||
            type == AccessibilityEvent.TYPE_VIEW_SCROLLED
        ) {
            control.noteUiEvent()
        }
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        releaseOverlay()
        control.detach(this)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        releaseOverlay()
        control.detach(this)
        super.onDestroy()
    }

    private fun registerPackageWatcher() {
        if (packageWatcherRegistered) return
        val packageFilter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        registerReceiver(packageWatcher, packageFilter)
        packageWatcherRegistered = true
    }

    private fun releaseOverlay() {
        if (packageWatcherRegistered) {
            runCatching { unregisterReceiver(packageWatcher) }
            packageWatcherRegistered = false
        }
        overlay?.stop()
        overlay = null
        approvals?.stop()
        approvals = null
    }
}
