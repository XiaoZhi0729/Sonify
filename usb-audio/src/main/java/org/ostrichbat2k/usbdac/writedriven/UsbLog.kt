package org.ostrichbat2k.usbdac.writedriven

import android.util.Log

/** md3Music UsbLog 的等价物：带 tag 的 logcat 封装。 */
object UsbLog {
    fun i(tag: String, msg: String) { Log.i(tag, msg) }
    fun w(tag: String, msg: String) { Log.w(tag, msg) }
    fun e(tag: String, msg: String) { Log.e(tag, msg) }
    fun e(tag: String, msg: String, tr: Throwable) { Log.e(tag, msg, tr) }
}
