package ru.supportdesk.ticket;

import java.time.Instant;

public record Ticket(long id, String title, String description, long categoryId, Priority priority,
                     TicketStatus status, Instant createdAt, Instant dueAt, Instant closedAt) {
    public boolean isOverdue(Instant now) {
        return !status.isTerminal() && dueAt != null && dueAt.isBefore(now);
    }
}
