package com.example.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LogKeeperPrivacyTest {

    @Test
    fun redactsPhoneIpMacEmailUrlAndLocationIdentifiers() {
        val raw = "phone=+31612345678 ip=192.0.2.44 ipv6=2001:db8::1 " +
            "mac=AA:BB:CC:DD:EE:FF email=person@example.test " +
            "url=https://example.test/private/path " +
            "location=52.123456,4.654321"

        val safe = LogKeeper.sanitizeDiagnosticText(raw)

        assertTrue(safe.contains("PHONE_REDACTED") || safe.contains("phone=[REDACTED]"))
        assertTrue(safe.contains("IP_REDACTED") || safe.contains("ip=[REDACTED]"))
        assertTrue(safe.contains("MAC_REDACTED") || safe.contains("mac=[REDACTED]"))
        assertTrue(safe.contains("EMAIL_REDACTED"))
        assertTrue(safe.contains("URL_REDACTED") || safe.contains("url=[REDACTED]"))
        assertTrue(safe.contains("COORDINATES_REDACTED"))
        assertFalse(safe.contains("+31612345678"))
        assertFalse(safe.contains("192.0.2.44"))
        assertFalse(safe.contains("2001:db8::1"))
        assertFalse(safe.contains("AA:BB:CC:DD:EE:FF"))
        assertFalse(safe.contains("person@example.test"))
        assertFalse(safe.contains("https://example.test"))
        assertFalse(safe.contains("52.123456"))
    }

    @Test
    fun preservesDiagnosticDatesTimesAndOrdinaryMeasurements() {
        val raw = "date=2026-12-28 time=01:12:34 durationMs=1234 cpuPct=4.2 pssKB=45678"
        val safe = LogKeeper.sanitizeDiagnosticText(raw)

        assertTrue(safe.contains("2026-12-28"))
        assertTrue(safe.contains("01:12:34"))
        assertTrue(safe.contains("durationMs=1234"))
        assertTrue(safe.contains("cpuPct=4.2"))
        assertTrue(safe.contains("pssKB=45678"))
    }

    @Test
    fun redactsUnlabelledPhoneNumbers() {
        val raw = "diagnostic callback included +31 6 1234 5678 by mistake"
        val safe = LogKeeper.sanitizeDiagnosticText(raw)
        assertFalse(safe.contains("+31 6 1234 5678"))
        assertTrue(safe.contains("PHONE_REDACTED"))
    }
}
