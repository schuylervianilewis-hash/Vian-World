package com.example.feature.sidebar

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle

/**
 * Routes post-restore favicon recovery into the resident default process so the disposable
 * :heavy process can finish its restore Activity without owning the network work.
 */
class SidebarFaviconRecoveryProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        if (method != METHOD_SCHEDULE_RECOVERY) return super.call(method, arg, extras)
        val appContext = context?.applicationContext ?: return Bundle().apply {
            putBoolean(EXTRA_SCHEDULED, false)
        }
        val scheduled = runCatching {
            ElementMetadataStore.scheduleMissingSiteFaviconRecovery(appContext)
            true
        }.getOrDefault(false)
        return Bundle().apply { putBoolean(EXTRA_SCHEDULED, scheduled) }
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
        private const val METHOD_SCHEDULE_RECOVERY = "schedule_missing_site_favicons"
        private const val EXTRA_SCHEDULED = "scheduled"
    }
}
