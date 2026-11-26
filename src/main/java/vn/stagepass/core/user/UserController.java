package vn.stagepass.core.user;

import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import vn.stagepass.core.media.MediaService;
import vn.stagepass.core.security.CurrentUser;
import vn.stagepass.core.security.TokenService;
import vn.stagepass.core.user.UserService.MeDto;

@RestController
public class UserController {
    private final UserService users;
    private final TokenService tokens;
    private final MediaService media;

    private final PasswordResetService resets;
    private final GoogleVerifier google;
    private final vn.stagepass.core.config.AppProperties props;

    public UserController(UserService users, TokenService tokens, MediaService media, PasswordResetService resets,
                          GoogleVerifier google, vn.stagepass.core.config.AppProperties props) {
        this.resets = resets;
        this.google = google;
        this.props = props;
        this.users = users;
        this.tokens = tokens;
        this.media = media;
    }

    public record LoginRequest(String email, String password) {}

    public record ForgotRequest(String email) {}

    public record ResetRequest(String token, String password) {}

    public record GoogleRequest(String credential) {}

    public record PasswordRequest(String oldPassword, String newPassword) {}

    public record DeleteRequest(String confirmUsername) {}

    /** Trả về thông tin tài khoản và đặt cookie phiên httpOnly; token cũng có trong body cho ứng dụng di động. */
    public record SessionDto(MeDto user, String token) {}

    // ---------- đăng ký / đăng nhập ----------

    @PostMapping("/api/v1/auth/register")
    public ResponseEntity<SessionDto> register(@RequestBody UserService.RegisterRequest req) {
        User u = users.register(req);
        return session(u, HttpStatus.CREATED);
    }

    @PostMapping("/api/v1/auth/login")
    public ResponseEntity<SessionDto> login(@RequestBody LoginRequest req) {
        return session(users.login(req.email(), req.password()), HttpStatus.OK);
    }

    /** Cấu hình công khai cho trang đăng nhập (vd. có bật Google không). */
    @GetMapping("/api/v1/auth/config")
    public Map<String, Object> config() {
        Map<String, Object> m = new java.util.HashMap<>();
        m.put("googleClientId", props.googleClientId());
        return m;
    }

    @PostMapping("/api/v1/auth/google")
    public ResponseEntity<SessionDto> google(@RequestBody GoogleRequest req) {
        return session(users.googleLogin(google.verify(req.credential())), HttpStatus.OK);
    }

    /** Luôn trả 204 (không cho biết email có tồn tại hay không). */
    @PostMapping("/api/v1/auth/forgot-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void forgot(@RequestBody ForgotRequest req) {
        resets.request(req.email());
    }

    /** Đặt mật khẩu mới bằng link trong email, rồi đăng nhập luôn trên thiết bị này. */
    @PostMapping("/api/v1/auth/reset-password")
    public ResponseEntity<SessionDto> reset(@RequestBody ResetRequest req) {
        return session(resets.reset(req.token(), req.password()), HttpStatus.OK);
    }

    @PostMapping("/api/v1/auth/logout")
    public ResponseEntity<Void> logout() {
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, tokens.clearCookie().toString()).build();
    }

    @GetMapping("/api/v1/usernames/{username}/available")
    public Map<String, Boolean> available(@PathVariable String username) {
        return Map.of("available", users.usernameAvailable(username));
    }

    // ---------- tài khoản của tôi ----------

    @GetMapping("/api/v1/me")
    public MeDto me() {
        return users.me(CurrentUser.require());
    }

    @PatchMapping("/api/v1/me")
    public MeDto update(@RequestBody UserService.UpdateRequest req) {
        return users.update(CurrentUser.require(), req);
    }

    /** Đổi mật khẩu: các thiết bị khác bị đăng xuất, thiết bị này nhận phiên mới. */
    @PostMapping("/api/v1/me/password")
    public ResponseEntity<SessionDto> password(@RequestBody PasswordRequest req) {
        return session(users.changePassword(CurrentUser.require(), req.oldPassword(), req.newPassword()), HttpStatus.OK);
    }

    @DeleteMapping("/api/v1/me")
    public ResponseEntity<Void> delete(@RequestBody DeleteRequest req) {
        users.delete(CurrentUser.require(), req.confirmUsername());
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, tokens.clearCookie().toString()).build();
    }

    @PostMapping(value = "/api/v1/me/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public MeDto avatar(@RequestPart("file") MultipartFile file) {
        media.setAvatar(CurrentUser.require(), file);
        return users.me(CurrentUser.require());
    }

    @DeleteMapping("/api/v1/me/avatar")
    public MeDto removeAvatar() {
        media.removeAvatar(CurrentUser.require());
        return users.me(CurrentUser.require());
    }

    @GetMapping("/api/v1/me/usage")
    public MediaService.Usage usage() {
        return media.usage(CurrentUser.require());
    }

    private ResponseEntity<SessionDto> session(User u, HttpStatus status) {
        String token = tokens.issue(u.getId(), u.getRole().name());
        return ResponseEntity.status(status)
                .header(HttpHeaders.SET_COOKIE, tokens.sessionCookie(token).toString())
                .body(new SessionDto(users.me(u.getId()), token));
    }
}
