package ru.supportdesk.report

import org.springframework.stereotype.Service
import ru.supportdesk.ticket.Priority
import ru.supportdesk.ticket.TicketReportSource
import ru.supportdesk.ticket.TicketStatus
import java.time.Clock
import java.time.Duration
import java.time.Instant

data class TicketReport(
    val createdCount: Int,
    val byStatus: Map<TicketStatus, Int>,
    val byPriority: Map<Priority, Int>,
    val overdueOpenCount: Int,
    val averageResolutionSeconds: Double?,
)

@Service
class TicketReportService(private val source: TicketReportSource, private val clock: Clock) {
    fun summary(from: Instant, to: Instant): TicketReport {
        require(from < to)
        val tickets = source.createdBetween(from, to)
        val now = clock.instant()
        val statusCounts = tickets.groupingBy { it.status() }.eachCount()
        val priorityCounts = tickets.groupingBy { it.priority() }.eachCount()
        val resolutionTimes = tickets.asSequence()
            .filter { it.status() == TicketStatus.RESOLVED }
            .mapNotNull { ticket -> ticket.closedAt()?.let { Duration.between(ticket.createdAt(), it) } }
            .map { it.seconds + it.nano / 1_000_000_000.0 }

        return TicketReport(
            createdCount = tickets.size,
            byStatus = TicketStatus.entries.associateWith { statusCounts[it] ?: 0 },
            byPriority = Priority.entries.associateWith { priorityCounts[it] ?: 0 },
            overdueOpenCount = tickets.count { it.isOverdue(now) },
            averageResolutionSeconds = resolutionTimes.average().takeUnless { it.isNaN() },
        )
    }
}
