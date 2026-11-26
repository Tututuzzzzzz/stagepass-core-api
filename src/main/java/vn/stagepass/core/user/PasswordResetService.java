package vn.stagepass.core.user;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.stagepass.core.common.ApiException;
import vn.stagepass.core.config.AppProperties;

/**
 * Quên mật khẩu: gửi link có mã ngẫu nhiên (hiệu lực 30 phút, dùng một lần) tới email đã đăng ký.
 * Luôn trả lời giống nhau dù email có tồn tại hay không, để không lộ email nào đã đăng ký.
 */
@Service
public class PasswordResetService {
    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(PasswordResetService.class);
    static final Duration TTL = Duration.ofMinutes(30);
    /** Tối đa số email đặt lại mật khẩu gửi cho một tài khoản trong một giờ. */
    static final int MAX_PER_HOUR = 3;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserRepository users;
    private final PasswordResetRepository resets;
    private final PasswordEncoder encoder;
    private final Mailer mailer;
    private final AppProperties props;

    public PasswordResetService(UserRepository users, PasswordResetRepository resets, PasswordEncoder encoder, Mailer mailer, AppProperties props) {
        this.users = users;
        this.resets = resets;
        this.encoder = encoder;
        this.mailer = mailer;
        this.props = props;
    }

    @Transactional
    public void request(String email) {
        if (email == null || email.isBlank() || email.length() > 254) return;
        User u = users.findByEmailIgnoreCase(email.trim()).orElse(null);
        if (u == null || u.getStatus() != User.Status.ACTIVE) return;
        Instant now = Instant.now();
        if (resets.countByUserIdAndCreatedAtAfter(u.getId(), now.minus(Duration.ofHours(1))) >= MAX_PER_HOUR) return;

        byte[] raw = new byte[32];
        RANDOM.nextBytes(raw);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        resets.save(new PasswordReset(u.getId(), hash(token), now.plus(TTL)));

        String link = props.webUrl() + "/reset-password?token=" + token;
        try {
            mailer.send(u.getEmail(), "Đặt lại mật khẩu Stagepass", body(u, link));
        } catch (RuntimeException e) {
            // không báo lỗi ra ngoài: câu trả lời phải giống hệt trường hợp email không tồn tại
            log.error("Không gửi được email đặt lại mật khẩu cho @{}", u.getUsername(), e);
        }
    }

    private static String body(User u, String link) {
        return """
                Chào %s,

                Ai đó (hy vọng là bạn) vừa yêu cầu đặt lại mật khẩu cho tài khoản Stagepass @%s.
                Mở link dưới đây để đặt mật khẩu mới (hiệu lực 30 phút, dùng được một lần):

                %s

                Nếu không phải bạn yêu cầu, hãy bỏ qua email này, mật khẩu của bạn vẫn giữ nguyên.

                Stagepass
                """.formatted(u.getDisplayName(), u.getUsername(), link);
    }

    /** Đặt mật khẩu mới bằng mã trong link. Trả về tài khoản để đăng nhập luôn. Mọi phiên cũ bị đăng xuất. */
    @Transactional
    public User reset(String token, String newPassword) {
        Instant now = Instant.now();
        PasswordReset r = token == null || token.isBlank() ? null : resets.findByTokenHash(hash(token.trim())).orElse(null);
        if (r == null || !r.usable(now)) {
            throw ApiException.badRequest("bad_token", "Link đặt lại mật khẩu không hợp lệ hoặc đã hết hạn, hãy yêu cầu link mới");
        }
        String pe = UserRules.passwordError(newPassword);
        if (pe != null) throw ApiException.badRequest("bad_password", pe);
        User u = users.findById(r.getUserId()).orElseThrow(() -> ApiException.badRequest("bad_token", "Link đặt lại mật khẩu không hợp lệ"));
        if (u.getStatus() != User.Status.ACTIVE) throw ApiException.forbidden("Tài khoản này đã bị khóa");
        u.changeCredentials(encoder.encode(newPassword));
        resets.useAll(u.getId(), now);
        return u;
    }

    static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
