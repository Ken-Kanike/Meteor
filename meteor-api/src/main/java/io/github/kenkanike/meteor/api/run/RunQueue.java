package io.github.kenkanike.meteor.api.run;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Hands queued runs to runners, one at a time.
 *
 * <p>Claiming uses {@code FOR UPDATE SKIP LOCKED}, so two runners polling at the same moment never take the same run.
 */
@Component
public class RunQueue {

    private final JdbcTemplate jdbc;

    public RunQueue(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Claims the oldest queued run this runner may take: one pinned to it, or one of its owner's unpinned runs.
     *
     * @param runnerId the polling runner
     * @param userId the runner's owner
     * @return the claimed run id, if any
     */
    public Optional<UUID> claim(UUID runnerId, UUID userId) {
        List<UUID> ids = jdbc.queryForList("""
                update run set status = 'CLAIMED', runner_id = ?
                where id = (
                    select id from run
                    where user_id = ? and status = 'QUEUED' and (runner_id is null or runner_id = ?)
                    order by created_at
                    limit 1
                    for update skip locked)
                returning id
                """, UUID.class, runnerId, userId, runnerId);
        return ids.stream().findFirst();
    }
}
