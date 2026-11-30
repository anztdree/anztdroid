package com.anztdree.anztdroid.chat.ui

import com.anztdree.anztdroid.core.workspace.SandboxPaths
import com.anztdree.anztdroid.ui.MarkdownModel

fun outputRefsParsed(answer: String): AttachmentMessage.Parsed {
    val items = MarkdownModel.workspaceRefs(answer)
        .filter { SandboxPaths.normalize(it) != null }
        .map { AttachmentMessage.Item(it, size = "") }
    return AttachmentMessage.Parsed(photos = items.filter { it.photo }, files = items.filterNot { it.photo }, words = "")
}
