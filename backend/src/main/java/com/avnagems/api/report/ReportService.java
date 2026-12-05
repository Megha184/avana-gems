package com.avnagems.api.report;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read-only reporting queries over Revenue_Recognized_Orders (requirements
 * 8.1–8.5, 8.7, 8.8).
 *
 * <p><b>Revenue recognition.</b> An order is a Revenue_Recognized_Order when it
 * is PAID-and-beyond for ONLINE or COD_CONFIRMED-and-beyond for COD, excluding
 * CANCELLED, EXPIRED, PAYMENT_FAILED, and REFUNDED. Range membership uses the
 * recognition timestamp: {@code paid_at} for ONLINE orders and the time of the
 * COD_CONFIRMED transition for COD orders — COD orders are confirmed at
 * placement, so {@code created_at} is the COD recognition time (requirement 8.7).
 * Revenue refunded after recognition (REFUNDED orders) is reported separately
 * from recognized revenue (requirement 8.5).
 *
 * <p>Date ranges are inclusive of both bounds and interpreted in UTC: an order
 * belongs to {@code [from, to]} when its recognition timestamp is at or after
 * the start of {@code from} and before the start of the day after {@code to}.
 *
 * <p>Parameter validation ({@code from > to}, granularity, limit bounds) is the
 * report controller's contract (requirement 8.9); this service assumes
 * well-formed arguments.
 */
@Service
public class ReportService {

    /**
     * Statuses that never contribute to any revenue figure: not yet recognized
     * (PENDING_PAYMENT) or reached a terminal failure before recognition.
     * REFUNDED is deliberately absent — refunded orders are recognized-then-
     * refunded and are surfaced separately in {@link SalesTotals}.
     */
    private static final String NON_REVENUE_STATUSES =
            "('PENDING_PAYMENT','CANCELLED','EXPIRED','PAYMENT_FAILED')";

    /**
     * Recognition timestamp (requirement 8.7): paid_at for ONLINE, created_at
     * (the COD_CONFIRMED transition time) for COD.
     */
    private static final String RECOGNITION_TS =
            "CASE WHEN o.payment_mode = 'ONLINE' THEN o.paid_at ELSE o.created_at END";

    /**
     * Shared WHERE fragment: recognized-or-refunded orders whose recognition
     * timestamp falls in the half-open range [?, ?). The paid_at null-guard
     * keeps any ONLINE row without a recognition timestamp out of every report.
     */
    private static final String RECOGNIZED_IN_RANGE =
            "o.status NOT IN " + NON_REVENUE_STATUSES
            + " AND (o.payment_mode = 'COD' OR o.paid_at IS NOT NULL)"
            + " AND " + RECOGNITION_TS + " >= ?"
            + " AND " + RECOGNITION_TS + " < ?";

    private static final BigDecimal ZERO_MONEY = new BigDecimal("0.00");

    private final JdbcTemplate jdbc;

    public ReportService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Sales totals over Revenue_Recognized_Orders in {@code [from, to]}
     * (requirements 8.1, 8.5, 8.8): order count, revenue (sum of GST-inclusive
     * order totals), GST total, and AOV (revenue / count, HALF_UP 2dp, 0.00 for
     * zero orders), with refunded-after-recognition count and revenue reported
     * separately.
     */
    @Transactional(readOnly = true)
    public SalesTotals salesTotals(LocalDate from, LocalDate to) {
        String sql = """
                SELECT COUNT(*)                       FILTER (WHERE o.status <> 'REFUNDED') AS order_count,
                       COALESCE(SUM(o.total)          FILTER (WHERE o.status <> 'REFUNDED'), 0) AS revenue,
                       COALESCE(SUM(o.gst_amount)     FILTER (WHERE o.status <> 'REFUNDED'), 0) AS gst_total,
                       COUNT(*)                       FILTER (WHERE o.status =  'REFUNDED') AS refunded_count,
                       COALESCE(SUM(o.total)          FILTER (WHERE o.status =  'REFUNDED'), 0) AS refunded_revenue
                FROM orders o
                WHERE %s
                """.formatted(RECOGNIZED_IN_RANGE);

        return jdbc.queryForObject(sql, (rs, rowNum) -> {
            long orderCount = rs.getLong("order_count");
            BigDecimal revenue = money(rs.getBigDecimal("revenue"));
            BigDecimal gstTotal = money(rs.getBigDecimal("gst_total"));
            BigDecimal aov = orderCount == 0
                    ? ZERO_MONEY
                    : revenue.divide(BigDecimal.valueOf(orderCount), 2, RoundingMode.HALF_UP);
            return new SalesTotals(
                    orderCount, revenue, gstTotal, aov,
                    rs.getLong("refunded_count"),
                    money(rs.getBigDecimal("refunded_revenue")));
        }, rangeStart(from), rangeEnd(to));
    }

    /**
     * Revenue over time (requirement 8.2): exactly one point per period of the
     * requested granularity intersecting {@code [from, to]}, each the sum of
     * GST-inclusive totals of Revenue_Recognized_Orders recognized in that
     * period; periods with no recognized orders yield 0.00. Buckets follow
     * Postgres {@code date_trunc} semantics in UTC (weeks start on ISO Monday,
     * months on the 1st).
     */
    @Transactional(readOnly = true)
    public List<RevenuePoint> revenueOverTime(LocalDate from, LocalDate to, Granularity granularity) {
        // date_trunc field comes from the enum, never from user input.
        String sql = """
                SELECT (date_trunc('%s', %s AT TIME ZONE 'UTC'))::date AS period_start,
                       COALESCE(SUM(o.total), 0) AS revenue
                FROM orders o
                WHERE o.status <> 'REFUNDED' AND %s
                GROUP BY period_start
                """.formatted(granularity.dateTruncField(), RECOGNITION_TS, RECOGNIZED_IN_RANGE);

        Map<LocalDate, BigDecimal> byPeriod = new LinkedHashMap<>();
        jdbc.query(sql, rs -> {
            byPeriod.put(rs.getDate("period_start").toLocalDate(),
                    money(rs.getBigDecimal("revenue")));
        }, rangeStart(from), rangeEnd(to));

        // Gap-fill: one point for every bucket intersecting [from, to].
        List<RevenuePoint> points = new ArrayList<>();
        LocalDate bucket = truncate(from, granularity);
        while (!bucket.isAfter(to)) {
            points.add(new RevenuePoint(bucket, byPeriod.getOrDefault(bucket, ZERO_MONEY)));
            bucket = next(bucket, granularity);
        }
        return points;
    }

    /**
     * Best sellers (requirement 8.3): products ranked descending by the
     * requested metric (units sold or GST-inclusive line revenue) among
     * Revenue_Recognized_Orders in {@code [from, to]}, at most {@code limit}
     * rows. Ties break by ascending product id for a stable order.
     */
    @Transactional(readOnly = true)
    public List<BestSeller> bestSellers(LocalDate from, LocalDate to, BestSellerMetric metric, int limit) {
        // ORDER BY column comes from the enum, never from user input.
        String orderBy = switch (metric) {
            case QUANTITY -> "total_quantity";
            case REVENUE -> "total_revenue";
        };
        String sql = """
                SELECT p.id AS product_id,
                       p.name AS product_name,
                       SUM(oi.qty) AS total_quantity,
                       COALESCE(SUM(oi.line_total), 0) AS total_revenue
                FROM order_items oi
                JOIN orders o           ON o.id = oi.order_id
                JOIN product_variants v ON v.id = oi.variant_id
                JOIN products p         ON p.id = v.product_id
                WHERE o.status <> 'REFUNDED' AND %s
                GROUP BY p.id, p.name
                ORDER BY %s DESC, p.id
                LIMIT ?
                """.formatted(RECOGNIZED_IN_RANGE, orderBy);

        return jdbc.query(sql, (rs, rowNum) -> new BestSeller(
                rs.getLong("product_id"),
                rs.getString("product_name"),
                rs.getLong("total_quantity"),
                money(rs.getBigDecimal("total_revenue"))),
                rangeStart(from), rangeEnd(to), limit);
    }

    /**
     * COD-versus-prepaid split (requirement 8.4): order count and GST-inclusive
     * revenue per payment mode over Revenue_Recognized_Orders in {@code [from, to]}.
     */
    @Transactional(readOnly = true)
    public PaymentSplit codVsPrepaid(LocalDate from, LocalDate to) {
        String sql = """
                SELECT COUNT(*)              FILTER (WHERE o.payment_mode = 'COD')    AS cod_count,
                       COALESCE(SUM(o.total) FILTER (WHERE o.payment_mode = 'COD'), 0)    AS cod_revenue,
                       COUNT(*)              FILTER (WHERE o.payment_mode = 'ONLINE') AS prepaid_count,
                       COALESCE(SUM(o.total) FILTER (WHERE o.payment_mode = 'ONLINE'), 0) AS prepaid_revenue
                FROM orders o
                WHERE o.status <> 'REFUNDED' AND %s
                """.formatted(RECOGNIZED_IN_RANGE);

        return jdbc.queryForObject(sql, (rs, rowNum) -> new PaymentSplit(
                rs.getLong("cod_count"),
                money(rs.getBigDecimal("cod_revenue")),
                rs.getLong("prepaid_count"),
                money(rs.getBigDecimal("prepaid_revenue"))),
                rangeStart(from), rangeEnd(to));
    }

    /** Visitor & page-view analytics over {@code [from, to]} plus today's total views (UTC). */
    @Transactional(readOnly = true)
    public VisitorStats visitorStats(LocalDate from, LocalDate to) {
        OffsetDateTime start = rangeStart(from);
        OffsetDateTime end = rangeEnd(to);
        OffsetDateTime todayStart = LocalDate.now(ZoneOffset.UTC).atStartOfDay().atOffset(ZoneOffset.UTC);

        String summarySql = """
                SELECT COUNT(*)                                            AS total_views,
                       COUNT(DISTINCT visitor_id)                          AS unique_visitors,
                       COUNT(*) FILTER (WHERE created_at >= ?)             AS today_views
                FROM page_views
                WHERE created_at >= ? AND created_at < ?
                """;
        var summary = jdbc.queryForObject(summarySql, (rs, rowNum) -> new long[] {
                rs.getLong("total_views"),
                rs.getLong("unique_visitors"),
                rs.getLong("today_views")
        }, todayStart, start, end);

        String topPagesSql = """
                SELECT path, COUNT(*) AS views
                FROM page_views
                WHERE created_at >= ? AND created_at < ?
                GROUP BY path
                ORDER BY views DESC, path ASC
                LIMIT 10
                """;
        List<VisitorStats.TopPage> topPages = jdbc.query(
                topPagesSql,
                (rs, rowNum) -> new VisitorStats.TopPage(rs.getString("path"), rs.getLong("views")),
                start, end);

        long[] counts = summary == null ? new long[] {0, 0, 0} : summary;
        return new VisitorStats(counts[0], counts[1], counts[2], topPages);
    }

    /** Active product variants at or below the low-stock threshold (default 5). */
    @Transactional(readOnly = true)
    public List<LowStockItem> lowStock(int threshold) {
        String sql = """
                SELECT p.id AS product_id, p.name AS product_name, p.slug AS product_slug,
                       v.sku, v.label AS variant_label, v.stock_qty
                FROM product_variants v
                JOIN products p ON p.id = v.product_id
                WHERE p.active = TRUE AND v.stock_qty <= ?
                ORDER BY v.stock_qty ASC, p.name ASC
                """;
        return jdbc.query(sql, (rs, rowNum) -> new LowStockItem(
                rs.getLong("product_id"),
                rs.getString("product_name"),
                rs.getString("product_slug"),
                rs.getString("sku"),
                rs.getString("variant_label"),
                rs.getInt("stock_qty")), threshold);
    }

    /** Inclusive range start: 00:00 UTC on {@code from}, bound as timestamptz. */
    private static OffsetDateTime rangeStart(LocalDate from) {
        return from.atStartOfDay().atOffset(ZoneOffset.UTC);
    }

    /** Exclusive range end: 00:00 UTC on the day after {@code to}, bound as timestamptz. */
    private static OffsetDateTime rangeEnd(LocalDate to) {
        return to.plusDays(1).atStartOfDay().atOffset(ZoneOffset.UTC);
    }

    /** Bucket start containing {@code date}, matching Postgres date_trunc (ISO Monday weeks). */
    private static LocalDate truncate(LocalDate date, Granularity g) {
        return switch (g) {
            case DAY -> date;
            case WEEK -> date.with(DayOfWeek.MONDAY);
            case MONTH -> date.withDayOfMonth(1);
        };
    }

    private static LocalDate next(LocalDate bucket, Granularity g) {
        return switch (g) {
            case DAY -> bucket.plusDays(1);
            case WEEK -> bucket.plusWeeks(1);
            case MONTH -> bucket.plusMonths(1);
        };
    }

    /** Normalizes DB sums to NUMERIC(10,2) scale. */
    private static BigDecimal money(BigDecimal value) {
        return value == null ? ZERO_MONEY : value.setScale(2, RoundingMode.HALF_UP);
    }
}
