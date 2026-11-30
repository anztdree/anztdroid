package com.anztdree.anztdroid.core.cap.video

import com.anztdree.anztdroid.core.tool.AgentTool

internal object VideoGroup {
    val tools: List<AgentTool> = listOf(VideoFrames, VideoInfoTool, VideoSave(ask = true), VideoGenerate)
}
