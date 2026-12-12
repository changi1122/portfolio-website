package net.studio1122.changi1122.portfoliowebsite.domain.admin;

import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Getter
@Setter
@Document("loginLog")
public class LoginLog {

    String loginId;
    String ip;
    boolean success;
    Instant createdAt;

    @Builder
    public LoginLog(String loginId, String ip, boolean success, Instant createdAt) {
        this.loginId = loginId;
        this.ip = ip;
        this.success = success;
        this.createdAt = createdAt;
    }
}
