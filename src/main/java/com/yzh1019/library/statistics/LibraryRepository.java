package com.yzh1019.library.statistics;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Repository;

import java.util.LinkedHashMap;
import java.util.Map;

import static com.yzh1019.library.statistics.LibraryModels.*;

@Repository
public class LibraryRepository {
    private final JdbcTemplate jdbc;

    public LibraryRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    Meta meta() {
        return jdbc.query(
                "SELECT MAX(stat_time) AS stat_time, COUNT(DISTINCT stat_time) AS batch_number FROM library_stats",
                rs -> {
                    if (!rs.next() || rs.getString("stat_time") == null) {
                        return new Meta(false, 0, null);
                    }
                    return new Meta(true, rs.getLong("batch_number"), rs.getString("stat_time"));
                });
    }

    Map<String, Double> values(String metric, String statTime) {
        Map<String, Double> values = new LinkedHashMap<>();
        jdbc.query(
                "SELECT biz_key, MAX(biz_value) AS biz_value FROM library_stats "
                        + "WHERE metric = ? AND stat_time = ? GROUP BY biz_key ORDER BY biz_key",
                (RowCallbackHandler) rs -> values.put(rs.getString("biz_key"),
                        rs.getObject("biz_value") == null ? 0.0 : rs.getDouble("biz_value")),
                metric, statTime);
        return values;
    }

    Double previousBorrowRate(String currentStatTime) {
        return jdbc.query(
                "SELECT MAX(biz_value) FROM library_stats WHERE metric = 'overview' AND biz_key = 'borrow_rate' "
                        + "AND stat_time = (SELECT MAX(stat_time) FROM library_stats WHERE stat_time < ?)",
                rs -> rs.next() && rs.getObject(1) != null ? rs.getDouble(1) : null,
                currentStatTime);
    }
}
