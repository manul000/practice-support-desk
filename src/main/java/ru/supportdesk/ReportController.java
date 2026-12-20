package ru.supportdesk;

import java.time.Instant;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import ru.supportdesk.report.TicketReport;
import ru.supportdesk.report.TicketReportService;

@RestController
public class ReportController {
    private final TicketReportService reports;

    public ReportController(TicketReportService reports) {
        this.reports = reports;
    }

    @GetMapping("/api/reports/summary")
    public TicketReport summary(@RequestParam Instant from, @RequestParam Instant to) {
        if (!from.isBefore(to)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "from must be earlier than to");
        }
        return reports.summary(from, to);
    }
}
