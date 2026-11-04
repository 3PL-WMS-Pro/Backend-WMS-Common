package com.wmspro.common.config

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.SpringBootConfiguration
import org.springframework.boot.autoconfigure.ImportAutoConfiguration
import org.springframework.boot.autoconfigure.http.HttpMessageConvertersAutoConfiguration
import org.springframework.boot.autoconfigure.web.client.RestTemplateAutoConfiguration
import org.springframework.boot.autoconfigure.web.servlet.DispatcherServletAutoConfiguration
import org.springframework.boot.autoconfigure.web.servlet.WebMvcAutoConfiguration
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.content
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.client.RestTemplate
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * The services' real wiring: Boot's HttpMessageConverters and WebMvc auto-configuration, with
 * CommonConfig's ObjectMapper and RestTemplate. Responses get the Z; the RestTemplate, which shares
 * Boot's converter beans and calls other services and FreighAI, keeps writing zone-less times.
 */
@SpringBootTest(classes = [UtcTimestampBootWiringTest.App::class], webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
class UtcTimestampBootWiringTest {

    @RestController
    class StampController {
        @GetMapping("/stamp")
        fun stamp() = mapOf("createdAt" to SERVER_TIME)
    }

    @SpringBootConfiguration
    @ImportAutoConfiguration(
        HttpMessageConvertersAutoConfiguration::class,
        RestTemplateAutoConfiguration::class,
        DispatcherServletAutoConfiguration::class,
        WebMvcAutoConfiguration::class,
    )
    @Import(CommonConfig::class, UtcTimestampResponseConfig::class, StampController::class)
    class App

    @Autowired lateinit var mvc: MockMvc
    @Autowired lateinit var restTemplate: RestTemplate

    @Test
    @DisplayName("A service response carries the time as UTC with a Z")
    fun responseIsUtc() {
        mvc.perform(get("/stamp")).andExpect(content().json("""{"createdAt":"2026-11-03T14:23:54.255Z"}""", true))
    }

    @Test
    @DisplayName("The RestTemplate used for outgoing calls still writes the zone-less form")
    fun outgoingUnchanged() {
        val jackson = restTemplate.messageConverters.filterIsInstance<MappingJackson2HttpMessageConverter>().first()
        assertEquals("\"$SERVER_TIME\"", jackson.objectMapper.writeValueAsString(SERVER_TIME))
    }

    companion object {
        val SERVER_TIME: LocalDateTime = LocalDateTime.ofInstant(Instant.parse("2026-11-03T14:23:54.255Z"), ZoneId.systemDefault())
    }
}
