package lab.zoo.service;

import lab.zoo.config.ZooProperties;
import lab.zoo.domain.AnimalType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Live popularity in Valkey sorted sets: exhibits in zoo:popularity:visits, animal types in
 * zoo:popularity:types. Accessed through
 * Spring Data Redis (Valkey speaks the same protocol).
 * All Valkey errors are swallowed: popularity then falls back to MySQL totals.
 */
@Component
public class RealtimeLeaderboard {

    static final String KEY = "zoo:popularity:visits";
    static final String TYPES_KEY = "zoo:popularity:types";
    private static final Logger log = LoggerFactory.getLogger(RealtimeLeaderboard.class);

    private final StringRedisTemplate valkey;

    public RealtimeLeaderboard(ObjectProvider<StringRedisTemplate> valkey, ZooProperties props) {
        this.valkey = props.valkey().enabled() ? valkey.getIfAvailable() : null;
    }

    public void visited(String siteCode, AnimalType type) {
        if (valkey == null) return;
        try {
            valkey.opsForZSet().incrementScore(KEY, siteCode, 1);
            valkey.opsForZSet().incrementScore(TYPES_KEY, type.name(), 1);
        } catch (RuntimeException e) {
            log.warn("valkey leaderboard update failed: {}", e.toString());
        }
    }

    /** @return site code -> visits, highest first; empty if Valkey is disabled or unavailable */
    public Optional<Map<String, Long>> top(int n) {
        if (valkey == null) return Optional.empty();
        try {
            Set<ZSetOperations.TypedTuple<String>> tuples = valkey.opsForZSet().reverseRangeWithScores(KEY, 0, n - 1);
            Map<String, Long> out = new LinkedHashMap<>();
            if (tuples != null) {
                for (var t : tuples) {
                    out.put(t.getValue(), t.getScore() == null ? 0L : t.getScore().longValue());
                }
            }
            return Optional.of(out);
        } catch (RuntimeException e) {
            log.warn("valkey leaderboard read failed: {}", e.toString());
            return Optional.empty();
        }
    }
}
