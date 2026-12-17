package dev.quando.client.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import dev.quando.client.QuandoApp
import dev.quando.client.seams.initAndroidContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Required before composition: the Android AddressPersistence actual
        // reads/writes SharedPreferences through this context.
        initAndroidContext(applicationContext)
        setContent {
            QuandoApp()
        }
    }
}