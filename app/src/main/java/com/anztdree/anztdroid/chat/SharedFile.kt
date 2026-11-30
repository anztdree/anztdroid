package com.anztdree.anztdroid.chat

import kotlinx.serialization.Serializable

@Serializable
data class SharedFile(val name: String, val size: Long, val savedAs: String, val uri: String, val sha256: String? = null)
