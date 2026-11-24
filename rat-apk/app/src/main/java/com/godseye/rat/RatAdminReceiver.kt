package com.godseye.rat

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent

/**
 * Device admin receiver — needed for factory reset via DPM.wipeData().
 * Declared in manifest as a device admin. User is prompted to activate
 * it during PermActivity flow.
 */
class RatAdminReceiver : DeviceAdminReceiver() {
    override fun onEnabled(context: Context, intent: Intent) {}
    override fun onDisabled(context: Context, intent: Intent) {}
}
