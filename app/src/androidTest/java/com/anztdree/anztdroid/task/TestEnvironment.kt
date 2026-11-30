package com.anztdree.anztdroid.task

import androidx.test.platform.app.InstrumentationRegistry

internal val testTasks: TaskEnvironment
    get() = TaskEnvironment.of(InstrumentationRegistry.getInstrumentation().targetContext)
