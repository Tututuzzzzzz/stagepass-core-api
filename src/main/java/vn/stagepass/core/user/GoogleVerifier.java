package vn.stagepass.core.user;

import java.util.List;
import java.util.Set;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;
import vn.stagepass.core.common.ApiException;
import vn.stagepass.core.config.AppProperties;

/**
 * Xác minh ID token do nút "Đăng nhập bằng Google" (Google Identity Services) trả về:
 * chữ ký theo khóa công khai của Google, người phát hành, hạn dùng, và token được cấp cho đúng Client ID của Stagepass.
 */
@Component
public class GoogleVerifier {
    private static final String JWKS = "https://www.googleapis.com/oauth2/v3/certs";
    private static final Set<String> ISSUERS = Set.of("accounts.google.com", "https://accounts.google.com");

    /** Thông tin đã xác minh. email luôn đã được Google xác thực. */
    public record GoogleUser(String sub, String email, String name) {}

    private final String clientId;
    private volatile NimbusJwtDecoder decoder;

    public GoogleVerifier(AppProperties props) {
        this.clientId = props.googleClientId();
    }

    public boolean enabled() {
        return clientId != null;
    }

    public GoogleUser verify(String credential) {
        if (!enabled()) throw ApiException.notFound("Chưa bật đăng nhập bằng Google");
        if (credential == null || credential.isBlank() || credential.length() > 4096) throw invalid();
        Jwt jwt;
        try {
            jwt = decoder().decode(credential);
        } catch (JwtException e) {
            throw invalid();
        }
        if (!Boolean.TRUE.equals(jwt.getClaimAsBoolean("email_verified")) || jwt.getClaimAsString("email") == null) {
            throw ApiException.badRequest("google_email_unverified", "Email Google của bạn chưa được xác minh");
        }
        String name = jwt.getClaimAsString("name");
        return new GoogleUser(jwt.getSubject(), jwt.getClaimAsString("email").toLowerCase(java.util.Locale.ROOT), name);
    }

    private NimbusJwtDecoder decoder() {
        NimbusJwtDecoder d = decoder;
        if (d == null) {
            synchronized (this) {
                if (decoder == null) {
                    NimbusJwtDecoder nd = NimbusJwtDecoder.withJwkSetUri(JWKS).build();
                    OAuth2TokenValidator<Jwt> issuer = jwt -> ISSUERS.contains(String.valueOf(jwt.getClaims().get("iss")))
                            ? OAuth2TokenValidatorResult.success()
                            : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "issuer", null));
                    OAuth2TokenValidator<Jwt> audience = jwt -> jwt.getAudience() != null && jwt.getAudience().contains(clientId)
                            ? OAuth2TokenValidatorResult.success()
                            : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "audience", null));
                    nd.setJwtValidator(new DelegatingOAuth2TokenValidator<>(List.of(new JwtTimestampValidator(), issuer, audience)));
                    decoder = nd;
                }
                d = decoder;
            }
        }
        return d;
    }

    private static ApiException invalid() {
        return ApiException.badRequest("google_invalid", "Không xác minh được tài khoản Google, hãy thử lại");
    }
}
