package com.oiuy.tetromino

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.oiuy.tetromino.ui.CrashGate
import com.oiuy.tetromino.ui.TetrominoApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // SCRATCH ONLY
        intent.getStringExtra("boom")?.let { b ->
            if (b == "start") window.decorView.post { throw IllegalStateException("scratch start-up crash") }
            val h = android.os.Handler(mainLooper)
            if (b == "java") h.postDelayed({ throw ArrayIndexOutOfBoundsException("scratch: length=40; index=-1") }, 9000)
            if (b == "oom") h.postDelayed({ val l = ArrayList<LongArray>(); while (true) l += LongArray(1_000_000) }, 5000)
            if (b == "anr") h.postDelayed({ Thread.sleep(60_000) }, 5000)
        }
        val settings = Settings(applicationContext)
        setContent { CrashGate { TetrominoApp(settings) } }
    }
}
