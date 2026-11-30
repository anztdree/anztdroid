package com.anztdree.anztdroid.cap.phone.shell

import kotlinx.coroutines.flow.StateFlow
import com.anztdree.anztdroid.shell.IAnztdroidShell

interface ShellBinding {
    val shell: StateFlow<IAnztdroidShell?>

    val dropped: StateFlow<Boolean>

    fun bind()

    fun unbind()

    fun reconnect()
}
