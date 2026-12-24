package com.example.feature.element

import java.util.UUID

/**
 * Stable identity wrapper for a Sidebar placement whose action ID is shared by multiple
 * placements (for example app:com.example.reader or system:torch).
 *
 * Dispatch and metadata continue to use the underlying ID; lock/edit/icon persistence use
 * the wrapper so two placements of the same action can be controlled independently.
 */
object SidebarElementInstanceId {
    private const val PREFIX = "instance:"

    fun isWrapped(id: String): Boolean =
        id.startsWith(PREFIX) && id.split(":", limit = 3).size == 3

    fun unwrap(id: String): String =
        if (isWrapped(id)) id.split(":", limit = 3)[2] else id

    fun isAlreadyUnique(id: String): Boolean {
        if (isWrapped(id)) return true
        val type = id.substringBefore(':')
        return type in setOf("folder", "link", "spacer", "widget", "popup_widget", "pwa", "quick_call") ||
            id.startsWith("system:test_notes:note_")
    }

    fun create(id: String): String {
        if (id.isBlank() || isAlreadyUnique(id)) return id
        return "$PREFIX${UUID.randomUUID()}:$id"
    }
}
