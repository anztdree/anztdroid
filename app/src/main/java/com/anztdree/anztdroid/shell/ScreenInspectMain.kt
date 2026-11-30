package com.anztdree.anztdroid.shell

import androidx.annotation.Keep
import com.anztdree.anztdroid.cap.phone.shell.ScreenInspect

/**
 * `CLASSPATH=<base.apk> app_process /system/bin com.anztdree.anztdroid.shell.ScreenInspectMain`
 */
@Keep
object ScreenInspectMain {
    @JvmStatic
    fun main(args: Array<String>) = ScreenInspect.main(args)
}
