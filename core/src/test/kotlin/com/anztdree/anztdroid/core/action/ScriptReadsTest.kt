package com.anztdree.anztdroid.core.action

import com.anztdree.anztdroid.core.safety.gate.ConfirmationGate
import com.anztdree.anztdroid.core.safety.guard.OperationGuards
import com.anztdree.anztdroid.core.model.Part
import com.anztdree.anztdroid.core.run.record.RunSink
import com.anztdree.anztdroid.core.screen.uistate.UiElement
import com.anztdree.anztdroid.core.tool.FakeScreen
import com.anztdree.anztdroid.core.cap.web.SCRIPT_MAX_READS
import com.anztdree.anztdroid.core.tool.ScriptWebPort
import com.anztdree.anztdroid.core.tool.execute
import com.anztdree.anztdroid.core.cap.web.FakeWebPort
import com.anztdree.anztdroid.core.cap.web.ScriptRun
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import com.anztdree.anztdroid.core.testing.WEB_SCRIPT_TOOL
import com.anztdree.anztdroid.core.assembly.toolDispatcher

class ScriptReadsTest {
    @Test fun pollingAnUnchangedPageNeitherStopsTheTaskNorLeaks() = runTest {
        val web = FakeWebPort().apply { elements = listOf(UiElement("@e1", "button", "搜索", 540, 120, listOf(0, 0, 999, 100), "#go", true, false, false)) }
        val port = ScriptWebPort(web) { b ->
            repeat(SCRIPT_MAX_READS) { b.call("snapshot", JsonObject(emptyMap())) }
            ScriptRun.Done("\"done\"")
        }
        val tools = toolDispatcher(FakeScreen(), web = port)
        tools.execute(Part.ToolCall("n", "web_navigate", """{"url":"https://shop.example.com/"}"""))
        val guards = OperationGuards()
        val executor = ActionExecutor(tools, guards, ConfirmationGate(), gate = {}, recorder = ActionRecorder(RunSink.NONE))

        val script = executor.run(Part.ToolCall("s", WEB_SCRIPT_TOOL, """{"code":"poll"}"""), Origin.Model(1))
        assertTrue("$script", script is ActionOutcome.Ran)
        assertNull(guards.stop)
        val reads = (script as ActionOutcome.Ran).after.filter { it.code == "read_loop" }
        assertTrue("脚本里的重读要提醒", reads.isNotEmpty())
        assertTrue(script.verdicts.all { it.severity == com.anztdree.anztdroid.core.safety.guard.Severity.Warn })

        val later = (2..5).map { executor.run(Part.ToolCall("m$it", "phone_list_elements", "{}"), Origin.Model(it)) as ActionOutcome.Ran }
        assertEquals(emptyList<String>(), later.flatMap { o -> o.verdicts.map { it.code } }.filter { it == "read_loop" })
        assertNull(guards.stop)
    }
}
