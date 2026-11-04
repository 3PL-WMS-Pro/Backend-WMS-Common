package com.wmspro.common.utils

import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Times printed on server-made documents (GRN, GIN), in the warehouse's own time.
 *
 * The servers run on UTC, so a `LocalDateTime` read from Mongo or taken from `LocalDateTime.now()`
 * is UTC wall time. A browser converts API times itself (see UtcTimestampResponseConfig), but a PDF
 * or workbook is formatted on the server, where nothing converts: GRNs and GINs printed every time
 * 4 hours early.
 *
 * Every tenant today runs UAE warehouses, and the UAE has no daylight saving, so one zone is right
 * for all of them. A tenant in another zone would need its zone stored on the tenant and passed
 * in here.
 */
object DocumentTime {
    val ZONE: ZoneId = ZoneId.of("Asia/Dubai")

    /** Now, as the warehouse's wall clock reads it. */
    fun now(): LocalDateTime = LocalDateTime.now(ZONE)

    /**
     * A stored time as the warehouse's wall clock read it. Converts from the server's own zone, not
     * a hard-coded UTC, so it stays right if the servers are ever moved off UTC.
     */
    fun local(stored: LocalDateTime): LocalDateTime =
        stored.atZone(ZoneId.systemDefault()).withZoneSameInstant(ZONE).toLocalDateTime()

    @JvmName("localOrNull")
    fun local(stored: LocalDateTime?): LocalDateTime? = stored?.let { local(it) }
}
