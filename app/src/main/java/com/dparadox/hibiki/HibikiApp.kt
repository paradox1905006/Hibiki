// Hibiki — GPL-3.0. Application class: installs the crash reporter
// (see data/CrashReporter) before any activity, service or widget
// runs, so a crash anywhere in the process is recorded. Nothing else
// lives here on purpose.
package com.dparadox.hibiki

import android.app.Application
import com.dparadox.hibiki.data.CrashReporter

class HibikiApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashReporter.install(this)
    }
}
