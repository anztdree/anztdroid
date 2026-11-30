package com.anztdree.anztdroid.task

import com.anztdree.anztdroid.core.agent.FailKind
import com.anztdree.anztdroid.core.agent.TaskState
import com.anztdree.anztdroid.settings.ProviderConfig
import com.anztdree.anztdroid.settings.Provider
import org.junit.Assert.assertEquals
import org.junit.Test

class RetestHintTest {
    private val untested = Provider("p1", "Local", ProviderConfig.Kind.OpenAiCompat, "http://127.0.0.1:8000/v1", models = emptyList())
    private val hint = { name: String -> "retest $name" }

    @Test fun modelFailureWithUntestedMainPointsToRetest() {
        val end = RetestHint.apply(TaskState.Failed("找不到该模型。", FailKind.Model), untested, hint)
        assertEquals(TaskState.Failed("找不到该模型。\nretest Local", FailKind.Model), end)
    }

    @Test fun otherEndsStayAsTheyAre() {
        val model = TaskState.Failed("找不到该模型。", FailKind.Model)
        assertEquals(model, RetestHint.apply(model, null, hint))
        val guard = TaskState.Failed("已安全停止。", FailKind.Guard)
        assertEquals(guard, RetestHint.apply(guard, untested, hint))
        assertEquals(TaskState.Cancelled, RetestHint.apply(TaskState.Cancelled, untested, hint))
    }
}
