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
        List<String> adminEmails,
        String webUrl,
        String googleClientId,
        Mail mail,
        String mediaBaseUrl) {

    /**
     * Gửi email (link đặt lại mật khẩu): qua API HTTPS của Brevo nếu có brevoApiKey (dùng được cả khi nhà cung cấp chặn
     * cổng SMTP, vd. Render Free), nếu không thì qua SMTP. Chưa cấu hình gì: link chỉ được ghi vào log (khi phát triển).
     */
    public record Mail(String host, Integer port, String username, String password, String from, String brevoApiKey) {
        public boolean useBrevo() {
            return brevoApiKey != null && !brevoApiKey.isBlank();
        }

        public boolean configured() {
            return useBrevo() || (host != null && !host.isBlank());
        }
    }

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
        if (mail == null) mail = new Mail(null, null, null, null, null, null);
        if (webUrl == null || webUrl.isBlank()) webUrl = "http://localhost:3000";
        webUrl = webUrl.replaceAll("/+$", "");
        if (googleClientId != null && googleClientId.isBlank()) googleClientId = null;
        mediaBaseUrl = mediaBaseUrl == null ? "" : mediaBaseUrl.trim().replaceAll("/+$", "");
        if (jwtSecret == null || jwtSecret.length() < 32) {
            throw new IllegalStateException("stagepass.jwt-secret phải dài ít nhất 32 ký tự");
        }
        if (tokenTtl == null) tokenTtl = Duration.ofDays(7);
        if (allowedOrigins == null) allowedOrigins = List.of();
        adminEmails = adminEmails == null ? List.of()
                : adminEmails.stream().map(e -> e.trim().toLowerCase(java.util.Locale.ROOT)).filter(e -> !e.isEmpty()).toList();
    }
}
