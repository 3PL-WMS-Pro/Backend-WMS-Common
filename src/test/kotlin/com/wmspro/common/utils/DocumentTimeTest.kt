package com.wmspro.common.utils

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class DocumentTimeTest {

    private fun serverTime(utc: String) = LocalDateTime.ofInstant(Instant.parse(utc), ZoneId.systemDefault())

    @Test
    @DisplayName("A stored time reads as UAE wall time: GIN-2026-000580, saved 14:23 UTC, was made at 18:23")
    fun convertsToUae() {
        assertEquals(LocalDateTime.of(2026, 11, 3, 18, 23, 54), DocumentTime.local(serverTime("2026-11-03T14:23:54Z")))
    }

    @Test
    @DisplayName("After 8 PM UTC it is already the next day in Dubai")
    fun crossesMidnight() {
        assertEquals(LocalDateTime.of(2026, 11, 4, 1, 0), DocumentTime.local(serverTime("2026-11-03T21:00:00Z")))
    }

    @Test
    @DisplayName("A received date stored at midnight UTC keeps its calendar day")
    fun keepsPickedDate() {
        assertEquals(LocalDateTime.of(2026, 11, 3, 4, 0).toLocalDate(), DocumentTime.local(serverTime("2026-11-03T00:00:00Z")).toLocalDate())
    }

    @Test
    @DisplayName("Null stays null")
    fun nullStaysNull() {
        val missing: LocalDateTime? = null
        assertNull(DocumentTime.local(missing))
    }

    @Test
    @DisplayName("now() is the current UAE wall time")
    fun nowIsUae() {
        val expected = LocalDateTime.now(ZoneId.of("Asia/Dubai"))
        assertTrue(Duration.between(expected, DocumentTime.now()).abs() < Duration.ofSeconds(5))
    }
}
