package com.wmspro.common.config

import com.fasterxml.jackson.core.JsonGenerator
import com.fasterxml.jackson.databind.JsonSerializer
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.SerializerProvider
import com.fasterxml.jackson.databind.module.SimpleModule
import org.springframework.context.annotation.Configuration
import org.springframework.http.converter.HttpMessageConverter
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Marks every `LocalDateTime` in a response to the web app, the customer portal or the phone as
 * UTC: `2026-11-03T14:23:54.255Z` instead of `2026-11-03T14:23:54.255`.
 *
 * WHY: the servers run on UTC and keep times as `LocalDateTime`, which Jackson writes with no zone.
 * Every client (moment and `new Date` on the web, `new Date` in the portal and on the phone) reads
 * a zone-less time as the viewer's own, so Infinity saw every time 4 hours early: a GIN made at
 * 6:35 PM in Dubai showed 2:35 PM. With the `Z`, each client converts to its own local time.
 *
 * ONLY THE MVC CONVERTERS, AND AS NEW INSTANCES: the converter beans behind `HttpMessageConverters`
 * are the same objects Feign and RestTemplate use to call other services and FreighAI, so changing
 * them in place would change those payloads too. The list handed to `extendMessageConverters` is
 * MVC's own, so swapping its entries leaves every outgoing call exactly as it was.
 *
 * READING IS UNCHANGED, AND DEPLOY ORDER DOES NOT MATTER: Jackson's `LocalDateTime` deserializer
 * drops a trailing `Z`, so a service still on the old code reads a new service's `...Z` as the same
 * UTC wall time, and a client sending a `toISOString()` value is read exactly as before.
 *
 * Do not "fix" the 4 hours by moving the servers to Asia/Dubai: billing (OccupancyAggregator,
 * MovementAggregator, MonthlyBillingCron) converts these times with `ZoneOffset.UTC`.
 */
@Configuration
class UtcTimestampResponseConfig : WebMvcConfigurer {

    override fun extendMessageConverters(converters: MutableList<HttpMessageConverter<*>>) {
        converters.replaceAll { converter ->
            if (converter is MappingJackson2HttpMessageConverter) withUtcTimestamps(converter) else converter
        }
    }

    companion object {
        /** Millisecond precision always: Mongo keeps milliseconds, and every client parses `.SSSZ`. */
        private val UTC_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'")

        private object UtcLocalDateTimeSerializer : JsonSerializer<LocalDateTime>() {
            override fun serialize(value: LocalDateTime, gen: JsonGenerator, serializers: SerializerProvider) {
                // From the server's own zone rather than an assumed UTC, so the instant stays right
                // if the servers are ever moved off UTC.
                val utc = value.atZone(ZoneId.systemDefault()).withZoneSameInstant(ZoneOffset.UTC)
                gen.writeString(UTC_FORMAT.format(utc))
            }
        }

        internal fun utcTimestampsModule(): SimpleModule =
            SimpleModule("UtcLocalDateTime").addSerializer(LocalDateTime::class.java, UtcLocalDateTimeSerializer)

        internal fun withUtcTimestamps(mapper: ObjectMapper): ObjectMapper =
            mapper.copy().registerModule(utcTimestampsModule())

        internal fun withUtcTimestamps(converter: MappingJackson2HttpMessageConverter): MappingJackson2HttpMessageConverter =
            MappingJackson2HttpMessageConverter(withUtcTimestamps(converter.objectMapper)).also {
                it.supportedMediaTypes = converter.supportedMediaTypes
            }
    }
}
