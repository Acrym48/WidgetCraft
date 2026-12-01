package com.example

import android.app.Application
import com.example.widget.WidgetBackgroundUpdateScheduler

class WidgetCraftApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        WidgetBackgroundUpdateScheduler.syncScheduleAsync(this)
    }
}
