package net.studio1122.changi1122.portfoliowebsite.domain.admin;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
class LoginLogServiceTest {

    @Autowired
    MongoTemplate mongoTemplate;
    @Autowired
    LoginLogService loginLogService;

    @AfterEach
    void tearDown() {
        mongoTemplate.dropCollection(LoginLog.class);
    }

    @DisplayName("로그인 성공과 실패를 기록한다.")
    @Test
    void record() {
        // when
        loginLogService.recordSuccess("test", "127.0.0.1");
        loginLogService.recordFailure("test", "127.0.0.1");

        // then
        assertThat(mongoTemplate.count(new Query(), LoginLog.class)).isEqualTo(2);
        assertThat(mongoTemplate.findAll(LoginLog.class))
                .anyMatch(log -> log.getLoginId().equals("test") && log.getIp().equals("127.0.0.1") && log.isSuccess())
                .anyMatch(log -> log.getLoginId().equals("test") && log.getIp().equals("127.0.0.1") && !log.isSuccess());
    }

    @DisplayName("최근 15분 이내 로그인 실패가 5회 이상이면 로그인을 차단한다.")
    @Test
    void blockedAfterFiveFailures() {
        // given
        for (int i = 0; i < 5; i++) {
            loginLogService.recordFailure("test", "127.0.0.1");
        }

        // when then
        assertThatThrownBy(() -> loginLogService.assertNotBlocked("127.0.0.1"))
                .isInstanceOf(LoginBlockedException.class)
                .satisfies(e -> {
                    Duration remaining = ((LoginBlockedException) e).getRemainingTime();
                    assertThat(remaining).isPositive().isLessThanOrEqualTo(Duration.ofMinutes(15));
                });
    }

    @DisplayName("로그인 실패가 4회면 로그인을 차단하지 않는다.")
    @Test
    void notBlockedUnderFiveFailures() {
        // given
        for (int i = 0; i < 4; i++) {
            loginLogService.recordFailure("test", "127.0.0.1");
        }

        // when then
        assertThatCode(() -> loginLogService.assertNotBlocked("127.0.0.1"))
                .doesNotThrowAnyException();
    }

    @DisplayName("로그인 성공 시 실패 기록이 삭제되어 실패 횟수가 초기화된다.")
    @Test
    void successResetsFailedAttempts() {
        // given
        for (int i = 0; i < 4; i++) {
            loginLogService.recordFailure("test", "127.0.0.1");
        }

        // when
        loginLogService.recordSuccess("test", "127.0.0.1");
        loginLogService.recordFailure("test", "127.0.0.1");

        // then : 실패 로그는 성공 기록으로 삭제된 뒤 1건만 남아 차단되지 않는다.
        assertThat(mongoTemplate.count(Query.query(Criteria.where("ip").is("127.0.0.1").and("success").is(false)),
                LoginLog.class)).isEqualTo(1);
        assertThatCode(() -> loginLogService.assertNotBlocked("127.0.0.1"))
                .doesNotThrowAnyException();
    }

    @DisplayName("다른 IP의 실패 기록은 차단에 영향을 주지 않는다.")
    @Test
    void blockedPerIp() {
        // given
        for (int i = 0; i < 5; i++) {
            loginLogService.recordFailure("test", "127.0.0.1");
        }

        // when then
        assertThatThrownBy(() -> loginLogService.assertNotBlocked("127.0.0.1"))
                .isInstanceOf(LoginBlockedException.class);
        assertThatCode(() -> loginLogService.assertNotBlocked("127.0.0.2"))
                .doesNotThrowAnyException();
    }

    @DisplayName("15분을 넘긴 실패 기록은 차단에 영향을 주지 않는다.")
    @Test
    void expiredFailuresDoNotBlock() {
        // given : 20분 전 실패 기록 5건
        for (int i = 0; i < 5; i++) {
            mongoTemplate.insert(LoginLog.builder()
                    .loginId("test")
                    .ip("127.0.0.1")
                    .success(false)
                    .createdAt(Instant.now().minus(Duration.ofMinutes(20)))
                    .build());
        }

        // when then
        assertThatCode(() -> loginLogService.assertNotBlocked("127.0.0.1"))
                .doesNotThrowAnyException();
    }
}
