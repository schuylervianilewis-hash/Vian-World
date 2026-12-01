package com.example.core.ipc

import org.junit.Assert.assertEquals
import org.junit.Test

class SidebarBackCommandTest {
    @Test
    fun heavyPageBackCommandRoundTripsThroughIpcSerialization() {
        val command = HeavyCommand(
            commandId = "back_test_page_1",
            type = HeavyCommandType.DISPATCH_PAGE_BACK,
            targetId = "page_1",
            payload = mapOf("pageId" to "page_1")
        )
        val decoded = HeavyCommand.fromJson(command.toJson())
        assertEquals(HeavyCommandType.DISPATCH_PAGE_BACK, decoded.type)
        assertEquals("page_1", decoded.targetId)
        assertEquals("page_1", decoded.payload["pageId"])
    }
}
