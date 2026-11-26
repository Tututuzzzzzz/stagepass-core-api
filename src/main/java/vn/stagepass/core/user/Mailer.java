package vn.stagepass.core.user;

import java.util.Properties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Component;
import vn.stagepass.core.config.AppProperties;

/**
 * Gửi email văn bản thuần qua SMTP (cấu hình MAIL_*). Chưa cấu hình MAIL_HOST thì chỉ ghi nội dung vào log,
 * để thử trên máy được mà không cần máy chủ email. Khi chạy thật bắt buộc cấu hình SMTP.
 */
@Component
public class Mailer {
    private static final Logger log = LoggerFactory.getLogger(Mailer.class);

    private final AppProperties.Mail cfg;
    private final JavaMailSenderImpl sender;

    public Mailer(AppProperties props) {
        this.cfg = props.mail();
        if (cfg.configured()) {
            sender = new JavaMailSenderImpl();
            sender.setHost(cfg.host());
            sender.setPort(cfg.port() == null ? 587 : cfg.port());
            sender.setUsername(cfg.username());
            sender.setPassword(cfg.password());
            sender.setDefaultEncoding("UTF-8");
            Properties p = sender.getJavaMailProperties();
            p.put("mail.smtp.auth", String.valueOf(cfg.username() != null && !cfg.username().isBlank()));
            p.put("mail.smtp.starttls.enable", "true");
            p.put("mail.smtp.connectiontimeout", "10000");
            p.put("mail.smtp.timeout", "10000");
        } else {
            sender = null;
            log.warn("Chưa cấu hình MAIL_HOST: email sẽ chỉ được ghi vào log (không dùng cách này khi chạy thật)");
        }
    }

    public void send(String to, String subject, String text) {
        if (sender == null) {
            log.warn("[email chưa gửi — thiếu MAIL_HOST] Tới: {} | {}\n{}", to, subject, text);
            return;
        }
        SimpleMailMessage m = new SimpleMailMessage();
        m.setFrom(cfg.from() != null && !cfg.from().isBlank() ? cfg.from() : cfg.username());
        m.setTo(to);
        m.setSubject(subject);
        m.setText(text);
        sender.send(m);
    }
}
