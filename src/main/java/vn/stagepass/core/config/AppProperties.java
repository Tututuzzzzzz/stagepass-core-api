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
        Bank bank,
        List<String> allowedOrigins,
        List<String> adminEmails) {

    /**
     * Tài khoản nhận chuyển khoản nạp Xu (hiển thị cùng mã VietQR). Chưa khai báo đủ thì tính năng nạp Xu bị tắt.
     * bin: mã ngân hàng 6 số theo NAPAS (vd. MB Bank 970422).
     */
    public record Bank(String name, String bin, String account, String holder) {
        public boolean configured() {
            return notBlank(name) && bin != null && bin.matches("[0-9]{6}") && notBlank(account) && notBlank(holder);
        }

        private static boolean notBlank(String s) {
            return s != null && !s.isBlank();
        }
    }

    public AppProperties {
        if (bank == null) bank = new Bank(null, null, null, null);
        if (jwtSecret == null || jwtSecret.length() < 32) {
            throw new IllegalStateException("stagepass.jwt-secret phải dài ít nhất 32 ký tự");
        }
        if (tokenTtl == null) tokenTtl = Duration.ofDays(7);
        if (allowedOrigins == null) allowedOrigins = List.of();
        adminEmails = adminEmails == null ? List.of()
                : adminEmails.stream().map(e -> e.trim().toLowerCase(java.util.Locale.ROOT)).filter(e -> !e.isEmpty()).toList();
    }
}
