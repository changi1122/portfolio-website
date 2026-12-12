package net.studio1122.changi1122.portfoliowebsite.domain.admin;

import java.time.Duration;

public class LoginBlockedException extends RuntimeException {

    private final Duration remainingTime;

    public LoginBlockedException(Duration remainingTime) {
        super("로그인 시도가 너무 많아 일시적으로 차단되었습니다. " + Math.max(1, remainingTime.toMinutes()) + "분 후 다시 시도해주세요.");
        this.remainingTime = remainingTime;
    }

    public Duration getRemainingTime() {
        return remainingTime;
    }
}
