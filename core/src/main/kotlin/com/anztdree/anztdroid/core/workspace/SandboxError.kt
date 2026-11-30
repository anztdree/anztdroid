package com.anztdree.anztdroid.core.workspace

class SandboxError(val code: String, message: String, val recoverable: Boolean = false) : Exception(message)
