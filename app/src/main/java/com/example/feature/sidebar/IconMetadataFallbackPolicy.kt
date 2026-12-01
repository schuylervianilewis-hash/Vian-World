package com.example.feature.sidebar

internal object IconMetadataFallbackPolicy {
    fun shouldDecodeGenericMetadataPath(elementId: String, metadataType: String): Boolean {
        return !elementId.startsWith("link:") && metadataType != "link"
    }
}
