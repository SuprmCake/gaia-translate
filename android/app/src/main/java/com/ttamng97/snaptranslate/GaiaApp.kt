package com.ttamng97.snaptranslate
import android.app.Application
import android.content.Context
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
class GaiaApp : Application() {
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            try {
                val sw = StringWriter(); e.printStackTrace(PrintWriter(sw))
                File(filesDir, "dernier-crash.txt").writeText(sw.toString())
            } catch (_: Throwable) {}
            prev?.uncaughtException(thread, e)
        }
    }
}
