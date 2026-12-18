package com.example.feature.settings

/**
 * Distinct result channels for child activities launched from Add Element.
 * Keep these values unique: a result from one picker must never be mistaken for a
 * saved Folder-editor transaction.
 */
internal object AddElementRequestCodes {
    const val NEW_FOLDER_EDITOR = 800
    const val PRIVACY_SECURITY_PICKER = 801
}