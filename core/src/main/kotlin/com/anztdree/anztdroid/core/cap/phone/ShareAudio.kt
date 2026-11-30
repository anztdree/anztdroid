package com.anztdree.anztdroid.core.cap.phone

import com.anztdree.anztdroid.core.tool.ToolContext
import com.anztdree.anztdroid.core.tool.Verb

internal object ShareAudio : ShareFileTool("phone_share_audio", "audio", "音频", "/workspace/out/audio/line.wav") {
    override val verb = Verb.ShareAudio
    override val label = "Bagikan audio ke App"
    override fun available(ctx: ToolContext) = ctx.phone.screen.canShareAudio
    override suspend fun share(ctx: ToolContext, packageName: String, path: String, text: String?) =
        ctx.phone.screen.shareAudio(packageName, path, text)
}
