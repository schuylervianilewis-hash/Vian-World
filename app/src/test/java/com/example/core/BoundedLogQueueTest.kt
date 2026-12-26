package com.example.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BoundedLogQueueTest {
    @Test
    fun queueDropsOldestWhenCapacityIsReached() {
        val queue = BoundedLogQueue<Int>(3)
        queue.offer(1)
        queue.offer(2)
        queue.offer(3)
        queue.offer(4)

        assertEquals(3, queue.size())
        assertEquals(2, queue.poll())
        assertEquals(3, queue.poll())
        assertEquals(4, queue.poll())
        assertNull(queue.poll())
        assertEquals(1L, queue.consumeDroppedCount())
        assertEquals(0L, queue.consumeDroppedCount())
    }

    @Test
    fun clearResetsEntriesAndDropCount() {
        val queue = BoundedLogQueue<Int>(1)
        queue.offer(1)
        queue.offer(2)
        queue.clear()

        assertEquals(0, queue.size())
        assertEquals(0L, queue.droppedCount)
        assertNull(queue.poll())
    }
}
