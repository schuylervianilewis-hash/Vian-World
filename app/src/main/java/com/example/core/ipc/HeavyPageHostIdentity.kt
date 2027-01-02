package com.example.core.ipc

/**
 * Stable identity for a Heavy page host. Page IDs are scoped to a Sidebar container,
 * not globally unique, so every host/cache/consumer key must include both dimensions.
 */
object HeavyPageHostIdentity {
    fun key(containerId: String, pageId: String): String =
        "${containerId.length}:$containerId$pageId"
}
