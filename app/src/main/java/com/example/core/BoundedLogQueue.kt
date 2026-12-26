package com.example.core

/**
 * Small bounded FIFO used by Log Keeper. Oldest ordinary diagnostics are discarded
 * when the queue is full so logging can never grow memory without bound.
 */
internal class BoundedLogQueue<T>(private val capacity: Int) {
    private val entries = ArrayDeque<T>()
    var droppedCount: Long = 0
        private set

    init {
        require(capacity > 0)
    }

    @Synchronized
    fun offer(value: T) {
        if (entries.size >= capacity) {
            entries.removeFirst()
            droppedCount += 1
        }
        entries.addLast(value)
    }

    @Synchronized
    fun poll(): T? = if (entries.isEmpty()) null else entries.removeFirst()

    @Synchronized
    fun size(): Int = entries.size

    @Synchronized
    fun consumeDroppedCount(): Long {
        val count = droppedCount
        droppedCount = 0
        return count
    }

    @Synchronized
    fun clear() {
        entries.clear()
        droppedCount = 0
    }
}
