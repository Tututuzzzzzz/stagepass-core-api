package vn.stagepass.core.config;

import jakarta.annotation.PostConstruct;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Chạy thật (profile "prod"): từ chối khởi động nếu còn khóa / mật khẩu mặc định dùng khi phát triển hoặc thiếu cấu hình
 * bắt buộc. Thà không lên còn hơn chạy với khóa JWT ai cũng biết (giả mạo được mọi phiên đăng nhập).
 */
@Component
@Profile("prod")
public class ProductionGuard {
    static final Set<String> DEV_SECRETS = Set.of(
            "dev-only-secret-change-me-0123456789abcdef", "dev-webhook-secret", "stagepass_dev");

    private final AppProperties props;
    private final String dbPassword;

    public ProductionGuard(AppProperties props, @Value("${spring.datasource.password:}") String dbPassword) {
        this.props = props;
        this.dbPassword = dbPassword;
    }

    @PostConstruct
    void check() {
        List<String> problems = problems(props, dbPassword);
        if (!problems.isEmpty()) {
            throw new IllegalStateException("Cấu hình chưa đủ an toàn để chạy thật (profile prod):\n - " + String.join("\n - ", problems));
        }
    }

    /** Danh sách vấn đề (rỗng nếu ổn). Tách riêng để kiểm thử. */
    static List<String> problems(AppProperties p, String dbPassword) {
        List<String> out = new ArrayList<>();
        // 40 ký tự: đủ cho khóa 256 bit dạng base64 (Render "generateValue" sinh 44 ký tự)
        if (DEV_SECRETS.contains(p.jwtSecret()) || p.jwtSecret().length() < 40) {
            out.add("JWT_SECRET: đặt chuỗi ngẫu nhiên riêng, ít nhất 40 ký tự (vd. openssl rand -base64 48)");
        }
        if (p.webhookSecret() == null || DEV_SECRETS.contains(p.webhookSecret()) || p.webhookSecret().length() < 24) {
            out.add("WEBHOOK_SECRET: đặt chuỗi ngẫu nhiên riêng, ít nhất 24 ký tự");
        }
        if (dbPassword == null || dbPassword.isBlank() || DEV_SECRETS.contains(dbPassword)) {
            out.add("DB_PASSWORD: không dùng mật khẩu database mặc định");
        }
        if (!p.cookieSecure()) out.add("COOKIE_SECURE=true: cookie phiên chỉ gửi qua HTTPS");
        if (!p.webUrl().startsWith("https://")) out.add("WEB_URL: địa chỉ web-app chạy HTTPS (vd. https://stagepass.vn)");
        if (p.allowedOrigins().isEmpty() || p.allowedOrigins().stream().anyMatch(o -> !o.startsWith("https://"))) {
            out.add("ALLOWED_ORIGINS: chỉ gồm các tên miền HTTPS của web-app và trang quản trị, không có localhost");
        }
        if (!p.mediaBaseUrl().isEmpty() && !p.mediaBaseUrl().startsWith("https://")) {
            out.add("MEDIA_BASE_URL: phải là địa chỉ HTTPS của API (hoặc để trống)");
        }
        if (!p.mail().configured()) {
            out.add("Email: đặt MAIL_BREVO_API_KEY (gửi qua API Brevo) hoặc MAIL_HOST / MAIL_USERNAME / MAIL_PASSWORD (SMTP) để gửi email đặt lại mật khẩu");
        }
        if (p.mail().configured() && (p.mail().from() == null || p.mail().from().isBlank())) {
            out.add("MAIL_FROM: địa chỉ email gửi đi (với Brevo: địa chỉ đã xác minh trong tài khoản Brevo)");
        }
        return out;
    }
}
