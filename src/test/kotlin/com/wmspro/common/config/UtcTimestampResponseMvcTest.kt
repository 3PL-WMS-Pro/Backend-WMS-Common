package com.wmspro.common.config

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.SerializationFeature
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule
import com.fasterxml.jackson.module.kotlin.KotlinModule
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.http.converter.HttpMessageConverter
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.content
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.context.WebApplicationContext
import org.springframework.web.servlet.config.annotation.EnableWebMvc
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * The config wired into a real Spring MVC context: a controller's LocalDateTime leaves as UTC with
 * a Z, and a request body is read as before, with or without the Z.
 */
@SpringJUnitWebConfig(UtcTimestampResponseMvcTest.TestConfig::class)
class UtcTimestampResponseMvcTest {

    data class Stamp(val createdAt: LocalDateTime)

    @RestController
    class StampController {
        @GetMapping("/stamp")
        fun stamp() = Stamp(LocalDateTime.ofInstant(Instant.parse("2026-11-03T14:23:54.255Z"), ZoneId.systemDefault()))

        @PostMapping("/echo-hour")
        fun echoHour(@RequestBody body: Stamp) = mapOf("hour" to body.createdAt.hour)
    }

    @Configuration
    @EnableWebMvc
    @Import(UtcTimestampResponseConfig::class, StampController::class)
    class TestConfig : WebMvcConfigurer {
        /** The service mapper, as CommonConfig builds it, behind the converter Boot would register. */
        @Bean
        fun serviceMapper(): ObjectMapper = ObjectMapper().apply {
            registerModule(KotlinModule.Builder().build())
            registerModule(JavaTimeModule())
            disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
        }

        override fun configureMessageConverters(converters: MutableList<HttpMessageConverter<*>>) {
            converters.add(MappingJackson2HttpMessageConverter(serviceMapper()))
        }
    }

    @Autowired
    lateinit var context: WebApplicationContext

    private fun mvc(): MockMvc = MockMvcBuilders.webAppContextSetup(context).build()

    @Test
    @DisplayName("A response carries the time as UTC with a Z")
    fun responseIsUtc() {
        mvc().perform(get("/stamp"))
            .andExpect(content().json("""{"createdAt":"2026-11-03T14:23:54.255Z"}""", true))
    }

    @Test
    @DisplayName("A request body is read the same with or without the Z")
    fun requestReadsBothForms() {
        for (value in listOf("2026-11-03T14:23:54.255Z", "2026-11-03T14:23:54.255")) {
            mvc().perform(post("/echo-hour").contentType(MediaType.APPLICATION_JSON).content("""{"createdAt":"$value"}"""))
                .andExpect(jsonPath("$.hour").value(14))
        }
    }
}
