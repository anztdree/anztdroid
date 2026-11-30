package com.anztdree.anztdroid.core.general

import com.anztdree.anztdroid.core.tool.AgentTool

internal object GeneralGroup {
    val tools: List<AgentTool> = listOf(
        Wait, ViewPastScreens, ViewUserScreen, AskUser, RequestConfirmation, HandToUser, HandleObstacle, EndNotDone,
        KnowledgeSearch, KnowledgeRead, SkillSearch, SkillRead, SkillSave, MemorySearch, MemorySave, MemoryEdit, ProfileEdit, HistoryRead, NoticesRead, WebSearchTool, ScheduleTask, SpawnAgent,
        TaskMemorySearch, TaskMemoryTimeline, TaskMemoryStepRead,
        com.anztdree.anztdroid.core.self.SettingsList, com.anztdree.anztdroid.core.self.SettingsSet,
    ) + com.anztdree.anztdroid.core.self.SelfGroup.tools
}
