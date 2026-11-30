package com.anztdree.anztdroid.proactive

import com.anztdree.anztdroid.core.proactive.LearnLevel
import org.junit.Assert.assertEquals
import org.junit.Test

class ProactiveRuntimeGateTest {
    @Test fun tasksReadNoticesOnlyWhenEverySwitchIsOnAndTheLevelAllowsIt() {
        for (proactive in listOf(true, false)) for (digest in listOf(true, false)) for (level in LearnLevel.entries) {
            val expected = proactive && digest && level != LearnLevel.Conservative
            assertEquals("$proactive $digest $level", expected, ProactiveRuntime.tasksMayReadNotices(proactive, digest, level))
        }
    }
}
