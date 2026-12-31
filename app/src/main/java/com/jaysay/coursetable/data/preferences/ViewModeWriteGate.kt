package com.jaysay.coursetable.data.preferences

/** Main-thread request identities: an old completion must never undo a newer selection. */
internal class ViewModeWriteGate {
    private var serial = 0L
    private val latest = mutableMapOf<Any, Long>()

    fun begin(tableKey: Any): Long = (++serial).also { latest[tableKey] = it }
    fun isCurrent(tableKey: Any, request: Long): Boolean = latest[tableKey] == request
    fun finish(tableKey: Any, request: Long): Boolean {
        if (!isCurrent(tableKey, request)) return false
        latest.remove(tableKey)
        return true
    }
    fun discard(tableKey: Any) { latest.remove(tableKey) }
    fun invalidateAll() { latest.clear() }
}
