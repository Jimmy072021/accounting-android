package com.example.accounting.notification

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

class DailyReminderSchedulerTest {

    private val zone = ZoneId.of("Asia/Taipei")

    @Test
    fun computeNextTriggerMillis_schedulesTodayWhenFutureTime() {
        val now = ZonedDateTime.of(2026, 12, 7, 14, 30, 0, 0, zone)
        val trigger = DailyReminderScheduler.computeNextTriggerMillis(hour = 21, minute = 15, now = now)
        val actual = Instant.ofEpochMilli(trigger).atZone(zone)
        assertEquals(ZonedDateTime.of(2026, 12, 7, 21, 15, 0, 0, zone), actual)
    }

    @Test
    fun computeNextTriggerMillis_schedulesTomorrowWhenAlreadyPassedOrExactNow() {
        val nowAfter = ZonedDateTime.of(2026, 12, 7, 21, 30, 0, 0, zone)
        val triggerAfter = DailyReminderScheduler.computeNextTriggerMillis(hour = 21, minute = 0, now = nowAfter)
        assertEquals(
            ZonedDateTime.of(2026, 12, 8, 21, 0, 0, 0, zone),
            Instant.ofEpochMilli(triggerAfter).atZone(zone)
        )

        val nowExact = ZonedDateTime.of(2026, 12, 7, 21, 0, 0, 0, zone)
        val triggerExact = DailyReminderScheduler.computeNextTriggerMillis(hour = 21, minute = 0, now = nowExact)
        assertEquals(
            ZonedDateTime.of(2026, 12, 8, 21, 0, 0, 0, zone),
            Instant.ofEpochMilli(triggerExact).atZone(zone)
        )
    }
}
