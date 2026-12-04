package vn.stagepass.core.user;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Component;
import vn.stagepass.core.config.AppProperties;

/**
 * Gửi email văn bản thuần. Ba cách, theo thứ tự ưu tiên:
 * <ol>
 *   <li>API HTTPS của Brevo (MAIL_BREVO_API_KEY): chạy được cả khi nhà cung cấp chặn cổng SMTP (vd. Render Free).</li>
 *   <li>SMTP (MAIL_HOST, MAIL_PORT, MAIL_USERNAME, MAIL_PASSWORD).</li>
 *   <li>Chưa cấu hình: chỉ ghi nội dung vào log, để thử trên máy. Khi chạy thật ProductionGuard bắt buộc một trong hai cách trên.</li>
 * </ol>
 */
@Component
public class Mailer {
    private static final Logger log = LoggerFactory.getLogger(Mailer.class);

    private final AppProperties.Mail cfg;
    private final JavaMailSenderImpl smtp;
    private final HttpClient http;
    private final ObjectMapper json = new ObjectMapper();
    private final URI brevoUrl;

    public Mailer(AppProperties props, @Value("${stagepass.mail.brevo-api-url:https://api.brevo.com/v3/smtp/email}") String brevoUrl) {
        this.cfg = props.mail();
        this.brevoUrl = URI.create(brevoUrl);
        if (cfg.useBrevo()) {
            smtp = null;
            http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
            log.info("Gửi email qua API Brevo");
        } else if (cfg.configured()) {
            http = null;
            smtp = new JavaMailSenderImpl();
            smtp.setHost(cfg.host());
            smtp.setPort(cfg.port() == null ? 587 : cfg.port());
            smtp.setUsername(cfg.username());
            smtp.setPassword(cfg.password());
            smtp.setDefaultEncoding("UTF-8");
            Properties p = smtp.getJavaMailProperties();
            p.put("mail.smtp.auth", String.valueOf(cfg.username() != null && !cfg.username().isBlank()));
            p.put("mail.smtp.starttls.enable", "true");
            p.put("mail.smtp.connectiontimeout", "10000");
            p.put("mail.smtp.timeout", "10000");
        } else {
            smtp = null;
            http = null;
            log.warn("Chưa cấu hình gửi email: nội dung email chỉ được ghi vào log (không dùng cách này khi chạy thật)");
        }
    }

    public void send(String to, String subject, String text) {
        if (http != null) {
            sendBrevo(to, subject, text);
        } else if (smtp != null) {
            SimpleMailMessage m = new SimpleMailMessage();
            m.setFrom(from());
            m.setTo(to);
            m.setSubject(subject);
            m.setText(text);
            smtp.send(m);
        } else {
            log.warn("[email chưa gửi — chưa cấu hình gửi email] Tới: {} | {}\n{}", to, subject, text);
        }
    }

    private void sendBrevo(String to, String subject, String text) {
        try {
            String body = json.writeValueAsString(Map.of(
                    "sender", Map.of("email", from(), "name", "Stagepass"),
                    "to", List.of(Map.of("email", to)),
                    "subject", subject,
                    "textContent", text));
            HttpRequest req = HttpRequest.newBuilder(brevoUrl)
                    .timeout(Duration.ofSeconds(15))
                    .header("api-key", cfg.brevoApiKey())
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();
            HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() / 100 != 2) {
                throw new IllegalStateException("Brevo trả lỗi " + res.statusCode() + ": " + res.body());
            }
        } catch (IOException e) {
            throw new IllegalStateException("Không gọi được API Brevo", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Gửi email bị gián đoạn", e);
        }
    }

    private String from() {
        return cfg.from() != null && !cfg.from().isBlank() ? cfg.from() : cfg.username();
    }
}
