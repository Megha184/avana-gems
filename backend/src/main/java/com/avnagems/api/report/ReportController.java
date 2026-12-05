package com.avnagems.api.report;

import com.avnagems.api.common.ApiException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin report endpoints (requirements 8.6, 8.9). Protected by the
 * SecurityConfig {@code /api/admin/**} hasRole(ADMIN) matcher.
 *
 * <p><b>Parameter validation contract (requirement 8.9).</b> Every query
 * parameter is accepted as a raw string and parsed here so that any malformed
 * value — an unparseable ISO date, a granularity other than day/week/month, a
 * metric other than quantity/revenue, a non-numeric limit, or a limit outside
 * 1–100 — surfaces as {@code REPORT_PARAMS_INVALID} with HTTP 400 through the
 * {@code {code, message}} error contract, never as a generic Spring binding
 * error. A date range whose start is after its end is rejected the same way.
 * Enum values are matched case-insensitively.
 */
@RestController
@RequestMapping("/api/admin/reports")
public class ReportController {

    private static final String REPORT_PARAMS_INVALID = "REPORT_PARAMS_INVALID";
    private static final int LIMIT_MIN = 1;
    private static final int LIMIT_MAX = 100;
    private static final String DEFAULT_LIMIT = "10";

    private final ReportService service;

    public ReportController(ReportService service) {
        this.service = service;
    }

    /** Sales totals over Revenue_Recognized_Orders in [from, to] (requirement 8.1). */
    @GetMapping("/sales-totals")
    public SalesTotals salesTotals(
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to) {
        LocalDate fromDate = parseDate("from", from);
        LocalDate toDate = parseDate("to", to);
        requireOrderedRange(fromDate, toDate);
        return service.salesTotals(fromDate, toDate);
    }

    /** Revenue per day/week/month period in [from, to] (requirement 8.2). */
    @GetMapping("/revenue-over-time")
    public List<RevenuePoint> revenueOverTime(
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(defaultValue = "day") String granularity) {
        LocalDate fromDate = parseDate("from", from);
        LocalDate toDate = parseDate("to", to);
        requireOrderedRange(fromDate, toDate);
        return service.revenueOverTime(fromDate, toDate, parseGranularity(granularity));
    }

    /** Top products by quantity or revenue in [from, to], at most limit rows (requirement 8.3). */
    @GetMapping("/best-sellers")
    public List<BestSeller> bestSellers(
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(defaultValue = "quantity") String metric,
            @RequestParam(defaultValue = DEFAULT_LIMIT) String limit) {
        LocalDate fromDate = parseDate("from", from);
        LocalDate toDate = parseDate("to", to);
        requireOrderedRange(fromDate, toDate);
        return service.bestSellers(fromDate, toDate, parseMetric(metric), parseLimit(limit));
    }

    /** COD-versus-prepaid order count and revenue split in [from, to] (requirement 8.4). */
    @GetMapping("/cod-vs-prepaid")
    public PaymentSplit codVsPrepaid(
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to) {
        LocalDate fromDate = parseDate("from", from);
        LocalDate toDate = parseDate("to", to);
        requireOrderedRange(fromDate, toDate);
        return service.codVsPrepaid(fromDate, toDate);
    }

    /** Website visitor & page-view stats in [from, to]. */
    @GetMapping("/visitors")
    public VisitorStats visitors(
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to) {
        LocalDate fromDate = parseDate("from", from);
        LocalDate toDate = parseDate("to", to);
        requireOrderedRange(fromDate, toDate);
        return service.visitorStats(fromDate, toDate);
    }

    /** Active product variants with low stock (<= 5 units). */
    @GetMapping("/low-stock")
    public List<LowStockItem> lowStock() {
        return service.lowStock(5);
    }

    /** Parses a required ISO-8601 date (yyyy-MM-dd); missing or malformed → 400. */
    private static LocalDate parseDate(String name, String value) {
        if (value == null || value.isBlank()) {
            throw invalidParams(name + " is required (ISO date, yyyy-MM-dd)");
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException e) {
            throw invalidParams(name + " must be an ISO date (yyyy-MM-dd): " + value);
        }
    }

    /** Rejects ranges whose start is after their end (requirement 8.9). */
    private static void requireOrderedRange(LocalDate from, LocalDate to) {
        if (from.isAfter(to)) {
            throw invalidParams("from must not be after to");
        }
    }

    /** Parses day/week/month case-insensitively; anything else → 400 (requirement 8.9). */
    private static Granularity parseGranularity(String value) {
        try {
            return Granularity.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw invalidParams("granularity must be one of day, week, month: " + value);
        }
    }

    /** Parses quantity/revenue case-insensitively; anything else → 400. */
    private static BestSellerMetric parseMetric(String value) {
        try {
            return BestSellerMetric.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw invalidParams("metric must be one of quantity, revenue: " + value);
        }
    }

    /** Parses the best-sellers limit; non-numeric or outside 1–100 → 400 (requirement 8.9). */
    private static int parseLimit(String value) {
        int limit;
        try {
            limit = Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            throw invalidParams("limit must be an integer between 1 and 100: " + value);
        }
        if (limit < LIMIT_MIN || limit > LIMIT_MAX) {
            throw invalidParams("limit must be between 1 and 100: " + limit);
        }
        return limit;
    }

    private static ApiException invalidParams(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, REPORT_PARAMS_INVALID, message);
    }
}
