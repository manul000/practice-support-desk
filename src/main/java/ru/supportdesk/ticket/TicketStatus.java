package ru.supportdesk.ticket;

public enum TicketStatus {
    NEW, IN_PROGRESS, RESOLVED, CANCELLED;

    public boolean isTerminal() {
        return this == RESOLVED || this == CANCELLED;
    }

    public boolean canTransitionTo(TicketStatus next) {
        return switch (this) {
            case NEW -> next == IN_PROGRESS || next == CANCELLED;
            case IN_PROGRESS -> next == RESOLVED || next == CANCELLED;
            case RESOLVED, CANCELLED -> false;
        };
    }
}
