package com.example.feature.sidebar

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IconMetadataFallbackPolicyTest {
    @Test
    fun linkMetadataNeverUsesGenericIconPathFallback() {
        assertFalse(IconMetadataFallbackPolicy.shouldDecodeGenericMetadataPath("link:abc", "link"))
        assertFalse(IconMetadataFallbackPolicy.shouldDecodeGenericMetadataPath("link:abc", ""))
        assertFalse(IconMetadataFallbackPolicy.shouldDecodeGenericMetadataPath("legacy-id", "link"))
    }

    @Test
    fun appAndPwaMetadataKeepGenericIconPathFallback() {
        assertTrue(IconMetadataFallbackPolicy.shouldDecodeGenericMetadataPath("app:com.example", "app"))
        assertTrue(IconMetadataFallbackPolicy.shouldDecodeGenericMetadataPath("pwa:abc", "pwa"))
    }
}
