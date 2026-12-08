package qltv.statistics;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

@Service
public class StatisticsService {

    private final JdbcTemplate jdbcTemplate;

    public StatisticsService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Map<String, Object> getDashboardStats() {
        Map<String, Object> stats = new HashMap<>();

        // 1. Thẻ KPI tổng quan
        stats.put("totalBooks", queryLong("SELECT COUNT(*) FROM books"));
        stats.put("totalCopies", queryLong("SELECT COUNT(*) FROM book_copies"));
        stats.put("availableCopies", queryLong("SELECT COUNT(*) FROM book_copies WHERE status = 'AVAILABLE'"));
        stats.put("totalReaders", queryLong("SELECT COUNT(*) FROM readers WHERE active = 1"));
        stats.put("borrowingCount", queryLong("SELECT COUNT(*) FROM borrows WHERE status = 'BORROWING'"));
        stats.put("overdueCount", queryLong("SELECT COUNT(*) FROM borrows WHERE status = 'OVERDUE'"));
        stats.put("totalDigital", queryLong("SELECT COUNT(*) FROM digital_resources WHERE active = 1"));
        stats.put("totalViews", queryLong("SELECT COUNT(*) FROM access_logs"));
        stats.put("totalFine", queryDecimal("SELECT COALESCE(SUM(fine), 0) FROM borrow_items"));

        // 2. Thống kê sách theo thể loại
        var booksByCategory = jdbcTemplate.queryForList("""
            SELECT c.name AS label, COUNT(b.id) AS total
            FROM categories c
            LEFT JOIN books b ON c.id = b.category_id
            GROUP BY c.id, c.name
            ORDER BY total DESC
        """);
        stats.put("booksByCategory", booksByCategory);

        // 3. Thống kê trạng thái phiếu mượn
        var borrowsByStatus = jdbcTemplate.queryForList("""
            SELECT status, COUNT(*) AS total
            FROM borrows
            GROUP BY status
        """);
        stats.put("borrowsByStatus", borrowsByStatus);

        // 4. Top 5 Tài liệu số truy cập nhiều nhất
        var topDigital = jdbcTemplate.queryForList("""
            SELECT d.id, d.title, COALESCE(d.format, 'N/A') AS format,
                   COALESCE(a.name, 'Chưa rõ') AS author,
                   COUNT(l.id) AS views
            FROM digital_resources d
            LEFT JOIN authors a ON d.author_id = a.id
            LEFT JOIN access_logs l ON d.id = l.resource_id
            GROUP BY d.id, d.title, d.format, a.name
            ORDER BY views DESC, d.id DESC
            LIMIT 5
        """);
        stats.put("topDigital", topDigital);

        // 5. Top 5 Sách được mượn nhiều nhất
        var topBooks = jdbcTemplate.queryForList("""
            SELECT b.title, COALESCE(a.name, 'Chưa rõ') AS author, COUNT(bi.id) AS borrowCount
            FROM books b
            LEFT JOIN authors a ON b.author_id = a.id
            LEFT JOIN book_copies bc ON b.id = bc.book_id
            LEFT JOIN borrow_items bi ON bc.id = bi.copy_id
            GROUP BY b.id, b.title, a.name
            ORDER BY borrowCount DESC
            LIMIT 5
        """);
        stats.put("topBooks", topBooks);

        return stats;
    }

    private long queryLong(String sql) {
        Long val = jdbcTemplate.queryForObject(sql, Long.class);
        return val != null ? val : 0L;
    }

    private BigDecimal queryDecimal(String sql) {
        BigDecimal val = jdbcTemplate.queryForObject(sql, BigDecimal.class);
        return val != null ? val : BigDecimal.ZERO;
    }
}