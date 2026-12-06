package com.tikrec.app.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** In-memory session state shared between the service and the Compose UI. */
object RecordingBus {
    private val _sessions = MutableStateFlow<List<RecordingSession>>(emptyList())
    val sessions: StateFlow<List<RecordingSession>> = _sessions

    @Synchronized
    fun upsert(session: RecordingSession) {
        val list = _sessions.value.toMutableList()
        val index = list.indexOfFirst { it.id == session.id }
        if (index >= 0) list[index] = session else list.add(0, session)
        _sessions.value = list
    }

    @Synchronized
    fun remove(id: String) {
        _sessions.value = _sessions.value.filterNot { it.id == id }
    }

    fun get(id: String): RecordingSession? = _sessions.value.firstOrNull { it.id == id }
}
