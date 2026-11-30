package com.anztdree.anztdroid.core.cap.phone

import com.anztdree.anztdroid.core.tool.ToolContext
import com.anztdree.anztdroid.core.tool.Verb

internal object ShareImage : ShareFileTool("phone_share_image", "image", "gambar",
    "/workspace/out/images/cat.png or /workspace/inbox/photo.jpg") {
    override val verb = Verb.ShareImage
    override val label = "Bagikan gambar ke App"
    override fun available(ctx: ToolContext) = ctx.phone.screen.canShareImage
    override suspend fun share(ctx: ToolContext, packageName: String, path: String, text: String?) =
        ctx.phone.screen.shareImage(packageName, path, text)
}
