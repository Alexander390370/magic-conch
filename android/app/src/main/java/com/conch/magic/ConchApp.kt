package com.conch.magic

import android.app.Application
import android.util.Log

class ConchApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Log.i("Conch", "MagicConch started")
    }
}
