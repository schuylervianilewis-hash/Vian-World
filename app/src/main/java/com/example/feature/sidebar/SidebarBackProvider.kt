package com.example.feature.sidebar

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle

/**
 * Same-UID IPC endpoint used by the launcher process to ask the main process to consume Back.
 * It is deliberately non-exported: no external application can use it.
 */
class SidebarBackProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        if (method != METHOD_DISPATCH_BACK) return super.call(method, arg, extras)
        val appContext = context?.applicationContext ?: return Bundle().apply {
            putBoolean(EXTRA_HANDLED, false)
        }
        val handled = try {
            SidebarWindowCoordinator.getInstance(appContext).dispatchBack()
        } catch (error: Exception) {
            com.example.core.LogKeeper.log(
                appContext,
                "SidebarBack",
                "Provider dispatch failed: ${error.javaClass.simpleName}"
            )
            false
        }
        com.example.core.LogKeeper.log(appContext, "SidebarBack", "Provider dispatch completed: handled=$handled")
        return Bundle().apply { putBoolean(EXTRA_HANDLED, handled) }
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int = 0

    companion object {
        private const val METHOD_DISPATCH_BACK = "dispatch_back"
        private const val EXTRA_HANDLED = "handled"
    }
}
