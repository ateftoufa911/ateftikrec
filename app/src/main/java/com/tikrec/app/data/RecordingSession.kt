package com.tikrec.app.data

import java.util.UUID

data class RecordingSession(
    val id: String = UUID.randomUUID().toString(),
    val username: String,
    val status: Status = Status.RESOLVING,
    val startedAt: Long = 0L,
    val roomId: String? = null,
    val error: String? = null,
    val savedTo: String? = null,
    val fileSize: Long = 0L,
) {
    enum class Status { RESOLVING, RECORDING, STOPPING, SAVED, ERROR }
}
