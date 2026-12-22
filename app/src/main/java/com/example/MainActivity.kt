package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.ui.MurshidApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()
        val container = (application as MurshidApplication).container
        setContent {
            MurshidApp(container = container)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing) {
            val container = (application as MurshidApplication).container
            container.audioAnalysisEngine.stopCapture()
            container.liveRecitationRepository.release()
            container.referenceAudioPlayer.release()
        }
    }
}
