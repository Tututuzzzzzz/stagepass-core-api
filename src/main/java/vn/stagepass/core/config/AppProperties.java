package vn.stagepass.core.config;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "stagepass")
public record AppProperties(
        String jwtSecret,
        Duration tokenTtl,
        boolean cookieSecure,
        String storageDir,
        String webhookSecret,
        boolean simulatePayments,
        List<String> allowedOrigins) {

    public AppProperties {
        if (jwtSecret == null || jwtSecret.length() < 32) {
            throw new IllegalStateException("stagepass.jwt-secret phải dài ít nhất 32 ký tự");
        }
        if (tokenTtl == null) tokenTtl = Duration.ofDays(7);
        if (allowedOrigins == null) allowedOrigins = List.of();
    }
}
