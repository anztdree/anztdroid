package com.anztdree.anztdroid.core.cap.transcribe

import com.anztdree.anztdroid.core.tool.AgentTool

internal object TranscribeGroup {
    val tools: List<AgentTool> = listOf(AudioTranscribe)
}
