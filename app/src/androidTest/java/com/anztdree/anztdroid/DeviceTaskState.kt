package com.anztdree.anztdroid

import androidx.test.platform.app.InstrumentationRegistry

/** Perangkat membaca status dari TaskCenter yang dipegang oleh App; TaskService hanya bertanggung jawab atas Android host. */
object DeviceTaskState {
    private val center get() = (InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as AnztdroidApp).taskState
    val state get() = center.state
    val busy get() = center.busy
    val takeoverStage get() = center.takeoverStage
    val conversationId get() = center.conversationId
    val frames get() = center.frames
    val runs get() = center.runs
    val summarizing get() = center.summarizing
    val endedRunIds get() = center.endedRunIds
    fun run(conversationId: String) = center.run(conversationId)
}
