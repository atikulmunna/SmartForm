package com.app.smartform

import android.app.Application
import com.app.smartform.crash.CrashReports

class SmartFormApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashReports(this).install()
    }
}
