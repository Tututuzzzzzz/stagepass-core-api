package vn.stagepass.core.user;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import vn.stagepass.core.common.ApiException;

/**
 * Chống dò mật khẩu: sai 10 lần liên tiếp với cùng một email thì khóa đăng nhập 10 phút.
 * Lưu trong bộ nhớ (đủ cho một máy chủ); khi chạy nhiều máy chủ thì chuyển sang Redis.
 */
@Component
public class LoginThrottle {
    static final int MAX_FAILS = 10;
    static final Duration LOCK = Duration.ofMinutes(10);

    private record State(int fails, Instant lockedUntil) {}

    private final Map<String, State> states = new ConcurrentHashMap<>();

    public void check(String email) {
        State s = states.get(key(email));
        if (s != null && s.lockedUntil() != null && s.lockedUntil().isAfter(Instant.now())) {
            long min = Math.max(1, Duration.between(Instant.now(), s.lockedUntil()).toMinutes() + 1);
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "too_many_attempts",
                    "Sai quá nhiều lần. Hãy thử lại sau " + min + " phút");
        }
    }

    public void fail(String email) {
        states.compute(key(email), (k, s) -> {
            int fails = (s == null || (s.lockedUntil() != null && s.lockedUntil().isBefore(Instant.now()))) ? 1 : s.fails() + 1;
            return new State(fails, fails >= MAX_FAILS ? Instant.now().plus(LOCK) : null);
        });
    }

    public void success(String email) {
        states.remove(key(email));
    }

    private static String key(String email) {
        return email == null ? "" : email.trim().toLowerCase();
    }
}
