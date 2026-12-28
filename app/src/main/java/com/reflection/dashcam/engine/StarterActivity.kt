package com.reflection.dashcam.engine

import android.app.Activity
import android.os.Bundle
import com.reflection.dashcam.ReflectionApp

/**
 * Minimal transient visible starter activity so Android 14/15+ allows starting
 * a camera|location foreground service when OS/OEM permits background launches
 * (or when invoked by Samsung Modes & Routines / Tasker / MacroDroid).
 */
class StarterActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as ReflectionApp
        app.sessionController.requestStartSession()
        finish()
    }
}
