package com.example.feature.sidebar

/**
 * Bounded retry policy for restoring the selected ViewPager2 page after a cached Sidebar reopen.
 * A hidden ViewPager can defer holder creation until several visible animation frames have passed.
 */
internal object SidebarPageActivationRetryPolicy {
    const val MAX_RETRIES = 12

    fun shouldRetry(
        found: Boolean,
        retry: Int,
        windowActive: Boolean,
        disposed: Boolean
    ): Boolean = windowActive && !disposed && !found && retry < MAX_RETRIES
}
