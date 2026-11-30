package com.anztdree.anztdroid

import com.anztdree.anztdroid.core.action.ActionExecutor
import com.anztdree.anztdroid.core.action.ActionRecorder
import com.anztdree.anztdroid.core.action.Origin
import com.anztdree.anztdroid.core.action.execution
import com.anztdree.anztdroid.core.safety.guard.OperationGuards
import com.anztdree.anztdroid.core.model.Part
import com.anztdree.anztdroid.core.run.record.RunSink
import com.anztdree.anztdroid.core.tool.ToolDispatcher
import com.anztdree.anztdroid.core.tool.ToolExecution

suspend fun ToolDispatcher.runAction(call: Part.ToolCall): ToolExecution =
    ActionExecutor(this, OperationGuards(), null, gate = {}, recorder = ActionRecorder(RunSink.NONE)).run(call, Origin.Model(0)).execution()
