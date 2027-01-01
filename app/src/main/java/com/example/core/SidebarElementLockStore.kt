package com.example.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.fossify.commons.helpers.ensureBackgroundThread
import shura.home.helpers.AppLockManager
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import com.example.core.ipc.HeavyConnectionListener
import com.example.core.ipc.HeavyProcessConnectionManager

/**
 * Shared lock store backed by SidebarHomeElementProvider. Room is queried only in the provider's
 * resident process; Launcher and Sidebar processes never rely on stale cross-process Room caches.
 */
object SidebarElementLockStore {
    @Volatile
    private var lockedKeysProviderForTestsOverride: ((Context) -> Set<String>)? = null

    internal fun setLockedKeysProviderForTests(provider: ((Context) -> Set<String>)?) {
        lockedKeysProviderForTestsOverride = provider
    }

    private fun providerUri(context: Context): Uri =
        Uri.parse("content://" + context.packageName + ".sidebar.elements")

    private fun call(context: Context, method: String, extras: Bundle? = null): Bundle {
        return context.contentResolver.call(providerUri(context), method, null, extras)
            ?: throw IllegalStateException("Sidebar lock provider returned no response")
    }

    fun isLocked(context: Context, elementId: String): Boolean {
        return call(
            context,
            SidebarHomeElementProvider.METHOD_IS_ELEMENT_LOCKED,
            Bundle().apply { putString(SidebarHomeElementProvider.KEY_ELEMENT_ID, elementId) }
        ).getBoolean(SidebarHomeElementProvider.KEY_LOCKED, false)
    }

    fun setLocked(context: Context, elementId: String, title: String, locked: Boolean): Boolean {
        return call(
            context,
            SidebarHomeElementProvider.METHOD_SET_ELEMENT_LOCK,
            Bundle().apply {
                putString(SidebarHomeElementProvider.KEY_ELEMENT_ID, elementId)
                putString(SidebarHomeElementProvider.KEY_TITLE, title)
                putBoolean(SidebarHomeElementProvider.KEY_LOCKED, locked)
            }
        ).getBoolean(SidebarHomeElementProvider.KEY_SUCCESS, false)
    }

    private fun getLockedKeys(context: Context): Set<String> {
        lockedKeysProviderForTestsOverride?.let { return it(context) }
        return call(context, SidebarHomeElementProvider.METHOD_GET_LOCKED_ELEMENT_KEYS)
            .getStringArrayList(SidebarHomeElementProvider.KEY_LOCKED_KEYS)
            .orEmpty()
            .toSet()
    }

    private fun folderChildren(elementId: String): List<String> {
        val canonicalId = com.example.feature.element.SidebarElementInstanceId.unwrap(elementId)
        if (!canonicalId.startsWith("folder:")) return emptyList()
        return try {
            val json = canonicalId.split(":", limit = 3).getOrNull(2) ?: return emptyList()
            val array = org.json.JSONObject(json).optJSONArray("items") ?: return emptyList()
            (0 until array.length()).mapNotNull { index ->
                array.optString(index).takeIf { it.isNotBlank() }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun containsLockedElementRecursive(
        elementId: String,
        lockedKeys: Set<String>,
        visited: MutableSet<String>
    ): Boolean {
        if (!visited.add(elementId)) return false
        if (AppLockManager.getSidebarElementLockKey(elementId) in lockedKeys) return true
        return folderChildren(elementId).any { child ->
            containsLockedElementRecursive(child, lockedKeys, visited)
        }
    }

    fun containsLockedElement(context: Context, elementId: String): Boolean {
        return try {
            containsLockedElementRecursive(elementId, getLockedKeys(context), mutableSetOf())
        } catch (_: Exception) {
            true
        }
    }

    fun findLockedOrContainingLockedElements(context: Context, elementIds: List<String>): Set<String> {
        if (elementIds.isEmpty()) return emptySet()
        return try {
            runBlocking(Dispatchers.IO) {
                val lockedKeys = getLockedKeys(context)
                elementIds.filter { containsLockedElementRecursive(it, lockedKeys, mutableSetOf()) }.toSet()
            }
        } catch (_: Exception) {
            elementIds.toSet()
        }
    }

    fun containsLockedElementBlocking(context: Context, elementId: String): Boolean {
        return try { runBlocking(Dispatchers.IO) { containsLockedElement(context, elementId) } }
        catch (_: Exception) { true }
    }

    private fun hasLockedContentMutation(
        oldId: String,
        newId: String,
        lockedKeys: Set<String>,
        visited: MutableSet<String>
    ): Boolean {
        if (!visited.add(oldId)) return false
        if (AppLockManager.getSidebarElementLockKey(oldId) in lockedKeys) return oldId != newId
        val oldChildren = folderChildren(oldId)
        if (oldChildren.isEmpty()) return false
        val newChildren = folderChildren(newId)
        oldChildren.forEachIndexed { index, oldChild ->
            if (containsLockedElementRecursive(oldChild, lockedKeys, mutableSetOf())) {
                val childKey = AppLockManager.getSidebarElementLockKey(oldChild)
                val newIndex = newChildren.indexOfFirst {
                    AppLockManager.getSidebarElementLockKey(it) == childKey
                }
                if (newIndex != index) return true
                val newChild = newChildren.getOrNull(index) ?: return true
                if (hasLockedContentMutation(oldChild, newChild, lockedKeys, visited)) return true
            }
        }
        return false
    }

    fun hasLockedElementMutation(
        context: Context,
        originalIds: List<String>,
        updatedIds: List<String>
    ): Boolean {
        return try {
            val lockedKeys = runBlocking(Dispatchers.IO) { getLockedKeys(context) }
            originalIds.forEachIndexed { index, oldId ->
                if (containsLockedElementRecursive(oldId, lockedKeys, mutableSetOf())) {
                    val lockKey = AppLockManager.getSidebarElementLockKey(oldId)
                    val newIndex = updatedIds.indexOfFirst {
                        AppLockManager.getSidebarElementLockKey(it) == lockKey
                    }
                    if (newIndex != index) return true
                    val newId = updatedIds.getOrNull(index) ?: return true
                    if (hasLockedContentMutation(oldId, newId, lockedKeys, mutableSetOf())) return true
                }
            }
            // Also reject insertion into a new/different container; checking only the
            // original list allowed an already-locked element to be copied elsewhere.
            updatedIds.forEachIndexed { index, newId ->
                if (!containsLockedElementRecursive(newId, lockedKeys, mutableSetOf())) return@forEachIndexed
                val newKey = AppLockManager.getSidebarElementLockKey(newId)
                val oldIndex = originalIds.indexOfFirst {
                    AppLockManager.getSidebarElementLockKey(it) == newKey
                }
                if (oldIndex != index) return true
                val oldId = originalIds.getOrNull(index) ?: return true
                if (hasLockedContentMutation(oldId, newId, lockedKeys, mutableSetOf())) return true
            }
            false
        } catch (_: Exception) {
            true
        }
    }


    private class LockOverlayReceiverState(
        context: Context,
        private val hostView: android.widget.FrameLayout,
        private val overlay: android.widget.FrameLayout,
        private val elementId: String
    ) : android.view.View.OnAttachStateChangeListener {
        private val appContext = context.applicationContext
        private var registered = false
        private val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == com.example.feature.sidebar.SidebarElementLaunchActivity.ACTION_ELEMENT_AUTHENTICATED &&
                    intent.getStringExtra(com.example.feature.sidebar.SidebarElementLaunchActivity.EXTRA_ELEMENT_ID) == elementId
                ) {
                    if (overlay.parent === hostView) hostView.removeView(overlay)
                }
            }
        }

        fun registerIfNeeded() {
            if (registered) return
            try {
                androidx.core.content.ContextCompat.registerReceiver(
                    appContext,
                    receiver,
                    android.content.IntentFilter(com.example.feature.sidebar.SidebarElementLaunchActivity.ACTION_ELEMENT_AUTHENTICATED),
                    androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
                )
                registered = true
            } catch (_: Exception) {
            }
        }

        override fun onViewAttachedToWindow(view: android.view.View) {
            registerIfNeeded()
        }

        override fun onViewDetachedFromWindow(view: android.view.View) {
            if (registered) {
                try { appContext.unregisterReceiver(receiver) } catch (_: Exception) { }
                registered = false
            }
        }
    }

    /** Shields a live Android widget while its Sidebar element is locked. */
    fun installWidgetInteractionGuard(
        context: Context,
        hostView: android.widget.FrameLayout,
        elementId: String,
        title: String,
        containerId: String
    ) {
        val overlayTag = "sidebar-lock-overlay:" + elementId
        var overlay = (0 until hostView.childCount)
            .map { hostView.getChildAt(it) }
            .firstOrNull { it.contentDescription == overlayTag } as? android.widget.FrameLayout

        if (overlay == null) {
            overlay = android.widget.FrameLayout(context).apply {
                contentDescription = overlayTag
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                isClickable = true
                isLongClickable = true
                setOnClickListener { }
                setOnLongClickListener { true }
            }
            hostView.addView(
                overlay,
                android.widget.FrameLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
        }

        val activeOverlay = overlay ?: return
        ensureBackgroundThread {
            val locked = try { isLocked(context, elementId) } catch (_: Exception) { true }
            Handler(Looper.getMainLooper()).post {
                if (!locked) {
                    if (activeOverlay.parent === hostView) hostView.removeView(activeOverlay)
                    return@post
                }

                activeOverlay.setOnClickListener {
                    try {
                        context.startActivity(
                            Intent(context, com.example.feature.sidebar.SidebarElementLaunchActivity::class.java)
                                .putExtra(com.example.feature.sidebar.SidebarElementLaunchActivity.EXTRA_ELEMENT_ID, elementId)
                                .putExtra(com.example.feature.sidebar.SidebarElementLaunchActivity.EXTRA_ELEMENT_TITLE, title)
                                .putExtra(com.example.feature.sidebar.SidebarElementLaunchActivity.EXTRA_CONTAINER_ID, containerId)
                                .putExtra(com.example.feature.sidebar.SidebarElementLaunchActivity.EXTRA_AUTH_ONLY, true)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    } catch (_: Exception) {
                        Toast.makeText(context, "Unable to authenticate this widget", Toast.LENGTH_SHORT).show()
                    }
                }
                activeOverlay.setOnLongClickListener {
                    com.example.feature.sidebar.SidebarActionMenuHelper.showForElement(
                        anchorView = activeOverlay,
                        elementId = elementId,
                        elementTitle = title,
                        items = emptyList()
                    )
                    true
                }

                val receiverState = activeOverlay.tag as? LockOverlayReceiverState
                    ?: LockOverlayReceiverState(context, hostView, activeOverlay, elementId).also {
                        activeOverlay.tag = it
                        activeOverlay.addOnAttachStateChangeListener(it)
                    }
                receiverState.registerIfNeeded()
            }
        }
    }

    fun isLockedBlocking(context: Context, elementId: String): Boolean {
        return try { runBlocking(Dispatchers.IO) { isLocked(context, elementId) } }
        catch (_: Exception) { true }
    }

    fun dispatchClickIfLocked(
        context: Context,
        elementId: String,
        title: String,
        containerId: String = "sidebar",
        closeSidebar: Boolean = false,
        onLocked: () -> Unit = {},
        onUnlocked: () -> Unit
    ) {
        ensureBackgroundThread {
            val locked = try { isLocked(context, elementId) } catch (_: Exception) { true }
            Handler(Looper.getMainLooper()).post {
                if (locked) {
                    onLocked()
                    // SidebarElementLaunchActivity runs in :heavy. Acquire the Main-owned
                    // connection before launching it so its typed close/release callbacks
                    // are registered even when no other Heavy page or mini-app is active.
                    val consumerTag = "locked_sidebar_launch_" + UUID.randomUUID().toString()
                    val connectionManager = HeavyProcessConnectionManager.getInstance(context)
                    val mainHandler = Handler(Looper.getMainLooper())
                    val launchStarted = AtomicBoolean(false)
                    var listener: HeavyConnectionListener? = null
                    var launchActivity: (() -> Unit)? = null
                    val timeout = Runnable {
                        if (launchStarted.compareAndSet(false, true)) {
                            listener?.let(connectionManager::removeListener)
                            connectionManager.releaseConsumer(consumerTag, reason = "locked_activity_connect_timeout")
                            Toast.makeText(context, "Unable to start secure Sidebar launch", Toast.LENGTH_SHORT).show()
                            LogKeeper.log(context, "SidebarElementLock", "HEAVY_CONNECT_TIMEOUT element=$elementId")
                        }
                    }
                    launchActivity = {
                        if (launchStarted.compareAndSet(false, true)) {
                            mainHandler.removeCallbacks(timeout)
                            listener?.let(connectionManager::removeListener)
                            try {
                                context.startActivity(
                                    Intent(context, com.example.feature.sidebar.SidebarElementLaunchActivity::class.java)
                                        .putExtra(com.example.feature.sidebar.SidebarElementLaunchActivity.EXTRA_ELEMENT_ID, elementId)
                                        .putExtra(com.example.feature.sidebar.SidebarElementLaunchActivity.EXTRA_ELEMENT_TITLE, title)
                                        .putExtra(com.example.feature.sidebar.SidebarElementLaunchActivity.EXTRA_CONTAINER_ID, containerId)
                                        .putExtra(com.example.feature.sidebar.SidebarElementLaunchActivity.EXTRA_CLOSE_SIDEBAR, closeSidebar)
                                        .putExtra(com.example.feature.sidebar.SidebarElementLaunchActivity.EXTRA_HEAVY_CONSUMER_TAG, consumerTag)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            } catch (error: Exception) {
                                connectionManager.releaseConsumer(consumerTag, reason = "locked_activity_start_failed")
                                Toast.makeText(context, "Unable to authenticate this Sidebar element", Toast.LENGTH_SHORT).show()
                                LogKeeper.logError(context, "SidebarElementLock", "Unable to start locked launch Activity for $elementId", error)
                            }
                        }
                    }
                    val connectionListener = object : HeavyConnectionListener {
                        override fun onConnected() {
                            mainHandler.post { launchActivity?.invoke() }
                        }

                        override fun onHeavyProcessDied() {
                            mainHandler.post { timeout.run() }
                        }
                    }
                    listener = connectionListener
                    connectionManager.addListener(connectionListener)
                    connectionManager.acquireConsumer(consumerTag, reason = "locked_sidebar_element:$elementId")
                    if (connectionManager.state == com.example.core.ipc.ConnectionState.CONNECTED) {
                        launchActivity?.invoke()
                    } else {
                        mainHandler.postDelayed(timeout, 15_000L)
                    }
                } else {
                    onUnlocked()
                }
            }
        }
    }
}
