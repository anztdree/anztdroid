package com.anztdree.anztdroid.cap.sandbox

import com.anztdree.anztdroid.core.workspace.NioFdSys
import com.anztdree.anztdroid.core.workspace.WorkspaceFileGate

/** JVM 测试里的关口(按路径的近似;手机上是 AndroidFdSys.gate)。 */
internal val JVM_GATE = WorkspaceFileGate(NioFdSys)
