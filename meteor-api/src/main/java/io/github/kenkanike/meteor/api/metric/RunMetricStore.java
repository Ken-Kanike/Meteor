package io.github.kenkanike.meteor.api.metric;

import io.github.kenkanike.meteor.core.metrics.SecondMetrics;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Stores per-second rollups with plain SQL. A second sent twice replaces the first copy, so retries are safe.
 */
@Repository
public class RunMetricStore {

    private static final String UPSERT = """
            insert into run_metric (run_id, epoch_second, label, samples, errors,
                                    p50_ms, p90_ms, p95_ms, p99_ms, max_ms, bytes)
            values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            on conflict (run_id, epoch_second, label) do update set
                samples = excluded.samples, errors = excluded.errors,
                p50_ms = excluded.p50_ms, p90_ms = excluded.p90_ms, p95_ms = excluded.p95_ms,
                p99_ms = excluded.p99_ms, max_ms = excluded.max_ms, bytes = excluded.bytes
            """;

    private final JdbcTemplate jdbc;
    private final JdbcClient client;

    public RunMetricStore(JdbcTemplate jdbc, JdbcClient client) {
        this.jdbc = jdbc;
        this.client = client;
    }

    public void save(UUID runId, List<SecondMetrics> rows) {
        jdbc.batchUpdate(UPSERT, rows, 500, (ps, row) -> {
            ps.setObject(1, runId);
            ps.setLong(2, row.epochSecond());
            ps.setString(3, row.label());
            ps.setLong(4, row.samples());
            ps.setLong(5, row.errors());
            ps.setLong(6, row.p50Ms());
            ps.setLong(7, row.p90Ms());
            ps.setLong(8, row.p95Ms());
            ps.setLong(9, row.p99Ms());
            ps.setLong(10, row.maxMs());
            ps.setLong(11, row.bytes());
        });
    }

    /**
     * Reads a run's rows in time order.
     *
     * @param runId the run
     * @param label one label, or null for every label
     * @return rows, oldest first
     */
    public List<SecondMetrics> find(UUID runId, String label) {
        return client.sql("""
                        select epoch_second, label, samples, errors, p50_ms, p90_ms, p95_ms, p99_ms, max_ms, bytes
                        from run_metric
                        where run_id = :run and (cast(:label as varchar) is null or label = :label)
                        order by epoch_second, label
                        """)
                .param("run", runId)
                .param("label", label)
                .query((rs, n) -> new SecondMetrics(rs.getLong(1), rs.getString(2), rs.getLong(3), rs.getLong(4),
                        rs.getLong(5), rs.getLong(6), rs.getLong(7), rs.getLong(8), rs.getLong(9), rs.getLong(10)))
                .list();
    }

    /**
     * Deletes per-request rows older than the cut-off. The {@code ALL} rows are kept so old runs still have a chart.
     *
     * @param before cut-off
     * @return rows deleted
     */
    public int deleteLabelRowsBefore(Instant before) {
        return client.sql("delete from run_metric where label <> :all and epoch_second < :before")
                .param("all", SecondMetrics.ALL)
                .param("before", before.getEpochSecond())
                .update();
    }
}
