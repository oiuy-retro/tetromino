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
        val settings = Settings(applicationContext)
        setContent { CrashGate { TetrominoApp(settings) } }
    }
}
