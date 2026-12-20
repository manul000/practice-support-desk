package ru.supportdesk.report

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import ru.supportdesk.ticket.Priority
import ru.supportdesk.ticket.Ticket
import ru.supportdesk.ticket.TicketStatus
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class TicketReportServiceTest {
    private val now = Instant.parse("2026-12-01T10:00:00Z")
    private val from = now.minusSeconds(300)
    private val clock = Clock.fixed(now, ZoneOffset.UTC)

    @Test
    fun emptySampleHasZeroCountsAndNullAverage() {
        val report = TicketReportService({ _, _ -> emptyList() }, clock).summary(from, now)
        assertEquals(0, report.createdCount)
        assertEquals(0, report.byStatus[TicketStatus.NEW])
        assertNull(report.averageResolutionSeconds)
    }

    @Test
    fun aggregatesOnePopulationAndOnlyResolvedTicketsContributeToAverage() {
        val report = TicketReportService({ start, end ->
            assertEquals(from, start)
            assertEquals(now, end)
            listOf(
                ticket(TicketStatus.RESOLVED, now, now),
                ticket(TicketStatus.CANCELLED, now, from.plusSeconds(5)),
                ticket(TicketStatus.IN_PROGRESS, now.minusSeconds(1)),
            )
        }, clock).summary(from, now)
        assertEquals(3, report.createdCount)
        assertEquals(1, report.byStatus[TicketStatus.RESOLVED])
        assertEquals(3, report.byPriority[Priority.HIGH])
        assertEquals(1, report.overdueOpenCount)
        assertEquals(300.0, report.averageResolutionSeconds)
    }

    @Test
    fun javaTicketIsNotOverdueAtTheExactDeadline() {
        assertFalse(ticket(TicketStatus.IN_PROGRESS, now).isOverdue(now))
    }

    private fun ticket(status: TicketStatus, due: Instant, closed: Instant? = null) =
        Ticket(1, "Ticket", null, 1, Priority.HIGH, status, from, due, closed)
}
