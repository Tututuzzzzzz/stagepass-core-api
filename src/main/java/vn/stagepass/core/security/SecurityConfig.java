package vn.stagepass.core.security;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import vn.stagepass.core.config.AppProperties;
import vn.stagepass.core.user.UserRepository;

@Configuration
public class SecurityConfig {
    private static final String ROLE_ATTR = "stagepass.role";

    @Bean
    SecretKey jwtKey(AppProperties props) {
        return new SecretKeySpec(props.jwtSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey key) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(key));
    }

    @Bean
    JwtDecoder jwtDecoder(SecretKey key) {
        return NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * Lấy token từ header Authorization hoặc cookie phiên. Token hỏng / hết hạn được coi như chưa đăng nhập
     * (thay vì trả 401), để các trang công khai vẫn xem được khi cookie cũ còn sót lại.
     */
    @Bean
    BearerTokenResolver bearerTokenResolver(JwtDecoder decoder, UserRepository users) {
        DefaultBearerTokenResolver header = new DefaultBearerTokenResolver();
        return (HttpServletRequest req) -> {
            String token = header.resolve(req);
            if (token == null && req.getCookies() != null) {
                for (Cookie c : req.getCookies()) {
                    if (TokenService.COOKIE.equals(c.getName()) && !c.getValue().isBlank()) token = c.getValue();
                }
            }
            if (token == null) return null;
            try {
                // Tài khoản bị khóa / đã xóa, hoặc phiên cấp trước lần đổi mật khẩu: coi như chưa đăng nhập ngay.
                var jwt = decoder.decode(token);
                // Mã tải lên chỉ có hiệu lực với đúng một việc: POST /api/v1/media
                if (TokenService.UPLOAD_SCOPE.equals(jwt.getClaimAsString("scope"))
                        && !("POST".equals(req.getMethod()) && "/api/v1/media".equals(req.getRequestURI()))) {
                    return null;
                }
                var role = users.sessionRole(UUID.fromString(jwt.getSubject()), issuedAt(jwt));
                if (role.isEmpty()) return null;
                req.setAttribute(ROLE_ATTR, role.get());
                return token;
            } catch (JwtException | IllegalArgumentException e) {
                return null;
            }
        };
    }

    /** Thời điểm cấp phiên: ưu tiên iat_ms (mili giây), token cũ chỉ có iat (giây). */
    private static java.time.Instant issuedAt(org.springframework.security.oauth2.jwt.Jwt jwt) {
        Object ms = jwt.getClaims().get("iat_ms");
        if (ms instanceof Number n) return java.time.Instant.ofEpochMilli(n.longValue());
        return jwt.getIssuedAt() == null ? java.time.Instant.EPOCH : jwt.getIssuedAt();
    }

    /**
     * Quyền lấy từ cơ sở dữ liệu (resolver đã đọc sẵn cho request này), không tin vai trò ghi trong token:
     * thu hồi quyền admin có hiệu lực ngay.
     */
    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, AppProperties props, UserRepository users) throws Exception {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(jwt -> {
            var attrs = RequestContextHolder.getRequestAttributes();
            Object role = attrs == null ? null : attrs.getAttribute(ROLE_ATTR, RequestAttributes.SCOPE_REQUEST);
            if (role == null) role = users.activeRole(UUID.fromString(jwt.getSubject())).orElse(null);
            return role == null ? List.of() : List.of(new SimpleGrantedAuthority("ROLE_" + role));
        });

        http.csrf(c -> c.disable())
                .cors(c -> c.configurationSource(cors(props)))
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a
                        .requestMatchers("/actuator/health").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/register", "/api/v1/auth/login", "/api/v1/auth/logout",
                                "/api/v1/auth/google", "/api/v1/auth/forgot-password", "/api/v1/auth/reset-password").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/auth/config").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/users/**", "/api/v1/media/**", "/api/v1/catalog", "/api/v1/usernames/**", "/api/v1/explore").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/payments/webhook").permitAll()
                        .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                        .anyRequest().authenticated())
                .oauth2ResourceServer(o -> o
                        .jwt(j -> j.jwtAuthenticationConverter(converter))
                        .authenticationEntryPoint((req, res, ex) -> json(res, HttpStatus.UNAUTHORIZED, "unauthorized", "Bạn cần đăng nhập"))
                        .accessDeniedHandler((req, res, ex) -> json(res, HttpStatus.FORBIDDEN, "forbidden", "Bạn không có quyền làm việc này")));
        return http.build();
    }

    private static void json(jakarta.servlet.http.HttpServletResponse res, HttpStatus status, String code, String msg)
            throws java.io.IOException {
        res.setStatus(status.value());
        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
        res.setCharacterEncoding("UTF-8");
        res.getWriter().write("{\"error\":\"" + code + "\",\"message\":\"" + msg + "\"}");
    }

    private static CorsConfigurationSource cors(AppProperties props) {
        CorsConfiguration c = new CorsConfiguration();
        c.setAllowedOrigins(props.allowedOrigins());
        c.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE"));
        c.setAllowedHeaders(List.of("Content-Type", "Authorization"));
        c.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource src = new UrlBasedCorsConfigurationSource();
        src.registerCorsConfiguration("/api/**", c);
        return src;
    }
}
