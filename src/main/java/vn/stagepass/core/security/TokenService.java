package vn.stagepass.core.security;

import java.time.Instant;
import java.util.UUID;
import org.springframework.http.ResponseCookie;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import vn.stagepass.core.config.AppProperties;

/** Phát hành JWT phiên đăng nhập và tạo cookie httpOnly chứa nó. */
@Service
public class TokenService {
    public static final String COOKIE = "sp_session";

    private final JwtEncoder encoder;
    private final AppProperties props;

    public TokenService(JwtEncoder encoder, AppProperties props) {
        this.encoder = encoder;
        this.props = props;
    }

    public String issue(UUID userId, String role) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("stagepass")
                .subject(userId.toString())
                .issuedAt(now)
                .expiresAt(now.plus(props.tokenTtl()))
                .claim("role", role)
                // thời điểm cấp theo mili giây (iat chỉ tính theo giây), để thu hồi phiên chính xác khi đổi mật khẩu
                .claim("iat_ms", now.toEpochMilli())
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    /** Phạm vi của mã tải lên: chỉ dùng được cho POST /api/v1/media (xem SecurityConfig). */
    public static final String UPLOAD_SCOPE = "upload";
    public static final java.time.Duration UPLOAD_TTL = java.time.Duration.ofMinutes(10);

    /**
     * Mã ngắn hạn để trình duyệt tải ảnh / video thẳng lên API (khi web-app ở tên miền khác).
     * Bị lộ cũng chỉ tải được tệp lên tài khoản đó trong 10 phút; không đọc / sửa / xóa được gì.
     */
    public String issueUpload(UUID userId) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("stagepass")
                .subject(userId.toString())
                .issuedAt(now)
                .expiresAt(now.plus(UPLOAD_TTL))
                .claim("scope", UPLOAD_SCOPE)
                .claim("iat_ms", now.toEpochMilli())
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    public ResponseCookie sessionCookie(String token) {
        return base(token).maxAge(props.tokenTtl()).build();
    }

    public ResponseCookie clearCookie() {
        return base("").maxAge(0).build();
    }

    // SameSite=Lax: trình duyệt không gửi cookie trong các yêu cầu POST/PUT/DELETE từ trang web khác,
    // nên không cần thêm token CSRF cho API dùng JSON.
    private ResponseCookie.ResponseCookieBuilder base(String value) {
        return ResponseCookie.from(COOKIE, value).httpOnly(true).secure(props.cookieSecure()).sameSite("Lax").path("/");
    }
}
