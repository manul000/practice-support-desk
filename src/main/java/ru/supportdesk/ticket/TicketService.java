package ru.supportdesk.ticket;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class TicketService {
    private final TicketRepository repository;
    private final Clock clock;

    public TicketService(TicketRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    Ticket create(String title, String description, long categoryId, Priority priority, Instant dueAt) {
        if (!repository.categoryExists(categoryId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown category");
        }
        Priority effectivePriority = priority == null ? Priority.MEDIUM : priority;
        return repository.insert(title.strip(), description, categoryId, effectivePriority, now(), dueAt);
    }

    Ticket get(long id) {
        return find(id, false);
    }

    List<TicketRepository.Category> categories() {
        return repository.categories();
    }

    List<TicketRepository.StatusChange> history(long id) {
        get(id);
        return repository.history(id);
    }

    TicketPage search(TicketStatus status, Priority priority, Long categoryId, Boolean overdue, int page, int size) {
        List<Ticket> tickets = repository.search(status, priority, categoryId, overdue, now(), page, size);
        boolean hasNext = tickets.size() > size;
        return new TicketPage(hasNext ? tickets.subList(0, size) : tickets, page, size, hasNext);
    }

    @Transactional
    public Ticket updateDetails(long id, String description, Priority priority, Instant dueAt) {
        Ticket ticket = find(id, true);
        if (ticket.status().isTerminal()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Closed tickets cannot be edited");
        }
        return repository.updateDetails(id, description, priority, dueAt);
    }

    @Transactional
    public Ticket changeStatus(long id, TicketStatus next) {
        Ticket ticket = find(id, true);
        if (!ticket.status().canTransitionTo(next)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Status transition is not allowed");
        }
        Instant changedAt = now();
        Ticket updated = repository.updateStatus(id, next, next.isTerminal() ? changedAt : null);
        repository.insertHistory(id, ticket.status(), next, changedAt);
        return updated;
    }

    private Ticket find(long id, boolean forUpdate) {
        return repository.find(id, forUpdate).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Ticket not found"));
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    public record TicketPage(List<Ticket> items, int page, int size, boolean hasNext) {}
}
