package com.anztdree.anztdroid.core.run

enum class RunOrigin { Ui, Channel, Trigger, Mcp, Child }

enum class Attendance { Present, Reachable, Unattended }

data class RunProvenance(
    val origin: RunOrigin = RunOrigin.Ui,
    val attendance: Attendance = Attendance.Present,
)
