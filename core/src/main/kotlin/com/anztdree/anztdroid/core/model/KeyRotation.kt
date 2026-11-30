package com.anztdree.anztdroid.core.model

data class KeyRejection(val status: Int, val retryAfterMs: Long?)

/**
 */
suspend fun <T> withKeyRotation(
    nextKey: () -> String?,
    rejected: ((key: String, retryAfterMs: Long?, status: Int) -> Unit)?,
    rejectionOf: (T) -> KeyRejection?,
    send: suspend (String?) -> T,
): T {
    var key = nextKey()
    val attempted = mutableSetOf(key)
    while (true) {
        val result = send(key)
        val rejection = rejectionOf(result) ?: return result
        if (key == null || rejected == null) return result
        rejected(key, rejection.retryAfterMs, rejection.status)
        val next = nextKey()
        if (next.isNullOrBlank() || !attempted.add(next)) return result
        key = next
    }
}

internal suspend fun requestWithKeyRotation(
    nextKey: () -> String?,
    rejected: ((String, Long?, Int) -> Unit)?,
    send: suspend (String?) -> RawResponse,
): RawResponse = withKeyRotation(nextKey, rejected, { response ->
    if (response.status in REJECTED_KEY_STATUSES) {
        KeyRejection(response.status, HttpSupport.retryAfterMs(response.retryAfter, response.body))
    } else null
}, send)

/**
 */
fun keyRejectionOf(error: Throwable): KeyRejection? = generateSequence(error) { it.cause }
    .take(MAX_CAUSE_DEPTH)
    .firstNotNullOfOrNull { cause ->
        when (cause) {
            is ModelError.RateLimited -> KeyRejection(429, cause.retryAfterMs)
            is ModelError.Auth -> KeyRejection(401, null)
            is ModelError.Server -> cause.status.takeIf { it in REJECTED_KEY_STATUSES }?.let { KeyRejection(it, null) }
            else -> null
        }
    }

private val REJECTED_KEY_STATUSES = setOf(401, 403, 429)
private const val MAX_CAUSE_DEPTH = 8
