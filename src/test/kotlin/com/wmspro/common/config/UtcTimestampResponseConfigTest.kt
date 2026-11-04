package com.wmspro.common.config

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.SerializationFeature
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule
import com.fasterxml.jackson.module.kotlin.KotlinModule
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotSame
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.http.MediaType
import org.springframework.http.converter.HttpMessageConverter
import org.springframework.http.converter.StringHttpMessageConverter
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Responses to clients mark `LocalDateTime` as UTC; everything else, and every outgoing call,
 * stays as it was. Built from instants rather than wall times so it passes in any zone the test
 * JVM runs in.
 */
class UtcTimestampResponseConfigTest {

    /** The mapper CommonConfig gives every service. */
    private fun serviceMapper() = ObjectMapper().apply {
        registerModule(KotlinModule.Builder().build())
        registerModule(JavaTimeModule())
        disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
    }

    private val instant = Instant.parse("2026-11-03T14:23:54.255Z")
    private val serverTime = LocalDateTime.ofInstant(instant, ZoneId.systemDefault())

    data class Row(val createdAt: LocalDateTime, val receivedOn: LocalDate, val at: Instant)

    @Test
    @DisplayName("A LocalDateTime is written as the UTC instant it stands for, with a Z")
    fun writesUtcWithZ() {
        val json = UtcTimestampResponseConfig.withUtcTimestamps(serviceMapper())
            .writeValueAsString(Row(serverTime, LocalDate.of(2026, 11, 3), instant))

        assertEquals(
            """{"createdAt":"2026-11-03T14:23:54.255Z","receivedOn":"2026-11-03","at":"2026-11-03T14:23:54.255Z"}""",
            json,
        )
    }

    @Test
    @DisplayName("Milliseconds are always three digits, even for a time with none or with microseconds")
    fun fixedMillis() {
        val mapper = UtcTimestampResponseConfig.withUtcTimestamps(serviceMapper())
        val whole = LocalDateTime.ofInstant(Instant.parse("2026-11-03T14:00:00Z"), ZoneId.systemDefault())
        val micros = LocalDateTime.ofInstant(Instant.parse("2026-11-03T14:00:00.123456Z"), ZoneId.systemDefault())

        assertEquals("\"2026-11-03T14:00:00.000Z\"", mapper.writeValueAsString(whole))
        assertEquals("\"2026-11-03T14:00:00.123Z\"", mapper.writeValueAsString(micros))
    }

    @Test
    @DisplayName("A Z-marked time and a zone-less one read back as the same LocalDateTime, old mapper or new")
    fun readsBothForms() {
        val withZ = "\"2026-11-03T14:23:54.255Z\""
        val zoneless = "\"2026-11-03T14:23:54.255\""
        val expected = LocalDateTime.of(2026, 11, 3, 14, 23, 54, 255_000_000)

        for (mapper in listOf(serviceMapper(), UtcTimestampResponseConfig.withUtcTimestamps(serviceMapper()))) {
            assertEquals(expected, mapper.readValue(withZ, LocalDateTime::class.java))
            assertEquals(expected, mapper.readValue(zoneless, LocalDateTime::class.java))
        }
    }

    @Test
    @DisplayName("Only MVC's list changes: the shared converter, used by Feign and RestTemplate, is untouched")
    fun leavesSharedConverterAlone() {
        val shared = MappingJackson2HttpMessageConverter(serviceMapper()).apply {
            supportedMediaTypes = listOf(MediaType.APPLICATION_JSON, MediaType("application", "*+json"))
        }
        val text = StringHttpMessageConverter()
        val mvcList: MutableList<HttpMessageConverter<*>> = mutableListOf(text, shared)

        UtcTimestampResponseConfig().extendMessageConverters(mvcList)

        assertSame(text, mvcList[0])
        val replaced = mvcList[1] as MappingJackson2HttpMessageConverter
        assertNotSame(shared, replaced)
        assertEquals(shared.supportedMediaTypes, replaced.supportedMediaTypes)
        assertEquals("\"2026-11-03T14:23:54.255Z\"", replaced.objectMapper.writeValueAsString(serverTime))
        // The shared converter still writes the zone-less form other services and FreighAI receive.
        assertEquals("\"${serverTime}\"", shared.objectMapper.writeValueAsString(serverTime))
    }
}
