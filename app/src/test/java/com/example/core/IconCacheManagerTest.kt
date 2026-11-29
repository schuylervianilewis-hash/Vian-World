package com.example.core

import org.junit.Assert.assertEquals
import org.junit.Test

class IconCacheManagerTest {
    @Test
    fun sampleSizeBoundsTheLargestDimensionEvenForPanoramicIcons() {
        assertEquals(128, IconCacheManager.calculateSampleSize(12_000, 80, 48))
        assertEquals(128, IconCacheManager.calculateSampleSize(80, 12_000, 48))
        assertEquals(1, IconCacheManager.calculateSampleSize(48, 48, 48))
    }

    @Test
    fun fitDimensionsPreserveAspectRatioAndCenterTheImage() {
        assertEquals(
            IconCacheManager.IconFitDimensions(width = 100, height = 50, left = 0f, top = 25f),
            IconCacheManager.calculateFitDimensions(400, 200, 100)
        )
        assertEquals(
            IconCacheManager.IconFitDimensions(width = 25, height = 100, left = 37.5f, top = 0f),
            IconCacheManager.calculateFitDimensions(100, 400, 100)
        )
    }
}
