package com.example.core

import org.junit.Assert.assertEquals
import org.junit.Test

class FaviconFetcherTest {
    @Test
    fun parsesDeclaredIconsAndResolvesRelativeUrls() {
        val html = """
            <html><head>
              <link rel="manifest" href="/site.webmanifest">
              <link rel="shortcut icon" href="/assets/favicon.png">
              <link rel='apple-touch-icon' href='../icons/touch.png'>
              <link rel="stylesheet" href="/style.css">
            </head></html>
        """.trimIndent()
        assertEquals(
            listOf("https://example.com/assets/favicon.png", "https://example.com/icons/touch.png"),
            FaviconFetcher.parseIconCandidates(html, "https://example.com/app/page.html")
        )
    }

    @Test
    fun ignoresNonIconRelationsAndUnsafeSchemes() {
        val html = """
            <link rel="stylesheet" href="https://example.com/site.css">
            <link rel="icon" href="javascript:alert(1)">
            <link rel="apple-touch-icon-precomposed" href="//cdn.example.com/touch.png">
        """.trimIndent()
        assertEquals(
            listOf("https://cdn.example.com/touch.png"),
            FaviconFetcher.parseIconCandidates(html, "https://example.com/")
        )
    }

    @Test
    fun acceptsRelationTokensInAnyOrderAndDecodesAmpersands() {
        val html = """<link href="/favicon.ico?a=1&amp;b=2" rel="alternate icon">"""
        assertEquals(
            listOf("https://example.com/favicon.ico?a=1&b=2"),
            FaviconFetcher.parseIconCandidates(html, "https://example.com/path")
        )
    }
}
