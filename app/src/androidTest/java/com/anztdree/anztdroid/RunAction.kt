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

/** 设备测试里直接做一个工具调用:和产品一样经执行入口(不配确认关卡,不等锁屏)。 */
suspend fun ToolDispatcher.runAction(call: Part.ToolCall): ToolExecution =
    ActionExecutor(this, OperationGuards(), null, gate = {}, recorder = ActionRecorder(RunSink.NONE)).run(call, Origin.Model(0)).execution()
