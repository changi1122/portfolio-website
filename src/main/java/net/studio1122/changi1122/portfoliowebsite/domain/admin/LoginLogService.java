package net.studio1122.changi1122.portfoliowebsite.domain.admin;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
public class LoginLogService {

    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final Duration BLOCK_WINDOW = Duration.ofMinutes(15);
    private static final Duration LOG_RETENTION = Duration.ofDays(30);
    private static final int RECENT_LOG_LIMIT = 30;

    private final MongoTemplate mongoTemplate;

    @PostConstruct
    void createIndexes() {
        // TTL 인덱스 : 로그인 로그는 30일 후 자동 삭제
        mongoTemplate.indexOps(LoginLog.class)
                .createIndex(new Index().on("createdAt", Sort.Direction.ASC).expire(LOG_RETENTION));

        // 실패 횟수 조회 / 실패 로그 삭제를 위한 복합 인덱스
        mongoTemplate.indexOps(LoginLog.class)
                .createIndex(new Index().on("ip", Sort.Direction.ASC)
                        .on("success", Sort.Direction.ASC)
                        .on("createdAt", Sort.Direction.ASC));
    }

    /**
     * 로그인 가능한 상태인지 확인한다.
     * 같은 IP에서 최근 15분 이내 로그인 실패가 5회 이상이면 로그인을 차단한다.
     */
    public void assertNotBlocked(String ip) {
        List<Instant> failedAt = findFailedAt(ip);
        if (failedAt.size() < MAX_FAILED_ATTEMPTS) {
            return;
        }

        // 차단 해제는 창 내 실패 수가 5회 미만으로 내려가는 시점,
        // 즉 가장 오래된 실패 로그 중 (size - MAX_FAILED_ATTEMPTS + 1)번째가 창을 벗어나는 시각
        Instant unlockAt = failedAt.get(failedAt.size() - MAX_FAILED_ATTEMPTS).plus(BLOCK_WINDOW);
        throw new LoginBlockedException(Duration.between(Instant.now(), unlockAt));
    }

    /**
     * 로그인 성공을 기록하고, 해당 IP의 실패 로그를 삭제하여 실패 횟수를 초기화한다.
     */
    public void recordSuccess(String loginId, String ip) {
        mongoTemplate.insert(LoginLog.builder()
                .loginId(loginId)
                .ip(ip)
                .success(true)
                .createdAt(Instant.now())
                .build());

        mongoTemplate.remove(Query.query(Criteria.where("ip").is(ip).and("success").is(false)), LoginLog.class);
    }

    /**
     * 로그인 실패를 기록한다.
     */
    public void recordFailure(String loginId, String ip) {
        mongoTemplate.insert(LoginLog.builder()
                .loginId(loginId)
                .ip(ip)
                .success(false)
                .createdAt(Instant.now())
                .build());
    }

    /**
     * 최근 로그인 시도 로그를 최신 순으로 최대 30건 조회한다.
     */
    public List<LoginLog> findRecentLogs() {
        Query query = new Query()
                .with(Sort.by(Sort.Direction.DESC, "createdAt"))
                .limit(RECENT_LOG_LIMIT);

        return mongoTemplate.find(query, LoginLog.class);
    }

    private List<Instant> findFailedAt(String ip) {
        Query query = Query.query(Criteria.where("ip").is(ip)
                        .and("success").is(false)
                        .and("createdAt").gte(Instant.now().minus(BLOCK_WINDOW)))
                .with(Sort.by(Sort.Direction.ASC, "createdAt"));

        return mongoTemplate.find(query, LoginLog.class).stream()
                .map(LoginLog::getCreatedAt)
                .toList();
    }
}
