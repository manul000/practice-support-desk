package ru.supportdesk.ticket;

import java.net.URI;
import java.time.Instant;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class TicketController {
    private final TicketService tickets;

    public TicketController(TicketService tickets) {
        this.tickets = tickets;
    }

    @PostMapping("/tickets")
    public ResponseEntity<Ticket> create(@Valid @RequestBody NewTicket input) {
        Ticket ticket = tickets.create(input.title(), input.description(), input.categoryId(),
                input.priority(), input.dueAt());
        return ResponseEntity.created(URI.create("/api/tickets/" + ticket.id())).body(ticket);
    }

    @GetMapping("/tickets/{id}")
    public Ticket get(@PathVariable @Positive long id) {
        return tickets.get(id);
    }

    @PutMapping("/tickets/{id}/details")
    public Ticket updateDetails(@PathVariable @Positive long id, @Valid @RequestBody EditTicket input) {
        return tickets.updateDetails(id, input.description(), input.priority(), input.dueAt());
    }

    @PostMapping("/tickets/{id}/status")
    public Ticket changeStatus(@PathVariable @Positive long id, @Valid @RequestBody ChangeStatus input) {
        return tickets.changeStatus(id, input.status());
    }

    @GetMapping("/tickets/{id}/history")
    public List<TicketRepository.StatusChange> history(@PathVariable @Positive long id) {
        return tickets.history(id);
    }

    @GetMapping("/tickets")
    public TicketService.TicketPage list(@RequestParam(required = false) TicketStatus status,
                                         @RequestParam(required = false) Priority priority,
                                         @RequestParam(required = false) @Positive Long categoryId,
                                         @RequestParam(required = false) Boolean overdue,
                                         @RequestParam(defaultValue = "0") @Min(0) int page,
                                         @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return tickets.search(status, priority, categoryId, overdue, page, size);
    }

    @GetMapping("/categories")
    public List<TicketRepository.Category> categories() {
        return tickets.categories();
    }

    public record NewTicket(@NotBlank @Size(max = 200) String title, @Size(max = 4000) String description,
                            @NotNull @Positive Long categoryId, Priority priority, Instant dueAt) {}
    public record EditTicket(@Size(max = 4000) String description, @NotNull Priority priority, Instant dueAt) {}
    public record ChangeStatus(@NotNull TicketStatus status) {}
}
