package ru.supportdesk.ticket;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class TicketRepository implements TicketReportSource {
    private static final RowMapper<Ticket> TICKET_ROW = (rs, row) -> new Ticket(
            rs.getLong("id"), rs.getString("title"), rs.getString("description"),
            rs.getLong("category_id"), Priority.valueOf(rs.getString("priority")),
            TicketStatus.valueOf(rs.getString("status")), time(rs, "created_at"),
            time(rs, "due_at"), time(rs, "closed_at"));
    private final JdbcClient jdbc;

    public TicketRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public record Category(long id, String name) {}
    public record StatusChange(long id, TicketStatus fromStatus, TicketStatus toStatus, Instant changedAt) {}

    List<Category> categories() {
        return jdbc.sql("SELECT id, name FROM category ORDER BY id")
                .query((rs, row) -> new Category(rs.getLong("id"), rs.getString("name"))).list();
    }

    boolean categoryExists(long id) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM category WHERE id = :id)")
                .param("id", id).query(Boolean.class).single();
    }

    Ticket insert(String title, String description, long categoryId, Priority priority, Instant now, Instant dueAt) {
        return jdbc.sql("""
                INSERT INTO ticket(title, description, category_id, priority, status, created_at, due_at)
                VALUES (:title, :description, :category, :priority, 'NEW', :now, :due) RETURNING *
                """).param("title", title).param("description", description).param("category", categoryId)
                .param("priority", priority.name()).param("now", timestamp(now)).param("due", timestamp(dueAt))
                .query(TICKET_ROW).single();
    }

    Optional<Ticket> find(long id, boolean forUpdate) {
        String sql = "SELECT * FROM ticket WHERE id = :id" + (forUpdate ? " FOR UPDATE" : "");
        return jdbc.sql(sql).param("id", id).query(TICKET_ROW).optional();
    }

    Ticket updateDetails(long id, String description, Priority priority, Instant dueAt) {
        return jdbc.sql("""
                UPDATE ticket SET description = :description, priority = :priority, due_at = :due
                WHERE id = :id RETURNING *
                """).param("description", description).param("priority", priority.name())
                .param("due", timestamp(dueAt)).param("id", id).query(TICKET_ROW).single();
    }

    Ticket updateStatus(long id, TicketStatus next, Instant closedAt) {
        return jdbc.sql("UPDATE ticket SET status = :status, closed_at = :closed WHERE id = :id RETURNING *")
                .param("status", next.name()).param("closed", timestamp(closedAt)).param("id", id)
                .query(TICKET_ROW).single();
    }

    void insertHistory(long id, TicketStatus previous, TicketStatus next, Instant now) {
        jdbc.sql("""
                INSERT INTO status_history(ticket_id, from_status, to_status, changed_at)
                VALUES (:id, :previous, :next, :now)
                """).param("id", id).param("previous", previous.name()).param("next", next.name())
                .param("now", timestamp(now)).update();
    }

    List<StatusChange> history(long id) {
        return jdbc.sql("SELECT * FROM status_history WHERE ticket_id = :id ORDER BY id")
                .param("id", id).query((rs, row) -> new StatusChange(rs.getLong("id"),
                        TicketStatus.valueOf(rs.getString("from_status")),
                        TicketStatus.valueOf(rs.getString("to_status")), time(rs, "changed_at"))).list();
    }

    List<Ticket> search(TicketStatus status, Priority priority, Long categoryId, Boolean overdue,
                        Instant now, int page, int size) {
        StringBuilder sql = new StringBuilder("SELECT * FROM ticket WHERE TRUE");
        Map<String, Object> values = new HashMap<>(Map.of("limit", size + 1, "offset", (long) page * size));
        if (status != null) {
            sql.append(" AND status = :status");
            values.put("status", status.name());
        }
        if (priority != null) {
            sql.append(" AND priority = :priority");
            values.put("priority", priority.name());
        }
        if (categoryId != null) {
            sql.append(" AND category_id = :category");
            values.put("category", categoryId);
        }
        if (overdue != null) {
            sql.append(" AND (due_at IS NOT NULL AND due_at < :now AND status IN ('NEW', 'IN_PROGRESS')) = :overdue");
            values.put("now", timestamp(now));
            values.put("overdue", overdue);
        }
        sql.append(" ORDER BY created_at DESC, id DESC LIMIT :limit OFFSET :offset");
        return jdbc.sql(sql.toString()).params(values).query(TICKET_ROW).list();
    }

    @Override
    public List<Ticket> createdBetween(Instant from, Instant to) {
        // PostgreSQL timestamps have microsecond precision. Round bounds up to retain [from, to).
        return jdbc.sql("SELECT * FROM ticket WHERE created_at >= :from AND created_at < :to")
                .param("from", timestamp(ceilMicros(from))).param("to", timestamp(ceilMicros(to)))
                .query(TICKET_ROW).list();
    }

    private static Instant ceilMicros(Instant value) {
        int remainder = value.getNano() % 1000;
        return remainder == 0 ? value : value.plusNanos(1000 - remainder);
    }

    private static OffsetDateTime timestamp(Instant value) {
        return value == null ? null : value.atOffset(ZoneOffset.UTC);
    }

    private static Instant time(ResultSet rs, String column) throws SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }
}
