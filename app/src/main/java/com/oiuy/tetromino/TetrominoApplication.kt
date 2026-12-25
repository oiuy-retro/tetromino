package com.oiuy.tetromino

import android.app.Application
import android.content.Context
import com.oiuy.tetromino.crash.CrashReporter

/** Starts the crash reporter before anything else runs, so a crash at start-up is caught too. */
class TetrominoApplication : Application() {
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        CrashReporter.install(this)
    }
}
