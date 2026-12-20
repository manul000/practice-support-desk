package ru.supportdesk;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class TicketApiTest {
    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");
    private static final String PERIOD = "?from=2026-12-01T09:00:00Z&to=2026-12-01T11:00:00Z";
    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();

    @Container
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16.13-alpine");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @LocalServerPort
    int port;
    @Autowired
    JdbcClient jdbc;

    @BeforeEach
    void clearTickets() {
        jdbc.sql("TRUNCATE status_history, ticket RESTART IDENTITY").update();
    }

    @Test
    void flywayCreatesSchemaAndCategoryReferenceData() throws Exception {
        JsonNode categories = body(send("GET", "/api/categories", null), 200);
        assertEquals(3, categories.size());
        assertEquals("Доступы", categories.get(0).get("name").asString());
        assertEquals(1, jdbc.sql("SELECT count(*) FROM flyway_schema_history WHERE version = '1' AND success")
                .query(Integer.class).single());
    }

    @Test
    void createsAndReadsTicketWithInitialStatusAndDefaultPriority() throws Exception {
        HttpResponse<String> response = send("POST", "/api/tickets", "{\"title\":\"DNS\",\"categoryId\":1}");
        JsonNode created = body(response, 201);
        String location = response.headers().firstValue("Location").orElseThrow();
        assertEquals("NEW", created.get("status").asString());
        assertEquals("MEDIUM", created.get("priority").asString());
        assertEquals(created, body(send("GET", location, null), 200));
    }

    @Test
    void validatesRequestAndReturns404ForUnknownTicket() throws Exception {
        body(send("POST", "/api/tickets", "{\"title\":\"  \",\"categoryId\":1}"), 400);
        body(send("POST", "/api/tickets", "{\"title\":\"DNS\",\"categoryId\":99}"), 400);
        assertEquals(404, body(send("GET", "/api/tickets/99", null), 404).get("status").asInt());
    }

    @Test
    void filtersAcrossPagesAndDoesNotTreatAnEqualDeadlineAsOverdue() throws Exception {
        long first = create("One", "2026-12-01T09:59:59Z");
        long second = create("Two", "2026-12-01T09:00:00Z");
        long later = create("Boundary", NOW.toString());
        String query = "/api/tickets?priority=HIGH&categoryId=1&status=NEW&overdue=true&size=1";
        JsonNode page = body(send("GET", query, null), 200);
        assertEquals(second, page.get("items").get(0).get("id").asLong());
        assertTrue(page.get("hasNext").asBoolean());
        page = body(send("GET", query + "&page=1", null), 200);
        assertEquals(first, page.get("items").get(0).get("id").asLong());
        assertFalse(page.get("hasNext").asBoolean());
        page = body(send("GET", "/api/tickets?overdue=false", null), 200);
        assertEquals(later, page.get("items").get(0).get("id").asLong());
        body(send("GET", "/api/tickets?size=101", null), 400);
    }

    @Test
    void includesFromAndExcludesToInKotlinSummary() throws Exception {
        long first = create("From", "2026-12-01T09:59:59Z");
        long second = create("To", "2026-12-01T09:59:59Z");
        setCreatedAt(first, "2026-12-01T09:00:00Z");
        setCreatedAt(second, "2026-12-01T11:00:00Z");
        JsonNode report = body(send("GET", "/api/reports/summary" + PERIOD, null), 200);
        assertEquals(1, report.get("createdCount").asInt());
        assertEquals(1, report.get("overdueOpenCount").asInt());
        assertTrue(report.get("averageResolutionSeconds").isNull());
        assertEquals(0, body(send("GET", "/api/reports/summary"
                + "?from=2026-12-01T09:00:00.000000001Z&to=2026-12-01T11:00:00Z", null), 200)
                .get("createdCount").asInt());
    }

    @Test
    void rejectsInvalidReportPeriod() throws Exception {
        body(send("GET", "/api/reports/summary?from=2026-12-01T11:00:00Z&to=2026-12-01T09:00:00Z", null), 400);
        body(send("GET", "/api/reports/summary?from=invalid&to=2026-12-01T11:00:00Z", null), 400);
    }

    @Test
    void fullLifecycleCreatesHistoryAndFeedsReport() throws Exception {
        long id = create("Mail", "2026-12-01T09:59:59Z");
        setCreatedAt(id, "2026-12-01T09:00:00Z");
        JsonNode edited = body(send("PUT", path(id) + "/details", "{\"description\":\"Checked\",\"priority\":\"LOW\"}"), 200);
        assertEquals("Checked", edited.get("description").asString());
        assertEquals("IN_PROGRESS", body(change(id, "IN_PROGRESS"), 200).get("status").asString());
        assertEquals(NOW.toString(), body(change(id, "RESOLVED"), 200).get("closedAt").asString());
        JsonNode history = body(send("GET", path(id) + "/history", null), 200);
        assertEquals(2, history.size());
        assertEquals("NEW", history.get(0).get("fromStatus").asString());
        assertEquals("RESOLVED", history.get(1).get("toStatus").asString());
        JsonNode report = body(send("GET", "/api/reports/summary" + PERIOD, null), 200);
        assertEquals(3600.0, report.get("averageResolutionSeconds").asDouble());
        assertEquals(1, report.get("byStatus").get("RESOLVED").asInt());
    }

    @Test
    void rejectedReopenAndEditLeaveTicketAndHistoryUntouched() throws Exception {
        long id = create("Keyboard", "2026-12-01T09:59:59Z");
        JsonNode before = body(change(id, "CANCELLED"), 200);
        body(change(id, "IN_PROGRESS"), 409);
        body(send("PUT", path(id) + "/details", "{\"description\":\"Changed\",\"priority\":\"LOW\"}"), 409);
        assertEquals(before, body(send("GET", path(id), null), 200));
        JsonNode history = body(send("GET", path(id) + "/history", null), 200);
        assertEquals(1, history.size());
        assertEquals("CANCELLED", history.get(0).get("toStatus").asString());
    }

    private long create(String title, String dueAt) throws Exception {
        String input = """
                {"title":"%s","priority":"HIGH","categoryId":1,"dueAt":"%s"}
                """.formatted(title, dueAt);
        return body(send("POST", "/api/tickets", input), 201).get("id").asLong();
    }

    private void setCreatedAt(long id, String instant) {
        jdbc.sql("UPDATE ticket SET created_at = :created WHERE id = :id")
                .param("created", OffsetDateTime.parse(instant)).param("id", id).update();
    }

    private String path(long id) {
        return "/api/tickets/" + id;
    }

    private HttpResponse<String> change(long id, String status) throws Exception {
        return send("POST", path(id) + "/status", "{\"status\":\"" + status + "\"}");
    }

    private HttpResponse<String> send(String method, String path, String input) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
        if (input != null) {
            request.header("Content-Type", "application/json");
        }
        return http.send(request.method(method, input == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(input)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private JsonNode body(HttpResponse<String> response, int status) {
        assertEquals(status, response.statusCode(), response.body());
        return json.readTree(response.body());
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FixedTime {
        @Primary
        @Bean
        Clock fixedClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }
}
