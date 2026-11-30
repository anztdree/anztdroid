package com.anztdree.anztdroid.voice.ondevice

import com.anztdree.anztdroid.voice.model.SttBinding
import com.anztdree.anztdroid.voice.model.SttProtocol
import com.anztdree.anztdroid.voice.model.VoiceAccount
import com.anztdree.anztdroid.voice.model.VoiceCapability
import com.anztdree.anztdroid.voice.model.VoiceModel
import com.anztdree.anztdroid.voice.model.VoiceModelOrigin
import com.anztdree.anztdroid.voice.model.VoiceModelRef
import com.anztdree.anztdroid.voice.model.VoiceService

/**
 */
object OnDeviceCatalog {
    const val SERVICE_ID = "on-device"
    val SERVICE = VoiceService(SERVICE_ID, "On-device", VoiceAccount.None)

    fun model(entry: VoicePackEntry): VoiceModel = VoiceModel(
        serviceId = SERVICE_ID,
        id = entry.id,
        displayName = entry.displayName,
        stt = SttBinding(SttProtocol.OnDevice, endpoint = entry.id),
        origin = VoiceModelOrigin.Builtin,
    )

    fun ref(packId: String): VoiceModelRef = VoiceModelRef(SERVICE_ID, packId, VoiceCapability.STT)

    fun isOnDevice(ref: VoiceModelRef): Boolean = ref.serviceId == SERVICE_ID
}
