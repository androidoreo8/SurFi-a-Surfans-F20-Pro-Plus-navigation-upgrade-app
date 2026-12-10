package com.surfans.ipodwheel

import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import rikka.shizuku.Shizuku

/**
 * Reads the wheel directly through Shizuku so Android never sees its volume keys.
 * That avoids the Android 12 KeyCombinationManager crash. All state lives on the main thread.
 */
class WheelGrabber(
    private val context: Context,
    private val onTick: (clockwise: Boolean) -> Unit,
    private val onStatus: (String) -> Unit
) {
    private val main = Handler(Looper.getMainLooper())
    private var process: Process? = null
    private var stopped = false

    private val onBinder = Shizuku.OnBinderReceivedListener { connect() }
    private val onPermission = Shizuku.OnRequestPermissionResultListener { _, result ->
        if (result == PackageManager.PERMISSION_GRANTED) connect()
        else onStatus("Shizuku denied: wheel crash risk")
    }
    private val warnIfMissing = Runnable {
        if (process == null) onStatus("Wheel not grabbed: start Shizuku")
    }

    fun start() {
        stopped = false
        Shizuku.addRequestPermissionResultListener(onPermission, main)
        Shizuku.addBinderReceivedListenerSticky(onBinder, main)
        main.postDelayed(warnIfMissing, 4000L)
    }

    fun stop() {
        stopped = true
        main.removeCallbacks(warnIfMissing)
        Shizuku.removeBinderReceivedListener(onBinder)
        Shizuku.removeRequestPermissionResultListener(onPermission)
        try {
            process?.outputStream?.close()
            process?.destroy()
        } catch (_: Throwable) {
        }
        process = null
    }

    private fun connect() {
        if (stopped || process != null) return
        try {
            if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                Shizuku.requestPermission(7)
                return
            }
            // newProcess is private in Shizuku API 13, so it is reached by reflection.
            val method = Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java
            )
            method.isAccessible = true
            val binary = context.applicationInfo.nativeLibraryDir + "/libwheelgrab.so"
            val started = method.invoke(null, arrayOf(binary), null, null) as Process
            process = started
            read(started)
        } catch (e: Throwable) {
            onStatus("Wheel grab failed: ${e.javaClass.simpleName}")
        }
    }

    private fun read(started: Process) {
        Thread({
            try {
                started.inputStream.bufferedReader().forEachLine { line ->
                    main.post {
                        if (process !== started) return@post
                        when (line) {
                            "OK" -> onStatus("Wheel grabbed")
                            "103" -> onTick(true)
                            "108" -> onTick(false)
                        }
                    }
                }
            } catch (_: Throwable) {
            }
            main.post {
                if (process === started) {
                    process = null
                    onStatus("Wheel released: crash risk")
                }
            }
        }, "SurfiWheelGrab").start()
    }
}
