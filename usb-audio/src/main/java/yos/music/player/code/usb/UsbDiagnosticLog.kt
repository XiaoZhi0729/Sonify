package yos.music.player.code.usb

import android.util.Log
import java.util.ArrayDeque

/** Bounded in-process diagnostics: never stores source URLs, tokens, or music PCM. */
internal object UsbDiagnosticLog {
    private val lines = ArrayDeque<String>()
    @Synchronized private fun add(level: String, message: String) {
        if (lines.size >= 300) lines.removeFirst()
        lines.addLast("${System.currentTimeMillis()} $level $message")
        Log.println(if (level == "E") Log.ERROR else Log.INFO, "SonifyUsb", message)
    }
    fun d(message: String) = add("D", message)
    fun i(message: String) = add("I", message)
    fun w(message: String) = add("W", message)
    fun e(message: String) = add("E", message)
    @Synchronized fun snapshot(): String = lines.joinToString("\n")
}
