package ru.supportdesk.ticket;

import java.time.Instant;
import java.util.List;

@FunctionalInterface
public interface TicketReportSource {
    List<Ticket> createdBetween(Instant from, Instant to);
}
