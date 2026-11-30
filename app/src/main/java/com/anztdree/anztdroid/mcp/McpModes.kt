package com.anztdree.anztdroid.mcp

import com.anztdree.anztdroid.settings.McpSettings
import com.anztdree.anztdroid.settings.McpUsbSettings
import com.anztdree.anztdroid.settings.RelaySettings

/**
 */
object McpModes {
    const val ACTION_USB_ON = "com.anztdree.anztdroid.mcp.USB_ON"
    const val ACTION_USB_OFF = "com.anztdree.anztdroid.mcp.USB_OFF"
    const val ACTION_TURN_OFF = "com.anztdree.anztdroid.mcp.TURN_OFF"

    enum class Listen { Off, LoopbackOnly, PrivateNetworks }

    fun listen(network: Boolean, usb: Boolean): Listen = when {
        network -> Listen.PrivateNetworks
        usb -> Listen.LoopbackOnly
        else -> Listen.Off
    }

    fun apply(action: String?, network: McpSettings, usb: McpUsbSettings, relay: RelaySettings? = null) {
        when (action) {
            ACTION_USB_ON -> usb.enable()
            ACTION_USB_OFF -> usb.disable()
            ACTION_TURN_OFF -> {
                try { network.setEnabled(false) }
                finally { try { usb.disable() } finally { relay?.setEnabled(false) } }
            }
        }
    }
}
