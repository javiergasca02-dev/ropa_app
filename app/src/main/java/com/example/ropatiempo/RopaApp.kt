package com.example.ropatiempo

import android.app.Application
import android.content.Context

lateinit var ropaContext: Context

class RopaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ropaContext = applicationContext
    }
}
