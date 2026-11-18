package vn.stagepass.core.user;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.stagepass.core.common.ApiException;
import vn.stagepass.core.config.AppProperties;
import vn.stagepass.core.media.MediaRepository;
import vn.stagepass.core.media.MediaService;
import vn.stagepass.core.wallet.WalletService;

@Service
public class UserService {
    private static final Pattern EMAIL = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]{2,}$");

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final WalletService wallet;
    private final MediaRepository mediaRepo;
    private final MediaService media;
    private final LoginThrottle throttle;
    private final AppProperties props;
    /** Băm giả để so sánh khi email không tồn tại — thời gian phản hồi như nhau, không lộ email nào đã đăng ký. */
    private final String dummyHash;

    public UserService(UserRepository users, PasswordEncoder encoder, WalletService wallet,
                       MediaRepository mediaRepo, MediaService media, LoginThrottle throttle, AppProperties props) {
        this.users = users;
        this.encoder = encoder;
        this.wallet = wallet;
        this.mediaRepo = mediaRepo;
        this.media = media;
        this.throttle = throttle;
        this.props = props;
        this.dummyHash = encoder.encode("stagepass-dummy-password-1");
    }

    public record MeDto(UUID id, String email, String username, String name, String bio, String avatarUrl,
                        String role, boolean vip, Instant vipUntil, Prefs prefs, int balance, Instant createdAt) {}

    public record RegisterRequest(String email, String password, String username, String name) {}

    public record UpdateRequest(String email, String username, String name, String bio, Prefs prefs) {}

    @Transactional
    public User register(RegisterRequest r) {
        String email = r.email() == null ? "" : r.email().trim().toLowerCase(Locale.ROOT);
        String username = r.username() == null ? "" : r.username().trim().toLowerCase(Locale.ROOT);
        String name = r.name() == null ? "" : r.name().trim();
        if (!EMAIL.matcher(email).matches() || email.length() > 254) throw ApiException.badRequest("bad_email", "Email chưa đúng, ví dụ: ban@gmail.com");
        String pe = UserRules.passwordError(r.password());
        if (pe != null) throw ApiException.badRequest("bad_password", pe);
        String ue = UserRules.usernameError(username);
        if (ue != null) throw ApiException.badRequest("bad_username", ue);
        if (name.isEmpty() || name.length() > 40) throw ApiException.badRequest("bad_name", "Hãy nhập tên hiển thị (tối đa 40 ký tự)");
        if (users.existsByEmailIgnoreCase(email)) throw ApiException.conflict("email_taken", "Email này đã được dùng để đăng ký");
        if (users.existsByUsername(username)) throw ApiException.conflict("username_taken", "Tên người dùng này đã có người dùng");

        User u = new User(email, encoder.encode(r.password()), username, name);
        promoteIfListed(u);
        users.save(u);
        wallet.grantWelcome(u.getId());
        return u;
    }

    @Transactional
    public User login(String email, String password) {
        throttle.check(email);
        User u = email == null ? null : users.findByEmailIgnoreCase(email.trim()).orElse(null);
        boolean ok = encoder.matches(password == null ? "" : password, u != null ? u.getPasswordHash() : dummyHash) && u != null;
        if (!ok) {
            throttle.fail(email);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "bad_credentials", "Email hoặc mật khẩu không đúng");
        }
        if (u.getStatus() == User.Status.BANNED) throw ApiException.forbidden("Tài khoản này đã bị khóa");
        throttle.success(email);
        promoteIfListed(u);
        return u;
    }

    /** Email nằm trong stagepass.admin-emails được cấp quyền quản trị (không bao giờ tự hạ quyền). */
    private void promoteIfListed(User u) {
        if (u.getRole() != User.Role.ADMIN && props.adminEmails().contains(u.getEmail().toLowerCase(Locale.ROOT))) {
            u.setRole(User.Role.ADMIN);
        }
    }

    @Transactional(readOnly = true)
    public MeDto me(UUID id) {
        User u = active(id);
        return new MeDto(u.getId(), u.getEmail(), u.getUsername(), u.getDisplayName(), u.getBio(),
                u.getAvatarMediaId() == null ? null : "/api/v1/media/" + u.getAvatarMediaId() + "/file",
                u.getRole().name().toLowerCase(Locale.ROOT), u.isVip(), u.getVipUntil(), Prefs.DEFAULT.merge(u.getPrefs()),
                wallet.balance(u.getId()), u.getCreatedAt());
    }

    @Transactional
    public MeDto update(UUID id, UpdateRequest r) {
        User u = active(id);
        if (r.name() != null) {
            String n = r.name().trim();
            if (n.isEmpty() || n.length() > 40) throw ApiException.badRequest("bad_name", "Hãy nhập tên hiển thị (tối đa 40 ký tự)");
            u.setDisplayName(n);
        }
        if (r.bio() != null) {
            if (r.bio().length() > 160) throw ApiException.badRequest("bad_bio", "Giới thiệu tối đa 160 ký tự");
            u.setBio(r.bio().trim());
        }
        if (r.username() != null && !r.username().equals(u.getUsername())) {
            String un = r.username().trim().toLowerCase(Locale.ROOT);
            String ue = UserRules.usernameError(un);
            if (ue != null) throw ApiException.badRequest("bad_username", ue);
            if (users.existsByUsername(un)) throw ApiException.conflict("username_taken", "Tên người dùng này đã có người dùng");
            u.setUsername(un);
        }
        if (r.email() != null && !r.email().equalsIgnoreCase(u.getEmail())) {
            String e = r.email().trim().toLowerCase(Locale.ROOT);
            if (!EMAIL.matcher(e).matches()) throw ApiException.badRequest("bad_email", "Email chưa đúng, ví dụ: ban@gmail.com");
            if (users.existsByEmailIgnoreCase(e)) throw ApiException.conflict("email_taken", "Email này đã được dùng để đăng ký");
            u.setEmail(e);
        }
        if (r.prefs() != null) u.setPrefs(Prefs.DEFAULT.merge(u.getPrefs()).merge(r.prefs()));
        users.flush();
        return me(id);
    }

    @Transactional
    public void changePassword(UUID id, String oldPw, String newPw) {
        User u = active(id);
        if (!encoder.matches(oldPw == null ? "" : oldPw, u.getPasswordHash())) {
            throw ApiException.badRequest("bad_password", "Mật khẩu hiện tại không đúng");
        }
        String pe = UserRules.passwordError(newPw);
        if (pe != null) throw ApiException.badRequest("bad_password", pe);
        u.setPasswordHash(encoder.encode(newPw));
    }

    /** Xóa vĩnh viễn tài khoản cùng mọi kỷ niệm, ảnh, video, ví Xu. Cần gõ đúng tên người dùng để xác nhận. */
    @Transactional
    public void delete(UUID id, String confirmUsername) {
        User u = active(id);
        if (!u.getUsername().equals(confirmUsername)) throw ApiException.badRequest("bad_confirm", "Tên người dùng xác nhận chưa đúng");
        var files = mediaRepo.findByOwnerId(id);
        u.setAvatarMediaId(null);
        users.flush();
        users.delete(u); // kỷ niệm, media, sổ Xu, lệnh nạp bị xóa theo khóa ngoại ON DELETE CASCADE
        media.deleteFiles(files);
    }

    public boolean usernameAvailable(String username) {
        String u = username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
        return UserRules.usernameError(u) == null && !users.existsByUsername(u);
    }

    private User active(UUID id) {
        User u = users.findById(id).orElseThrow(() -> ApiException.unauthorized("Phiên đăng nhập không còn hợp lệ"));
        if (u.getStatus() == User.Status.BANNED) throw ApiException.forbidden("Tài khoản này đã bị khóa");
        return u;
    }
}
