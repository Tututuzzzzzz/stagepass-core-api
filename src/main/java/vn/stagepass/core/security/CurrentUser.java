package vn.stagepass.core.security;

import java.util.Optional;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import vn.stagepass.core.common.ApiException;

/** Đọc id người dùng đang đăng nhập từ JWT. */
public final class CurrentUser {
    private CurrentUser() {}

    public static Optional<UUID> id() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        if (a instanceof JwtAuthenticationToken jwt) return Optional.of(UUID.fromString(jwt.getToken().getSubject()));
        return Optional.empty();
    }

    public static UUID require() {
        return id().orElseThrow(() -> ApiException.unauthorized("Bạn cần đăng nhập"));
    }
}
