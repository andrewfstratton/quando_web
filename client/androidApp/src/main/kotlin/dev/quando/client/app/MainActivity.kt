package dev.quando.client.app

import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dev.quando.client.QuandoApp
import dev.quando.client.seams.GamepadSource
import dev.quando.client.seams.initAndroidContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Required before composition: the Android AddressPersistence actual
        // reads/writes SharedPreferences through this context.
        initAndroidContext(applicationContext)
        setContent {
            QuandoApp()
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (GamepadSource.dispatchKeyEvent(event)) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (GamepadSource.dispatchMotionEvent(event)) {
            return true
        }
        return super.onGenericMotionEvent(event)
    }
}
