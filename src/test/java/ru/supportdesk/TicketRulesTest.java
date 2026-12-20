package ru.supportdesk;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ru.supportdesk.ticket.Priority;
import ru.supportdesk.ticket.Ticket;
import ru.supportdesk.ticket.TicketStatus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TicketRulesTest {
    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");

    @ParameterizedTest
    @CsvSource({"NEW, IN_PROGRESS, true", "NEW, CANCELLED, true", "IN_PROGRESS, RESOLVED, true",
            "IN_PROGRESS, CANCELLED, true", "NEW, RESOLVED, false", "NEW, NEW, false",
            "IN_PROGRESS, NEW, false", "RESOLVED, IN_PROGRESS, false", "CANCELLED, NEW, false"})
    void appliesTransitionTable(TicketStatus from, TicketStatus to, boolean allowed) {
        assertEquals(allowed, from.canTransitionTo(to));
    }

    @Test
    void onlyOpenTicketsPastTheDeadlineAreOverdue() {
        assertTrue(ticket(TicketStatus.NEW, NOW.minusNanos(1)).isOverdue(NOW));
        assertFalse(ticket(TicketStatus.IN_PROGRESS, NOW).isOverdue(NOW));
        assertFalse(ticket(TicketStatus.NEW, null).isOverdue(NOW));
        assertFalse(ticket(TicketStatus.RESOLVED, NOW.minusSeconds(1)).isOverdue(NOW));
    }

    private Ticket ticket(TicketStatus status, Instant dueAt) {
        return new Ticket(1, "Ticket", null, 1, Priority.MEDIUM, status, NOW.minusSeconds(60), dueAt,
                status.isTerminal() ? NOW : null);
    }
}
