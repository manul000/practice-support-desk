package ru.supportdesk.ticket;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.mockito.MockMakers;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

class TicketServiceMockitoTest {
    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");
    private static final long ID = 1L;

    private final TicketRepository repository =
            mock(TicketRepository.class, withSettings().mockMaker(MockMakers.SUBCLASS));
    private final TicketService service = new TicketService(repository, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void validTransitionUpdatesTicketThenRecordsHistory() {
        Ticket original = ticket(TicketStatus.IN_PROGRESS);
        Ticket resolved = ticket(TicketStatus.RESOLVED);

        when(repository.find(ID, true)).thenReturn(Optional.of(original));
        when(repository.updateStatus(ID, TicketStatus.RESOLVED, NOW)).thenReturn(resolved);

        assertSame(resolved, service.changeStatus(ID, TicketStatus.RESOLVED));

        InOrder order = inOrder(repository);
        order.verify(repository).find(ID, true);
        order.verify(repository).updateStatus(ID, TicketStatus.RESOLVED, NOW);
        order.verify(repository).insertHistory(ID, TicketStatus.IN_PROGRESS, TicketStatus.RESOLVED, NOW);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void closedTicketCannotBeReopenedOrModifiedInRepository() {
        when(repository.find(ID, true)).thenReturn(Optional.of(ticket(TicketStatus.RESOLVED)));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.changeStatus(ID, TicketStatus.IN_PROGRESS));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        verify(repository).find(ID, true);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void missingTicketReturnsNotFoundWithoutWrites() {
        when(repository.find(ID, true)).thenReturn(Optional.empty());

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.changeStatus(ID, TicketStatus.IN_PROGRESS));

        assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
        verify(repository).find(ID, true);
        verifyNoMoreInteractions(repository);
    }

    private Ticket ticket(TicketStatus status) {
        return new Ticket(ID, "Ticket", null, 1, Priority.MEDIUM, status, NOW.minusSeconds(60), null,
                status.isTerminal() ? NOW : null);
    }
}
